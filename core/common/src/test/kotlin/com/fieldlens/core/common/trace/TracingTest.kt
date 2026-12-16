/**
 * ── FieldLens AI · Module 01: Tracing unit test ──
 *
 * WHAT: Verifies the `traced {}` wrapper returns the block's value and still
 *       propagates exceptions (the `finally` path that keeps slices balanced).
 *
 * 📘 LEARN: This runs on the JVM thanks to `unitTests.isReturnDefaultValues = true`
 * in build.gradle.kts — `Trace.beginSection` becomes a no-op stub here.
 */
package com.fieldlens.core.common.trace

import org.junit.Assert.assertEquals
import org.junit.Test

class TracingTest {

    @Test
    fun traced_returnsBlockValue() {
        assertEquals(42, traced(TraceSections.GEMV_PASS) { 42 })
    }

    @Test(expected = IllegalStateException::class)
    fun traced_propagatesExceptions() {
        traced(TraceSections.GEMV_PASS) { error("boom") }
    }
}
