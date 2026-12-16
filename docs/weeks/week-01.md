# Week 01 — AI Hardware Fundamentals

**Lab:** Tensor & memory-bandwidth micro-benchmark
**Code:** [`core/ai-router/.../hardware`](../../core/ai-router/src/main/kotlin/com/fieldlens/core/airouter/hardware),
[`gemv_neon.cpp`](../../core/ai-router/src/main/cpp/gemv_neon.cpp),
[`GemvBenchmark.kt`](../../benchmark/src/androidTest/kotlin/com/fieldlens/benchmark/GemvBenchmark.kt),
[`HardwareLabScreen.kt`](../../app/src/main/kotlin/com/fieldlens/ai/hardwarelab/HardwareLabScreen.kt),
[`Tracing.kt`](../../core/common/src/main/kotlin/com/fieldlens/core/common/trace/Tracing.kt)

## Learning objectives

1. Explain what the CPU, GPU, NPU and DSP each do well on a mobile SoC, and why they all share one DRAM bus. [R01]
2. Compute arithmetic intensity for GEMV and GEMM, and place each one on a roofline chart. [R12][R28]
3. Explain why LLM **prefill** is compute-bound while **decode** is memory-bandwidth-bound.
4. Know that the NDK NNAPI C API is deprecated from Android 15, and what replaces it (LiteRT accelerators, AICore). [R02][R03]
5. Instrument code with `android.os.Trace`, and read the slices in Perfetto. [R04][R06]

## Concept primer

### Arithmetic intensity

| Op | FLOPs | Bytes (fp32) | Intensity (FLOP/B) | Bound by |
|----|-------|--------------|------------------|----------|
| GEMV `y = A·x`, A is n×n | 2n² | ≈ 4n² | **≈ 0.5** | memory |
| GEMM `C = A·B`, n×n | 2n³ | 12n² | **n / 6** | compute (n ≳ 100) |

A phone's big CPU cores reach tens of GFLOP/s, but LPDDR5/5X DRAM delivers only tens of GB/s.
At 0.5 FLOP/byte, GEMV stays far below the compute roof, so memory speed is the limit.

### Prefill vs. decode

- **Prefill:** all prompt tokens go through each layer together, so the work is GEMM. It is compute-bound and drives time-to-first-token (TTFT).
- **Decode:** the model makes one token at a time, so the work is GEMV. Every weight is read once per token, so it is memory-bound and drives inter-token latency (ITL).

```
tokens/s (decode)  ≤  DRAM bandwidth (GB/s)  ÷  model weight bytes (GB)
```

For example, 40 GB/s with a 1.5 GB INT4 model gives at most about 26 tokens/s. Halving the
bytes per weight (INT8 → INT4, Week 03) roughly doubles that ceiling. A faster accelerator
does not raise it.

### Why NNAPI was deprecated

NNAPI made apps program against one generic HAL, but vendor drivers behaved
inconsistently. From Android 15 the NDK NNAPI is deprecated. Apps now use runtime
accelerators (LiteRT GPU/NPU, Week 03) or system-managed models (AICore / Gemini Nano,
Week 02). Vendors still implement the Neural Networks HAL underneath. [R02][R03]

## Lab steps

1. **Build and unit-test.** The kernels must match before you measure anything:
   ```bash
   ./gradlew testDebugUnitTest
   ```
2. **In-app sweep.** Install a non-debuggable build and open the Hardware Lab:
   ```bash
   ./gradlew :app:installRelease
   ```
   Tap **Run sweep**. Sizes go from 64² (16 KiB) to 4096² (64 MiB).
3. **Strict benchmark.** Use a physical arm64 device with the screen unlocked:
   ```bash
   ./gradlew :benchmark:connectedReleaseAndroidTest
   ```
   The JSON results and per-test Perfetto traces are written to
   `benchmark/build/outputs/connected_android_test_additional_output/`.
4. **Trace it.** While the sweep runs, record a system trace that includes app slices:
   ```bash
   adb shell perfetto -o /data/misc/perfetto-traces/week01.pftrace -t 10s sched freq am --app com.fieldlens.ai
   ```
   ```bash
   adb pull /data/misc/perfetto-traces/week01.pftrace
   ```
   Open the file at https://ui.perfetto.dev and find `FieldLens_BandwidthSweep` and the
   nested `GEMV_Pass` slices. Compare the CPU frequency tracks with the slice durations. [R23][R36]
5. **Fill in the results table** below with your device's numbers.

## Results (fill in)

Device: ________  SoC: ________  RAM type: ________  Android: ____

| Kernel | 512² (≈1 MiB) GB/s | 4096² (≈64 MiB) GB/s | Notes |
|--------|-------------------|----------------------|-------|
| Kotlin naive | | | |
| Kotlin 4-acc | | | |
| Kotlin pool ×N | | | |
| NEON ×1 | | | |
| NEON ×N | | | |
| GEMM 256³ (GFLOP/s) | | — | |

Estimated DRAM plateau: ____ GB/s. Decode ceiling for a 1.5 GB model: ____ tokens/s.

## Experiments

- 🔬 Change the accumulator count in `GemvKernels.unrolledGemv` (1, 2, 4, 8). Where does the speedup stop?
- 🔬 Sweep thread counts in `BandwidthSweep` (1, 2, 4, 8). At what point does the DRAM-sized case stop scaling?
- 🔬 Change `BandwidthCalculator.gemv(..., bytesPerElement = 0.5)` to model INT4 weights. How does the decode ceiling change?
- 🔬 Run the sweep 5 times back to back. Do the numbers drop as the phone heats up? That is the motivation for Week 07 (ADPF).

## Self-check questions

1. Why does moving GEMV from the CPU to the NPU barely help decode speed?
2. GEMV GB/s at 64² can exceed your phone's DRAM spec. Why?
3. Why must `Trace.beginSection` / `endSection` happen on the same thread, and what does `tracedAsync` do differently?
4. Why does `NativeGemv` use `GetPrimitiveArrayCritical`, and what must you avoid while holding it?
5. Why do Microbenchmarks refuse to run on debuggable builds?
