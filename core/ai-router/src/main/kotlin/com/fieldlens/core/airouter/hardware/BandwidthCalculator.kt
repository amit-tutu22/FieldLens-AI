/**
 * ── FieldLens AI · Module 01: Throughput math (GB/s, GFLOP/s, arithmetic intensity) ──
 *
 * WHAT: Converts (matrix shape, elapsed nanoseconds) into the three numbers that place a
 *       kernel on the roofline chart.
 *
 * CONCEPT — roofline model:                                                     [R12]
 *     attainable GFLOP/s = min( peak GFLOP/s ,  bandwidth GB/s × arithmetic intensity )
 *   - Arithmetic intensity (AI) = FLOPs / bytes moved from memory.
 *   - Below the "ridge point" AI, a kernel is memory-bound; above it, compute-bound.
 *   - fp32 GEMV: AI ≈ 0.5  → memory-bound on every phone.
 *   - fp32 square GEMM (n): AI ≈ n/6 → compute-bound once n is a few hundred.
 *
 * CONCEPT — bytes per element & quantization (preview of Week 03):
 *   Pass `bytesPerElement = 1` (INT8) or `0.5` (INT4) to see how the *same* decode step
 *   moves 4–8× fewer bytes. Since decode is memory-bound, tokens/s scales almost 1:1.
 *
 * ⚠️ PITFALL: "bytes moved" here is the *compulsory* traffic (each operand touched
 *   once). If the matrix fits in L2/SLC, the real DRAM traffic is lower and the GB/s
 *   you compute will *exceed* DRAM bandwidth — that's the cache effect the sweep shows.
 *
 * REFERENCES:
 *   [R12] Roofline — https://doi.org/10.1145/1498765.1498785
 *   [R28] "Making Deep Learning Go Brrrr" — https://horace.io/brrr_intro.html
 */
package com.fieldlens.core.airouter.hardware

data class KernelThroughput(
    val bytesMoved: Double,
    val flops: Double,
    val elapsedNanos: Long,
) {
    /** 📘 bytes / ns == GB/s (10^9 cancels out). */
    val gigabytesPerSecond: Double get() = if (elapsedNanos > 0) bytesMoved / elapsedNanos else 0.0
    /** FLOP / ns == GFLOP/s. */
    val gigaflopsPerSecond: Double get() = if (elapsedNanos > 0) flops / elapsedNanos else 0.0
    /** FLOP per byte — the x-axis of the roofline chart. */
    val arithmeticIntensity: Double get() = if (bytesMoved > 0) flops / bytesMoved else 0.0
}

object BandwidthCalculator {

    /**
     * GEMV y[rows] = A[rows×cols] · x[cols]:
     *   bytes = (rows·cols + cols + rows) × bytesPerElement   (read A, read x, write y)
     *   flops = 2 · rows · cols                              (1 mul + 1 add per weight)
     */
    fun gemv(rows: Int, cols: Int, elapsedNanos: Long, bytesPerElement: Double = 4.0): KernelThroughput {
        val elements = rows.toDouble() * cols + cols + rows
        return KernelThroughput(
            bytesMoved = elements * bytesPerElement,
            flops = 2.0 * rows * cols,
            elapsedNanos = elapsedNanos,
        )
    }

    /**
     * GEMM C[m×n] = A[m×k] · B[k×n]:
     *   bytes = (m·k + k·n + m·n) × bytesPerElement,  flops = 2·m·k·n
     */
    fun gemm(m: Int, k: Int, n: Int, elapsedNanos: Long, bytesPerElement: Double = 4.0): KernelThroughput {
        val elements = m.toDouble() * k + k.toDouble() * n + m.toDouble() * n
        return KernelThroughput(
            bytesMoved = elements * bytesPerElement,
            flops = 2.0 * m * k * n,
            elapsedNanos = elapsedNanos,
        )
    }

    /** Working-set size in MiB — used to label where the matrix sits in the cache hierarchy. */
    fun workingSetMiB(rows: Int, cols: Int, bytesPerElement: Double = 4.0): Double =
        (rows.toDouble() * cols + cols + rows) * bytesPerElement / (1024.0 * 1024.0)
}
