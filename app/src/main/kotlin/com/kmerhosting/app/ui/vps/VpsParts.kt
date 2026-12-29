package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Facts
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Meter
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.PanelShape
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Label
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

/** Icon, name, state and plan of the server. */
@Composable
internal fun VpsHeader(name: String, state: String, color: Color, plan: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(kh.l1), Alignment.Center) { Icon(Carbon.VirtualMachine, 28.dp, kh.t2) }
    Column(Modifier.weight(1f)) {
        Txt(name, size = 18, line = 24, weight = 600, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Status(state, color)
            Small(plan, Modifier.weight(1f, fill = false))
        }
    }
}

internal class VpsTile(val icon: ImageVector, val label: String, val enabled: Boolean, val onClick: () -> Unit)

/** The most useful actions, side by side and of the same height. */
@Composable
internal fun VpsTiles(tiles: List<VpsTile>) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
    tiles.forEach { tile ->
        Column(
            Modifier.weight(1f).fillMaxHeight().alpha(if (tile.enabled) 1f else .4f).clip(PanelShape).background(kh.l1)
                .tap(tile.enabled, PanelShape, onClick = tile.onClick).heightIn(min = 76.dp).padding(horizontal = 4.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Icon(tile.icon, 22.dp)
            Txt(tile.label, size = 13, line = 16, align = TextAlign.Center)
        }
    }
}

/** One measure: its name, its value and the part of the limit, 0 to 1 (null: unknown). */
internal class VpsMeasure(val name: String, val value: String, val part: Float?, val color: Color)

@Composable
internal fun VpsUsagePanel(since: String, measures: List<VpsMeasure>) = Panel {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        H2(t("Usage"), Modifier.weight(1f))
        Txt(since, size = 12, line = 16, color = kh.t3)
    }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        measures.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                pair.forEach { measure ->
                    Column(Modifier.weight(1f)) {
                        Label(measure.name)
                        Spacer(Modifier.height(2.dp))
                        Txt(measure.value)
                        Spacer(Modifier.height(8.dp))
                        Meter(measure.part ?: 0f, color = measure.color)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Name, value and its copy button. All of the row copies. */
@Composable
internal fun VpsCopyRow(name: String, value: String, line: Boolean, onCopy: () -> Unit) = Column {
    if (line) Line()
    Row(Modifier.fillMaxWidth().tap(label = t("Copy"), onClick = onCopy).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Sub(name)
        Spacer(Modifier.width(12.dp))
        // Always written left to right, but at the end of the row in every language.
        Box(Modifier.weight(1f), Alignment.CenterEnd) { Txt(value, size = 13, line = 18, mono = true) }
        Spacer(Modifier.width(10.dp))
        Icon(Carbon.Copy, 18.dp, kh.link)
    }
}

/** [rows]: name, value to show and copy, sentence said once copied. */
@Composable
internal fun VpsConnection(rows: List<Triple<String, String, String>>, onCopy: (value: String, said: String) -> Unit) = Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
    H2(t("Connection"), Modifier.padding(bottom = 4.dp))
    rows.forEachIndexed { index, (name, value, said) -> VpsCopyRow(name, value, index > 0) { onCopy(value, said) } }
}

@Composable
internal fun VpsFacts(title: String, facts: List<Pair<String, String?>>) = Panel {
    H2(title, Modifier.padding(bottom = 12.dp))
    Facts(facts.mapNotNull { (name, value) -> value?.takeIf { it.isNotBlank() }?.let { name to it } })
}

/** Small gray strip under the header: no network, or no permission. */
@Composable
internal fun VpsStrip(icon: ImageVector, text: String, vertical: Int, color: Color = kh.t1) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(kh.l1).padding(horizontal = 14.dp, vertical = vertical.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Icon(icon, 18.dp, kh.t2)
    Txt(text, Modifier.weight(1f), 13, 18, color = color)
}
