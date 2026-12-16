/**
 * ── FieldLens AI · Module 01 (used again in Module 07): App-level tracing ──
 *
 * WHAT: Small, zero-allocation wrappers around `android.os.Trace` so every
 *       inference phase (GEMV pass, prefill, decode, KV-cache eviction, RAG
 *       lookup, ...) appears as a *named slice* in a Perfetto / systrace timeline.
 *
 * CONCEPT:
 *   - `Trace.beginSection(name)` / `Trace.endSection()` emit a synchronous slice on
 *     the *calling thread's* track. They MUST be called on the same thread and
 *     MUST be strictly nested (like parentheses).            [R04][R06]
 *   - Async sections (`beginAsyncSection(name, cookie)`) are not tied to a thread,
 *     so they survive coroutine suspension / thread hops. They exist only on
 *     API 29+, so we fall back to a no-op on older devices (minSdk = 26).   [R04]
 *   - When tracing is *not* being recorded these calls cost a few nanoseconds
 *     (a single atomic flag check), so it's safe to leave them in release builds.
 *
 * WHY THIS DESIGN:
 *   - `inline` + `try/finally` guarantees `endSection()` runs even if the block
 *     throws — an unbalanced begin/end corrupts every slice that follows it on
 *     that thread in the Perfetto UI.
 *   - Section names are centralised in [TraceSections] so the Perfetto SQL queries
 *     written in Week 07 can rely on exact, stable names.
 *
 * PITFALLS:
 *   ⚠️ Never wrap a `suspend` call with [traced]: the coroutine may resume on another
 *      thread and `endSection()` would close a *different* thread's slice. Use
 *      [tracedAsync] for anything that suspends.
 *   ⚠️ Names longer than 127 chars are truncated by the platform (MAX_SECTION_NAME_LEN).
 *
 * REFERENCES:
 *   [R04] android.os.Trace API — https://developer.android.com/reference/android/os/Trace
 *   [R06] Define custom trace events — https://developer.android.com/topic/performance/tracing/custom-events
 *   [R05] Perfetto docs — https://perfetto.dev/docs/
 */
package com.fieldlens.core.common.trace

import android.os.Build
import android.os.Trace
import java.util.concurrent.atomic.AtomicInteger

/**
 * Canonical slice names. 📘 LEARN: Keeping them as constants is what lets the
 * Week 07 Perfetto SQL (`SELECT ... FROM slice WHERE name = 'FieldLens_Prefill'`)
 * stay correct as the code evolves.
 */
object TraceSections {
    // ── Module 01: hardware micro-benchmarks ──
    const val GEMV_PASS = "GEMV_Pass"
    const val GEMM_PASS = "GEMM_Pass"
    const val BANDWIDTH_SWEEP = "FieldLens_BandwidthSweep"

    // ── Module 07/08: LLM pipeline phases (used from Week 03 onwards) ──
    const val DECISION_GATE = "FieldLens_DecisionGate"
    const val PREFILL = "FieldLens_Prefill"
    const val DECODE = "FieldLens_Decode"
    const val KV_EVICT = "FieldLens_KvEvict"
}

/**
 * Runs [block] inside a synchronous trace slice named [sectionName].
 *
 * 📘 LEARN: `inline` means no lambda object is allocated, so wrapping a hot
 * benchmark loop does not itself add GC pressure that would skew measurements.
 */
inline fun <T> traced(sectionName: String, block: () -> T): T {
    Trace.beginSection(sectionName)
    try {
        return block()
    } finally {
        Trace.endSection()
    }
}

/** Monotonic cookie source: async slices with the same name must use distinct cookies. */
@PublishedApi
internal val asyncCookie = AtomicInteger(0)

/**
 * Suspend-safe variant using async trace sections (API 29+). On API 26–28 it simply
 * runs [block] untraced — tracing is diagnostic, never functional.
 *
 * 🔬 EXPERIMENT: Trace a coroutine that does `withContext(Dispatchers.IO)` with both
 * [traced] and [tracedAsync]; open both traces in ui.perfetto.dev and compare how the
 * slices are drawn (thread track vs. process-level async track).
 */
suspend inline fun <T> tracedAsync(sectionName: String, crossinline block: suspend () -> T): T {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return block()
    val cookie = asyncCookie.incrementAndGet()
    Trace.beginAsyncSection(sectionName, cookie)
    try {
        return block()
    } finally {
        Trace.endAsyncSection(sectionName, cookie)
    }
}
