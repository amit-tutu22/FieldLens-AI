/**
 * ── FieldLens AI · Module 01 Lab: Hardware Lab screen ──
 *
 * WHAT: Button to run the GEMV bandwidth sweep, a log-scale chart of GB/s vs working-set
 *       size per kernel variant, and a results table (size, median time, GB/s, GFLOP/s).
 *
 * HOW TO READ IT (write your observations in docs/weeks/week-01.md):
 *   - Left side (KiB): cache-resident, kernels differ a lot → compute/ILP matters.
 *   - Right side (≥ 32 MiB): curves converge to a plateau = DRAM bandwidth. Decode speed
 *     of any LLM on this phone is bounded by that number ÷ model bytes.
 *
 * 📘 LEARN (Compose): `collectAsStateWithLifecycle()` stops collecting when the app is in
 * the background, so we don't recompose an invisible UI while the sweep keeps running.
 *
 * ⚠️ PITFALL: Run a *release* build (`./gradlew :app:installRelease`): debuggable builds
 * disable ART optimisations and make the Kotlin kernels look several times slower.
 *
 * REFERENCES: [R32] Compose — https://developer.android.com/develop/ui/compose/documentation
 *             [R34] Graphics in Compose (Canvas) — https://developer.android.com/develop/ui/compose/graphics/draw/overview
 */
package com.fieldlens.ai.hardwarelab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fieldlens.core.airouter.hardware.GemvVariant
import com.fieldlens.core.airouter.hardware.SweepPoint
import kotlin.math.log2
import kotlin.math.max

/** One stable colour per kernel variant (shared by chart lines and legend). */
private val variantColors = mapOf(
    GemvVariant.KOTLIN_NAIVE to Color(0xFF9E9E9E),
    GemvVariant.KOTLIN_UNROLLED to Color(0xFF42A5F5),
    GemvVariant.KOTLIN_PARALLEL to Color(0xFF1565C0),
    GemvVariant.NATIVE_NEON to Color(0xFFFFA726),
    GemvVariant.NATIVE_NEON_PARALLEL to Color(0xFFE65100),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardwareLabScreen(vm: HardwareLabViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("Week 01 · Hardware Lab") }) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "GEMV (y = A·x) is the core op of LLM decode. Its arithmetic intensity is ~0.5 " +
                        "FLOP/byte, so speed is capped by memory bandwidth. Run the sweep and watch " +
                        "every kernel converge to the same DRAM plateau at large sizes.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "CPU cores: ${state.cpuCores} · Native NEON: ${if (state.nativeAvailable) "loaded" else "unavailable"}",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::runSweep, enabled = !state.running) { Text("Run sweep") }
                    OutlinedButton(onClick = vm::cancel, enabled = state.running) { Text("Cancel") }
                }
                if (state.running) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error) }
            }
            if (state.points.isNotEmpty()) {
                item { BandwidthChart(state.points) }
                item { Legend(state.points.map { it.variant }.distinct()) }
                item { TableHeader() }
                items(state.points) { ResultRow(it) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/**
 * GB/s (y) vs log2(working-set KiB) (x), one polyline per variant.
 * 📘 A log x-axis is essential: sizes span 16 KiB → 64 MiB (4096×).
 */
@Composable
private fun BandwidthChart(points: List<SweepPoint>) {
    val axisColor = MaterialTheme.colorScheme.outline
    Card {
        Column(Modifier.padding(12.dp)) {
            Text("Effective bandwidth (GB/s) vs working set", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().height(200.dp)) {
                val xs = points.map { log2(it.workingSetMiB * 1024.0) }
                val minX = xs.min(); val maxX = max(xs.max(), minX + 1e-6)
                val maxY = max(points.maxOf { it.throughput.gigabytesPerSecond }, 1e-6)
                fun px(x: Double) = ((x - minX) / (maxX - minX) * size.width).toFloat()
                fun py(y: Double) = (size.height - y / maxY * size.height).toFloat()

                drawLine(axisColor, Offset(0f, size.height), Offset(size.width, size.height))
                drawLine(axisColor, Offset(0f, 0f), Offset(0f, size.height))

                points.groupBy { it.variant }.forEach { (variant, series) ->
                    val path = Path()
                    series.sortedBy { it.workingSetMiB }.forEachIndexed { i, p ->
                        val o = Offset(px(log2(p.workingSetMiB * 1024.0)), py(p.throughput.gigabytesPerSecond))
                        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                        drawCircle(variantColors.getValue(variant), radius = 4f, center = o)
                    }
                    drawPath(path, variantColors.getValue(variant), style = Stroke(width = 3f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatSize(points.minOf { it.workingSetMiB }), style = MaterialTheme.typography.labelSmall)
                Text("peak %.1f GB/s".format(points.maxOf { it.throughput.gigabytesPerSecond }), style = MaterialTheme.typography.labelSmall)
                Text(formatSize(points.maxOf { it.workingSetMiB }), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun Legend(variants: List<GemvVariant>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        variants.forEach { v ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(variantColors.getValue(v), CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(v.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TableHeader() {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Cell("Kernel", 1.4f); Cell("Size", 1f); Cell("Median", 1f); Cell("GB/s", 0.8f); Cell("GFLOP/s", 0.9f)
        }
        HorizontalDivider()
    }
}

@Composable
private fun ResultRow(p: SweepPoint) {
    Row(Modifier.fillMaxWidth()) {
        Cell(p.variant.label, 1.4f)
        Cell("${p.rows}² (${formatSize(p.workingSetMiB)})", 1f)
        Cell(formatNanos(p.medianNanos), 1f)
        Cell("%.2f".format(p.throughput.gigabytesPerSecond), 0.8f)
        Cell("%.2f".format(p.throughput.gigaflopsPerSecond), 0.9f)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(text: String, weight: Float) {
    Text(
        text,
        modifier = Modifier.weight(weight).padding(vertical = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
    )
}

private fun formatSize(mib: Double): String =
    if (mib < 1.0) "%.0f KiB".format(mib * 1024) else "%.1f MiB".format(mib)

private fun formatNanos(ns: Long): String = when {
    ns < 1_000 -> "$ns ns"
    ns < 1_000_000 -> "%.1f µs".format(ns / 1e3)
    else -> "%.2f ms".format(ns / 1e6)
}
