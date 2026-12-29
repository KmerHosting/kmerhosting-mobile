package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Fact
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.UsageRange
import com.kmerhosting.shared.vps.VpsSample
import com.kmerhosting.shared.vps.VpsStore
import kotlinx.coroutines.delay

/** What the page knows of the period that is chosen. */
sealed interface UsageContent {
    data object Loading : UsageContent
    data object Nothing : UsageContent
    class Failed(val error: ApiError) : UsageContent
    class Ready(val view: UsageView) : UsageContent
}

@Composable
fun UsageScreen(range: UsageRange, content: UsageContent, onRange: (UsageRange) -> Unit = {}, onRetry: () -> Unit = {}) = Page({ TopBar(t("Usage")) }, Tab.Services, if (content is UsageContent.Ready) PageMargins else EmptyMargins) {
    Segments(listOf(t("1 hour"), t("{0} hours", 6), t("{0} hours", 24)), range.ordinal) { onRange(UsageRange.entries[it]) }
    when (content) {
        UsageContent.Loading -> UsageSkeleton()
        UsageContent.Nothing -> Empty(Carbon.ChartLine, t("No data yet"), t("Metrics appear a few minutes after the server starts."), Modifier.weight(1f))
        is UsageContent.Failed -> VpsProblem(content.error, onRetry)
        is UsageContent.Ready -> {
            val view = content.view
            ChartPanel(t("CPU and memory"), 140.dp, view.moments, ChartLine(t("CPU"), view.cpuNow, kh.ok, view.cpu), ChartLine(t("Memory"), view.memoryNow, kh.link, view.memory))
            ChartPanel(t("Network"), 120.dp, view.moments, ChartLine(t("Download"), view.downloadNow, kh.link, view.download), ChartLine(t("Upload"), view.uploadNow, kh.ok, view.upload))
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Fact(t("Uptime"), view.uptime, Modifier.weight(1f))
                    Fact(t("Processes"), view.processes, Modifier.weight(1f))
                }
            }
        }
    }
}

/** A few choices of the same weight, one of them open. */
@Composable
private fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().background(kh.l1, RoundedCornerShape(12.dp)).padding(4.dp),
) {
    labels.forEachIndexed { index, label ->
        val on = index == selected
        val shape = RoundedCornerShape(9.dp)
        Box(
            Modifier.weight(1f).heightIn(min = 36.dp).then(if (on) Modifier.shadow(1.dp, shape).background(kh.l2, shape) else Modifier).tap(shape = shape, role = Role.Tab) { onSelect(index) },
            Alignment.Center,
        ) { Txt(label, size = 14, line = 20, weight = if (on) 600 else 400, color = if (on) kh.t1 else kh.t2, align = TextAlign.Center, maxLines = 1) }
    }
}

private class ChartLine(val name: String, val now: String, val color: Color, val parts: List<List<Point>>)

@Composable
private fun ChartPanel(title: String, height: Dp, moments: List<String>, vararg lines: ChartLine) = Panel {
    H2(title)
    Legend(Modifier.padding(top = 6.dp, bottom = 14.dp)) {
        lines.forEach {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp, 3.dp).clip(RoundedCornerShape(2.dp)).background(it.color))
                Spacer(Modifier.width(6.dp))
                Txt(it.name, size = 13, line = 18, color = kh.t2, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Txt(it.now, size = 13, line = 18, maxLines = 1)
            }
        }
    }
    val rule = kh.line
    // Time goes from left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val pixel = 1.dp.toPx()
                for (part in 0..2) {
                    val y = pixel / 2 + part * (size.height - pixel) / 2
                    drawLine(rule, Offset(0f, y), Offset(size.width, y), pixel)
                }
                for (line in lines) for (points in line.parts) {
                    val path = Path()
                    points.forEachIndexed { index, point ->
                        val x = point.x * size.width
                        val y = (1 - point.y) * size.height
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    // A single measure between two stops is a dot.
                    if (points.size == 1) drawCircle(line.color, pixel, Offset(points[0].x * size.width, (1 - points[0].y) * size.height))
                    drawPath(path, line.color, style = Stroke(pixel * 2, cap = StrokeCap.Butt, join = StrokeJoin.Round))
                }
            }
            Moments(moments)
        }
    }
}

