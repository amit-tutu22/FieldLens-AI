/**
 * ── FieldLens AI · Module 01 Lab: Tensor & Memory-Bandwidth Micro-Benchmark ──
 *
 * WHAT: Measures every GEMV kernel at two working-set sizes:
 *   - 512×512   ≈ 1 MiB  → fits in L2/SLC  → "cache bandwidth"
 *   - 4096×4096 ≈ 64 MiB → far beyond SLC → "DRAM bandwidth"
 *   plus a 256³ GEMM to contrast a compute-bound shape.
 *
 * HOW TO RUN (physical arm64 device, screen unlocked):
 *     ./gradlew :benchmark:connectedReleaseAndroidTest
 *   Results: benchmark/build/outputs/connected_android_test_additional_output/ (one *-benchmarkData.json per device)
 *   Convert each `timeNs.median` to GB/s with BandwidthCalculator, or simply read the
 *   GB/s printed by the in-app Hardware Lab, and fill in docs/weeks/week-01.md.
 *
 * WHAT TO LOOK FOR:
 *   1. Kotlin naive → 4-acc → NEON: big jumps at 512 (compute/ILP-bound in cache).
 *   2. At 4096 the gap shrinks: all variants hit the same DRAM wall.
 *   3. ×N threads helps until ~DRAM bandwidth, then plateaus.
 *   4. GEMM GFLOP/s ≫ GEMV GFLOP/s, even though both are "matrix multiplies" — this is
 *      prefill (compute-bound) vs decode (memory-bound) in miniature.
 *
 * 📘 LEARN: `measureRepeated { }` loops until timings are stable; anything inside the
 * lambda is timed. Use `runWithMeasurementDisabled { }` for per-iteration setup.
 * BenchmarkRule emits its own trace slices and also captures a Perfetto trace per test
 * into the same output directory (open it in ui.perfetto.dev). Our own "GEMV_Pass"
 * slices come from `traced { }` in BandwidthSweep (the in-app Hardware Lab).  [R05][R07]
 *
 * REFERENCES:
 *   [R07] https://developer.android.com/topic/performance/benchmarking/microbenchmark-overview
 *   [R08] https://developer.android.com/topic/performance/benchmarking/microbenchmark-write
 */
package com.fieldlens.benchmark

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldlens.core.airouter.hardware.GemvKernels
import com.fieldlens.core.airouter.hardware.NativeGemv
import com.fieldlens.core.airouter.hardware.ParallelGemv
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class GemvBenchmark {

    @get:Rule
    val benchmarkRule = BenchmarkRule()

    private val threads = Runtime.getRuntime().availableProcessors().coerceAtMost(4)
    private val pool = ParallelGemv(threads)

    @After
    fun tearDown() = pool.close()

    private class Problem(n: Int) {
        val n = n
        private val rnd = Random(n)
        val a = FloatArray(n * n) { rnd.nextFloat() - 0.5f }
        val x = FloatArray(n) { rnd.nextFloat() - 0.5f }
        val y = FloatArray(n)
    }

    // `by lazy`: JUnit creates a new instance per test, so only allocate what the test uses.
    private val cache by lazy { Problem(512) }   // ≈ 1 MiB
    private val dram by lazy { Problem(4096) }   // ≈ 64 MiB

    // ── Cache-resident ─────────────────────────────────────────────────────
    @Test fun gemv512_kotlinNaive() = bench(cache) { p -> GemvKernels.naiveGemv(p.a, p.x, p.y, p.n, p.n) }
    @Test fun gemv512_kotlinUnrolled() = bench(cache) { p -> GemvKernels.unrolledGemv(p.a, p.x, p.y, p.n, p.n) }
    @Test fun gemv512_kotlinParallel() = bench(cache) { p -> pool.gemv(p.a, p.x, p.y, p.n, p.n) }
    @Test fun gemv512_neon1() = benchNative(cache, 1)
    @Test fun gemv512_neonN() = benchNative(cache, threads)

    // ── DRAM-bound ─────────────────────────────────────────────────────────
    @Test fun gemv4096_kotlinNaive() = bench(dram) { p -> GemvKernels.naiveGemv(p.a, p.x, p.y, p.n, p.n) }
    @Test fun gemv4096_kotlinUnrolled() = bench(dram) { p -> GemvKernels.unrolledGemv(p.a, p.x, p.y, p.n, p.n) }
    @Test fun gemv4096_kotlinParallel() = bench(dram) { p -> pool.gemv(p.a, p.x, p.y, p.n, p.n) }
    @Test fun gemv4096_neon1() = benchNative(dram, 1)
    @Test fun gemv4096_neonN() = benchNative(dram, threads)

    // ── Compute-bound contrast (prefill-like) ─────────────────────────────
    @Test
    fun gemm256_kotlinNaive() {
        val n = 256
        val rnd = Random(1)
        val a = FloatArray(n * n) { rnd.nextFloat() }
        val b = FloatArray(n * n) { rnd.nextFloat() }
        val c = FloatArray(n * n)
        benchmarkRule.measureRepeated { GemvKernels.naiveGemm(a, b, c, n, n, n) }
    }

    private inline fun bench(p: Problem, crossinline kernel: (Problem) -> Unit) {
        benchmarkRule.measureRepeated { kernel(p) }
    }

    private fun benchNative(p: Problem, t: Int) {
        assumeTrue("Native kernels not loaded", NativeGemv.isAvailable)
        benchmarkRule.measureRepeated { NativeGemv.gemv(p.a, p.x, p.y, p.n, p.n, t) }
    }
}
