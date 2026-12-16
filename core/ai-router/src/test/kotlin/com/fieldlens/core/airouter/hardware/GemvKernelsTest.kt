/**
 * ── FieldLens AI · Module 01: Kernel correctness + throughput-math tests (JVM) ──
 *
 * 📘 LEARN: Always prove an optimised kernel matches a trivially-correct reference
 * BEFORE benchmarking it — a fast wrong answer is the most common benchmark bug.
 * Float sums in a different order differ slightly, so we compare with a tolerance.
 */
package com.fieldlens.core.airouter.hardware

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class GemvKernelsTest {

    private fun randomProblem(rows: Int, cols: Int): Triple<FloatArray, FloatArray, FloatArray> {
        val rnd = Random(7)
        return Triple(
            FloatArray(rows * cols) { rnd.nextFloat() - 0.5f },
            FloatArray(cols) { rnd.nextFloat() - 0.5f },
            FloatArray(rows),
        )
    }

    @Test
    fun unrolled_matchesNaive_includingOddTail() {
        val rows = 37; val cols = 103 // not multiples of 4 → exercises the scalar tail
        val (a, x, expected) = randomProblem(rows, cols)
        GemvKernels.naiveGemv(a, x, expected, rows, cols)
        val actual = FloatArray(rows)
        GemvKernels.unrolledGemv(a, x, actual, rows, cols)
        assertArrayEquals(expected, actual, 1e-4f)
    }

    @Test
    fun parallel_matchesNaive() {
        val rows = 129; val cols = 64
        val (a, x, expected) = randomProblem(rows, cols)
        GemvKernels.naiveGemv(a, x, expected, rows, cols)
        val actual = FloatArray(rows)
        ParallelGemv(threads = 4).use { it.gemv(a, x, actual, rows, cols) }
        assertArrayEquals(expected, actual, 1e-4f)
    }

    @Test
    fun gemm_withSingleColumn_equalsGemv() {
        val m = 16; val k = 24
        val (a, x, expected) = randomProblem(m, k)
        GemvKernels.naiveGemv(a, x, expected, m, k)
        val c = FloatArray(m)
        GemvKernels.naiveGemm(a, x, c, m, k, n = 1)
        assertArrayEquals(expected, c, 1e-4f)
    }

    @Test
    fun gemvArithmeticIntensity_isAboutHalfFlopPerByte() {
        val t = BandwidthCalculator.gemv(rows = 4096, cols = 4096, elapsedNanos = 1_000_000)
        assertEquals(0.5, t.arithmeticIntensity, 0.001)
    }

    @Test
    fun gemmArithmeticIntensity_growsWithSize() {
        val t = BandwidthCalculator.gemm(512, 512, 512, elapsedNanos = 1)
        // 2n^3 / (3n^2 * 4) = n/6 ≈ 85.3 for n = 512
        assertEquals(512 / 6.0, t.arithmeticIntensity, 0.01)
    }

    @Test
    fun gigabytesPerSecond_isBytesPerNanosecond() {
        val t = KernelThroughput(bytesMoved = 2e9, flops = 0.0, elapsedNanos = 1_000_000_000)
        assertEquals(2.0, t.gigabytesPerSecond, 1e-9)
    }
}
