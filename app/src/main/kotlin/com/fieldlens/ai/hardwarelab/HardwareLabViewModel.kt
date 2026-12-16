/**
 * ── FieldLens AI · Module 01 Lab: Hardware Lab ViewModel ──
 *
 * WHAT: Runs [BandwidthSweep] off the main thread and streams each measurement into a
 *       [StateFlow] the Compose screen renders.
 *
 * WHY THIS DESIGN:
 *   - The sweep is CPU-heavy, blocking work → `Dispatchers.Default` (sized to CPU cores),
 *     never `Dispatchers.Main` (would freeze the UI → ANR) and not `IO` (meant for
 *     blocking *waits*, not computation).
 *   - Results are appended immutably (`state.update { it.copy(...) }`) so Compose can
 *     diff and recompose only what changed.
 *   - `viewModelScope` cancels the coroutine when the screen goes away. ⚠️ The sweep loop
 *     itself is not cancellable mid-kernel; it stops after the current measurement
 *     because `onPoint` checks `ensureActive()`.
 *
 * 🔬 EXPERIMENT: Start the sweep, then record a Perfetto trace (see docs/weeks/week-01.md).
 * You will see "FieldLens_BandwidthSweep" on a DefaultDispatcher thread with many
 * nested "GEMV_Pass" slices — and, for "×N" variants, work on the FieldLens-GEMV threads.
 *
 * REFERENCES: [R33] ViewModel & StateFlow — https://developer.android.com/topic/libraries/architecture/viewmodel
 */
package com.fieldlens.ai.hardwarelab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fieldlens.core.airouter.hardware.BandwidthSweep
import com.fieldlens.core.airouter.hardware.NativeGemv
import com.fieldlens.core.airouter.hardware.SweepPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HardwareLabState(
    val running: Boolean = false,
    val nativeAvailable: Boolean = NativeGemv.isAvailable,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors(),
    val points: List<SweepPoint> = emptyList(),
    val error: String? = null,
)

class HardwareLabViewModel : ViewModel() {

    private val _state = MutableStateFlow(HardwareLabState())
    val state: StateFlow<HardwareLabState> = _state.asStateFlow()

    private var job: Job? = null

    fun runSweep() {
        if (job?.isActive == true) return
        _state.update { it.copy(running = true, points = emptyList(), error = null) }
        job = viewModelScope.launch(Dispatchers.Default) {
            val ctx = coroutineContext
            try {
                BandwidthSweep().run { point ->
                    ctx.ensureActive()
                    _state.update { it.copy(points = it.points + point) }
                }
            } catch (t: Throwable) {
                if (t !is CancellationException) {
                    _state.update { it.copy(error = t.message ?: t.toString()) }
                } else throw t
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }
}
