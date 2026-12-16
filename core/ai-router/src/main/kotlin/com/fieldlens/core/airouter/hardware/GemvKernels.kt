/**
 * ── FieldLens AI · Module 01: AI Hardware Fundamentals — Kotlin GEMV/GEMM kernels ──
 *
 * WHAT: Reference CPU kernels for y = A·x (GEMV) and C = A·B (GEMM) on plain
 *       `FloatArray`s, in three flavours of increasing "hardware awareness":
 *         1. [naiveGemv]      — textbook double loop.
 *         2. [unrolledGemv]   — 4 independent accumulators (instruction-level parallelism).
 *         3. [ParallelGemv]   — rows partitioned across a fixed CPU thread pool.
 *       The native NEON kernel lives in [NativeGemv] / gemv_neon.cpp.
 *
 * CONCEPT — the mobile SoC is heterogeneous:                                    [R01]
 *   - CPU: big.LITTLE / DynamIQ clusters (e.g. 1 prime + 3 big + 4 little cores).
 *     Flexible, has NEON SIMD, lowest dispatch latency → great for small ops and
 *     control flow, mediocre FLOPs/W.
 *   - GPU: thousands of ALUs, high FLOPs, needs large batched work (GEMM, prefill).
 *   - NPU / DSP (e.g. Tensor TPU, Hexagon): fixed-function INT8/INT4 matrix engines,
 *     best FLOPs/W, but only for supported ops and quantized types.
 *   ALL of them share the SAME LPDDR DRAM. That is why a memory-bound op like GEMV
 *   (LLM decode) barely speeds up by moving it to the GPU/NPU — the bottleneck is
 *   the shared memory bus, not the ALUs. This file lets you *measure* that.     [R28]
 *
 * CONCEPT — NNAPI deprecation:                                                  [R02][R03]
 *   The NDK NNAPI C API is deprecated from Android 15. Apps now reach accelerators
 *   through runtime-specific delegates/accelerators (LiteRT GPU/NPU — Week 03) or
 *   managed system services (AICore/Gemini Nano — Week 02). Vendors still ship the
 *   Neural Networks HAL underneath, but you no longer program against it directly.
 *
 * WHY THIS DESIGN:
 *   - Kernels are pure functions over pre-allocated arrays → no allocation inside
 *     the measured region (allocation + GC would pollute timings).
 *   - Row-major layout makes the inner loop stride-1 → hardware prefetcher friendly.
 *
 * PITFALLS:
 *   ⚠️ ART JIT/AOT may or may not auto-vectorise these loops; don't assume. The
 *      NEON kernel shows the ceiling.
 *   ⚠️ Always warm up (JIT, caches, CPU governor ramp) before timing — see [BandwidthSweep].
 *
 * REFERENCES:
 *   [R01] Android NNAPI & hardware overview — https://developer.android.com/ndk/guides/neuralnetworks
 *   [R02] NNAPI migration guide — https://developer.android.com/ndk/guides/neuralnetworks/migration-guide
 *   [R03] AOSP Neural Networks HAL — https://source.android.com/docs/core/interaction/neural-networks
 *   [R28] "Making Deep Learning Go Brrrr" — https://horace.io/brrr_intro.html
 */
package com.fieldlens.core.airouter.hardware

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

object GemvKernels {

    /**
     * Textbook GEMV. Each iteration's `sum += ...` depends on the previous one, so the
     * CPU can only retire one FMA per FMA-latency (~4 cycles) → ILP-starved.
     */
    fun naiveGemv(a: FloatArray, x: FloatArray, y: FloatArray, rows: Int, cols: Int) {
        requireShapes(a, x, y, rows, cols)
        for (r in 0 until rows) {
            var sum = 0f
            val base = r * cols
            for (c in 0 until cols) {
                sum += a[base + c] * x[c]
            }
            y[r] = sum
        }
    }

    /**
     * 📘 LEARN: Four independent accumulators let the out-of-order core keep 4 FMAs in
     * flight. Same math, often 2–3× faster — *without* SIMD. This is the scalar version
     * of the trick the NEON kernel uses with 4 × float32x4 registers.
     *
     * 🔬 EXPERIMENT: Change to 2 or 8 accumulators and re-run the benchmark. Where does
     * the speed-up stop? (Hint: register pressure vs. FMA latency × throughput.)
     */
    fun unrolledGemv(a: FloatArray, x: FloatArray, y: FloatArray, rows: Int, cols: Int) {
        requireShapes(a, x, y, rows, cols)
        gemvRowRange(a, x, y, cols, 0, rows)
    }