/** Side by side, or one under the other when the text is large. */
@Composable
private fun Legend(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { items, constraints ->
    val placed = items.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
    val gap = 18.dp.roundToPx()
    val below = placed.sumOf { it.width } + gap * (placed.size - 1) > constraints.maxWidth
    layout(constraints.maxWidth, if (below) placed.sumOf { it.height } else placed.maxOf { it.height }) {
        var at = 0
        placed.forEach {
            if (below) it.placeRelative(0, at) else it.placeRelative(at, 0)
            at += if (below) it.height else it.width + gap
        }
    }
}

/** First one at the start, last one at the end, the others centered on their moment. Hidden when they would touch. */
@Composable
private fun Moments(moments: List<String>) = Layout(
    { moments.forEach { Txt(it, size = 11, line = 13.5, color = kh.t2, maxLines = 1) } },
    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp).clearAndSetSemantics { },
) { items, constraints ->
    val placed = items.map { it.measure(Constraints()) }
    val step = constraints.maxWidth / (placed.size - 1f)
    val xs = placed.mapIndexed { i, text -> (i * step - when (i) { 0 -> 0f; placed.lastIndex -> text.width.toFloat(); else -> text.width / 2f }).toInt() }
    val crowded = (1 until placed.size).any { xs[it - 1] + placed[it - 1].width + 6.dp.roundToPx() > xs[it] }
    layout(constraints.maxWidth, placed.maxOf { it.height }) {
        placed.forEachIndexed { i, text -> if (!crowded || i % 2 == 0) text.place(xs[i], 0) }
    }
}

@Composable
private fun UsageSkeleton() {
    for (height in listOf(140.dp, 120.dp)) Panel {
        Skeleton(Modifier.padding(vertical = 3.dp).fillMaxWidth(.42f).height(16.dp))
        Skeleton(Modifier.padding(top = 9.dp, bottom = 17.dp).fillMaxWidth(.56f).height(12.dp))
        Skeleton(Modifier.fillMaxWidth().height(height))
        Spacer(Modifier.height(22.dp))
    }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            repeat(2) {
                Column(Modifier.weight(1f)) {
                    Skeleton(Modifier.padding(vertical = 2.dp).fillMaxWidth(.44f).height(12.dp))
                    Skeleton(Modifier.padding(top = 5.dp, bottom = 3.dp).fillMaxWidth(.7f).height(14.dp))
                }
            }
        }
    }
}

@Composable
internal fun UsageLive(store: VpsStore) {
    val clock = LocalKmer.current.clock
    val shown = LocalPlatform.current.inForeground()
    var range by remember { mutableStateOf(UsageRange.Day) }
    var round by remember { mutableStateOf(0) }
    var samples by remember { mutableStateOf(emptyMap<UsageRange, List<VpsSample>>()) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    LaunchedEffect(range, round, shown) {
        while (shown) {
            try {
                samples = samples + (range to store.metrics(range))
                error = null
            } catch (failure: ApiError) {
                error = failure
            }
            // A measure exists every five minutes.
            delay(if (samples[range].isNullOrEmpty()) 30_000 else 120_000)
        }
    }
    val known = samples[range]
    val content = remember(known, range, error) {
        val failure = error
        when {
            known != null -> usageView(known, range, clock.now())?.let(UsageContent::Ready) ?: UsageContent.Nothing
            failure != null -> UsageContent.Failed(failure)
            else -> UsageContent.Loading
        }
    }
    UsageScreen(range, content, { range = it; error = null }) { error = null; round++ }
}
