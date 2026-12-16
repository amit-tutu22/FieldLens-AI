/**
 * ── FieldLens AI · Module 01: Native NEON GEMV kernel ──
 *
 * WHAT: y = A · x  (A is rows×cols, row-major fp32), implemented with ARMv8 NEON
 *       (Advanced SIMD) intrinsics, optionally split across `threads` std::threads.
 *
 * CONCEPT — why GEMV is the heart of LLM *decode*:
 *   During autoregressive decode the model processes ONE token at a time, so every
 *   linear layer is a matrix × *vector* product. Each weight (4 B in fp32) is read
 *   once and used for exactly one multiply-add (2 FLOPs):
 *
 *       arithmetic intensity = 2·rows·cols FLOP / (4·rows·cols B) ≈ 0.5 FLOP/byte
 *
 *   A modern phone big core can do tens of GFLOP/s but DRAM delivers only tens of
 *   GB/s, so GEMV hits the *memory roof* long before the *compute roof* of the
 *   roofline model.                                             [R12][R28]
 *   Prefill, by contrast, batches all prompt tokens → GEMM → intensity grows with
 *   the batch size → compute-bound. This is the single most important performance
 *   fact for on-device LLMs, and it explains why INT4 weights (Week 03) speed up
 *   decode almost linearly: fewer bytes per weight = more weights per second.
 *
 * WHY THIS DESIGN:
 *   - 4 independent accumulators (acc0..acc3) × 4 lanes = 16 floats per iteration.
 *     One accumulator would serialize on FMA latency (~4 cycles); four hide it.
 *   - `vfmaq_f32` = fused multiply-add on 4 lanes in one instruction.        [R10]
 *   - Rows are split into contiguous blocks per thread so each core streams its own
 *     slice of A → no false sharing on y, and the prefetcher sees linear access.
 *
 * PITFALLS:
 *   ⚠️ JNI `GetPrimitiveArrayCritical` pins the Java arrays (no copy) but blocks GC
 *      while held — keep the critical region short and never call back into Java
 *      inside it.                                                      [R11]
 *   ⚠️ Creating std::threads per call costs ~10–50 µs; for small matrices that dwarfs
 *      the math. That is a lesson in itself — see the small sizes in the sweep.
 *
 * REFERENCES:
 *   [R10] Arm NEON intrinsics reference — https://developer.arm.com/architectures/instruction-sets/intrinsics/
 *   [R11] JNI tips — https://developer.android.com/training/articles/perf-jni
 *   [R12] Williams et al., "Roofline" (CACM 2009) — https://doi.org/10.1145/1498765.1498785
 *   [R28] H. He, "Making Deep Learning Go Brrrr" — https://horace.io/brrr_intro.html
 */
#include <jni.h>
#include <algorithm>
#include <thread>
#include <vector>

#if defined(__aarch64__)
#include <arm_neon.h>
#endif

namespace {

/** Computes y[rowBegin, rowEnd) for a row-major A. */
void gemvRows(const float *a, const float *x, float *y, int cols, int rowBegin, int rowEnd) {
    for (int r = rowBegin; r < rowEnd; ++r) {
        const float *row = a + static_cast<size_t>(r) * cols;
        int c = 0;
        float sum = 0.0f;
#if defined(__aarch64__)
        // 📘 LEARN: 4 accumulators break the loop-carried dependency on a single register.
        float32x4_t acc0 = vdupq_n_f32(0.0f);
        float32x4_t acc1 = vdupq_n_f32(0.0f);
        float32x4_t acc2 = vdupq_n_f32(0.0f);
        float32x4_t acc3 = vdupq_n_f32(0.0f);
        for (; c + 16 <= cols; c += 16) {
            acc0 = vfmaq_f32(acc0, vld1q_f32(row + c), vld1q_f32(x + c));
            acc1 = vfmaq_f32(acc1, vld1q_f32(row + c + 4), vld1q_f32(x + c + 4));
            acc2 = vfmaq_f32(acc2, vld1q_f32(row + c + 8), vld1q_f32(x + c + 8));
            acc3 = vfmaq_f32(acc3, vld1q_f32(row + c + 12), vld1q_f32(x + c + 12));
        }
        // Horizontal reduction: (acc0+acc1)+(acc2+acc3), then sum the 4 lanes.
        sum = vaddvq_f32(vaddq_f32(vaddq_f32(acc0, acc1), vaddq_f32(acc2, acc3)));
#endif
        // Scalar tail (and the full loop on non-AArch64 hosts).
        for (; c < cols; ++c) sum += row[c] * x[c];
        y[r] = sum;
    }
}

}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_fieldlens_core_airouter_hardware_NativeGemv_nativeGemv(
        JNIEnv *env, jobject /* this */,
        jfloatArray aArr, jfloatArray xArr, jfloatArray yArr,
        jint rows, jint cols, jint threads) {
    // 📘 LEARN: "Critical" access returns a direct pointer to the managed array (no copy)
    // on ART. That is what makes this a fair comparison with the Kotlin kernels.
    auto *a = static_cast<float *>(env->GetPrimitiveArrayCritical(aArr, nullptr));
    auto *x = static_cast<float *>(env->GetPrimitiveArrayCritical(xArr, nullptr));
    auto *y = static_cast<float *>(env->GetPrimitiveArrayCritical(yArr, nullptr));

    const int t = std::max(1, std::min<int>(threads, rows));
    if (t == 1) {
        gemvRows(a, x, y, cols, 0, rows);
    } else {
        std::vector<std::thread> workers;
        workers.reserve(t);
        const int chunk = (rows + t - 1) / t;
        for (int i = 0; i < t; ++i) {
            const int begin = i * chunk;
            const int end = std::min(rows, begin + chunk);
            if (begin >= end) break;
            workers.emplace_back(gemvRows, a, x, y, static_cast<int>(cols), begin, end);
        }
        for (auto &w : workers) w.join();
    }

    // Mode 0 = copy back (no-op for pinned arrays) and release. Release in reverse order.
    env->ReleasePrimitiveArrayCritical(yArr, y, 0);
    env->ReleasePrimitiveArrayCritical(xArr, x, JNI_ABORT);  // x, A were read-only
    env->ReleasePrimitiveArrayCritical(aArr, a, JNI_ABORT);
}
