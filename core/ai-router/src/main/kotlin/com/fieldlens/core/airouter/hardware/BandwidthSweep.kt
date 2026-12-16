/**
 * ── FieldLens AI · Module 01 Lab: Tensor & Memory-Bandwidth sweep ──
 *
 * WHAT: Runs every GEMV kernel over matrix sizes that grow from L1-resident (16 KiB)
 *       to well beyond the SoC's last-level cache (64 MiB), and reports GB/s per run.
 *       Used by the in-app "Hardware Lab" screen; the androidx.benchmark module
 *       (:benchmark) measures the same kernels with stricter methodology.
 *
 * CONCEPT — reading the curve:
 *   - Small sizes: data lives in L1/L2 → GB/s can look *huge* (cache bandwidth).
 *   - Medium (≈ 1–8 MiB): falls out of L2 into the system-level cache (SLC).
 *   - Large (≥ 32 MiB): every byte comes from LPDDR DRAM → the curve flattens.
 *     That plateau ≈ your device's achievable DRAM bandwidth, which is the hard
 *     upper bound on LLM decode speed:
 *         tokens/s  ≤  DRAM GB/s ÷ model size in GB          (Week 03 will verify this)
 *     e.g. 40 GB/s and a 1.5 GB INT4 model → at most ≈ 26 tokens/s.
 *
 * WHY THIS DESIGN:
 *   - Each timed pass is wrapped in `traced(GEMV_Pass)` so you can open a Perfetto
 *     trace and see per-pass slices on the worker thread (curriculum step 3).   [R05][R06]
 *   - We report the *median* of several passes: robust against scheduler hiccups.
 *   - Buffers are allocated once per size, outside the timed region.
 *
 * PITFALLS:
 *   ⚠️ Run on a physical arm64 device, screen on, not charging-throttled; emulators
 *      report host-machine numbers.
 *   ⚠️ Sustained runs heat the SoC; the governor will down-clock (Week 07 — ADPF).
 *
 * REFERENCES:
 *   [R05] Perfetto — https://perfetto.dev/docs/
 *   [R06] Custom trace events — https://developer.android.com/topic/performance/tracing/custom-events
 *   [R07] Microbenchmark overview — https://developer.android.com/topic/performance/benchmarking/microbenchmark-overview
 */
package com.fieldlens.core.airouter.hardware

import com.fieldlens.core.common.trace.TraceSections
import com.fieldlens.core.common.trace.traced
import kotlin.random.Random

/** Which kernel implementation to run. */
enum class GemvVariant(val label: String) {
    KOTLIN_NAIVE("Kotlin naive"),
    KOTLIN_UNROLLED("Kotlin 4-acc"),
    KOTLIN_PARALLEL("Kotlin pool ×N"),
    NATIVE_NEON("NEON ×1"),
    NATIVE_NEON_PARALLEL("NEON ×N"),
}

data class SweepPoint(
    val variant: GemvVariant,
    val rows: Int,
    val cols: Int,
    val workingSetMiB: Double,
    val medianNanos: Long,
    val throughput: KernelThroughput,
)

class BandwidthSweep(
    /** Square matrix dimensions to test. 64 → 16 KiB, 4096 → 64 MiB of fp32 weights. */
    private val sizes: List<Int> = listOf(64, 128, 256, 512, 1024, 2048, 4096),
    private val warmupPasses: Int = 3,
    private val measuredPasses: Int = 7,
    private val threads: Int = Runtime.getRuntime().availableProcessors().coerceAtMost(4),
) {

    /** Variants runnable on this device (native ones need the .so). */
    fun availableVariants(): List<GemvVariant> =
        GemvVariant.entries.filter { NativeGemv.isAvailable || !it.name.startsWith("NATIVE") }

    /**
     * Runs the full sweep, invoking [onPoint] after every measurement so the UI can
     * stream results. Call from a background dispatcher — this blocks for seconds.
     */
    fun run(
        variants: List<GemvVariant> = availableVariants(),
        onPoint: (SweepPoint) -> Unit = {},
    ): List<SweepPoint> = traced(TraceSections.BANDWIDTH_SWEEP) {
        val results = mutableListOf<SweepPoint>()
        ParallelGemv(threads).use { pool ->
            for (n in sizes) {
                // Fresh, random data per size. 📘 Random (not zeros) prevents any
                // hardware/compiler shortcut on trivially predictable values.
                val rnd = Random(n)
                val a = FloatArray(n * n) { rnd.nextFloat() - 0.5f }
                val x = FloatArray(n) { rnd.nextFloat() - 0.5f }
                val y = FloatArray(n)
                for (variant in variants) {
                    val kernel = kernelFor(variant, pool)
                    repeat(warmupPasses) { kernel(a, x, y, n, n) }
                    val samples = LongArray(measuredPasses) {
                        val t0 = System.nanoTime()
                        traced(TraceSections.GEMV_PASS) { kernel(a, x, y, n, n) }
                        System.nanoTime() - t0
                    }
                    samples.sort()
                    val median = samples[samples.size / 2]
                    val point = SweepPoint(
                        variant = variant,
                        rows = n,
                        cols = n,
                        workingSetMiB = BandwidthCalculator.workingSetMiB(n, n),
                        medianNanos = median,
                        throughput = BandwidthCalculator.gemv(n, n, median),
                    )
                    results += point
                    onPoint(point)
                }
            }
        }
        results
    }

    private fun kernelFor(
        variant: GemvVariant,
        pool: ParallelGemv,
    ): (FloatArray, FloatArray, FloatArray, Int, Int) -> Unit = when (variant) {
        GemvVariant.KOTLIN_NAIVE -> GemvKernels::naiveGemv
        GemvVariant.KOTLIN_UNROLLED -> GemvKernels::unrolledGemv
        GemvVariant.KOTLIN_PARALLEL -> pool::gemv
        GemvVariant.NATIVE_NEON -> { a, x, y, r, c -> NativeGemv.gemv(a, x, y, r, c, threads = 1) }
        GemvVariant.NATIVE_NEON_PARALLEL -> { a, x, y, r, c -> NativeGemv.gemv(a, x, y, r, c, threads) }
    }
}