    /** Shared row-range body (also used by [ParallelGemv] workers). */
    internal fun gemvRowRange(a: FloatArray, x: FloatArray, y: FloatArray, cols: Int, rowBegin: Int, rowEnd: Int) {
        for (r in rowBegin until rowEnd) {
            val base = r * cols
            var s0 = 0f; var s1 = 0f; var s2 = 0f; var s3 = 0f
            var c = 0
            while (c + 4 <= cols) {
                s0 += a[base + c] * x[c]
                s1 += a[base + c + 1] * x[c + 1]
                s2 += a[base + c + 2] * x[c + 2]
                s3 += a[base + c + 3] * x[c + 3]
                c += 4
            }
            var sum = (s0 + s1) + (s2 + s3)
            while (c < cols) { sum += a[base + c] * x[c]; c++ }
            y[r] = sum
        }
    }

    /**
     * Naive GEMM, C[m×n] = A[m×k] · B[k×n] (i-k-j loop order).
     *
     * 📘 LEARN: GEMM reuses each loaded value of A across n columns, so its arithmetic
     * intensity grows with matrix size (≈ n/6 FLOP/byte for square fp32) → compute-bound.
     * This is the shape of LLM *prefill* (many prompt tokens at once). Compare its
     * GFLOP/s with GEMV's in the Hardware Lab screen.
     *
     * The i-k-j order keeps the innermost loop stride-1 over both B and C rows.
     */
    fun naiveGemm(a: FloatArray, b: FloatArray, c: FloatArray, m: Int, k: Int, n: Int) {
        require(a.size >= m * k && b.size >= k * n && c.size >= m * n) { "GEMM shape mismatch" }
        c.fill(0f, 0, m * n)
        for (i in 0 until m) {
            val cRow = i * n
            for (p in 0 until k) {
                val aip = a[i * k + p]
                val bRow = p * n
                for (j in 0 until n) {
                    c[cRow + j] += aip * b[bRow + j]
                }
            }
        }
    }

    internal fun requireShapes(a: FloatArray, x: FloatArray, y: FloatArray, rows: Int, cols: Int) {
        require(rows > 0 && cols > 0) { "rows/cols must be positive" }
        require(a.size >= rows * cols) { "A has ${a.size} elements, need ${rows * cols}" }
        require(x.size >= cols) { "x has ${x.size} elements, need $cols" }
        require(y.size >= rows) { "y has ${y.size} elements, need $rows" }
    }
}

/**
 * Multi-threaded GEMV on a *fixed* thread pool.
 *
 * 📘 LEARN: Creating threads per call is expensive (tens of µs). A long-lived pool,
 * like the single-thread executors LiteRT/LiteRT-LM want in Week 03, amortises that.
 * Each worker owns a contiguous block of rows → no two threads write the same cache
 * line of `y` except at block edges (minimal false sharing).
 *
 * 🔬 EXPERIMENT: Sweep `threads` = 1, 2, 4, 8 at a DRAM-sized matrix. Throughput
 * stops scaling at ~2–4 threads: that plateau is your device's DRAM bandwidth.
 *
 * ⚠️ PITFALL: Android's scheduler may place workers on LITTLE cores; results vary run
 * to run. Week 07 (ADPF) covers how to hint the scheduler.
 *
 * Call [close] when done — leaked pools keep threads (and wakelocks of CPU time) alive.
 */
class ParallelGemv(val threads: Int) : AutoCloseable {
    init { require(threads >= 1) { "threads must be ≥ 1" } }

    private val pool: ExecutorService = Executors.newFixedThreadPool(threads) { r ->
        Thread(r, "FieldLens-GEMV").apply { isDaemon = true }
    }

    fun gemv(a: FloatArray, x: FloatArray, y: FloatArray, rows: Int, cols: Int) {
        GemvKernels.requireShapes(a, x, y, rows, cols)
        val t = minOf(threads, rows)
        if (t == 1) {
            GemvKernels.gemvRowRange(a, x, y, cols, 0, rows)
            return
        }
        val chunk = (rows + t - 1) / t
        val futures = ArrayList<Future<*>>(t)
        for (i in 0 until t) {
            val begin = i * chunk
            val end = minOf(rows, begin + chunk)
            if (begin >= end) break
            futures += pool.submit(Callable { GemvKernels.gemvRowRange(a, x, y, cols, begin, end) })
        }
        futures.forEach { it.get() } // propagates worker exceptions
    }

    override fun close() = pool.shutdown()
}
