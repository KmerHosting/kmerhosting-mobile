package com.kmerhosting.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

val PanelShape = RoundedCornerShape(16.dp)

/** Gray rounded panel. For rows, prefer [Rows]. */
@Composable
fun Panel(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(PanelShape).background(kh.l1).then(if (onClick != null) Modifier.tap(onClick = onClick) else Modifier).padding(padding), content = content)

/** Panel of rows separated by a line: `Rows({ Item(...) }, { Item(...) })`. */
@Composable
fun Rows(vararg rows: @Composable () -> Unit, modifier: Modifier = Modifier) = Rows(rows.asList(), modifier) { it() }

@Composable
fun <T> Rows(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) =
    Column(modifier.fillMaxWidth().clip(PanelShape).background(kh.l1)) {
        items.forEachIndexed { index, item ->
            if (index > 0) Line(Modifier.padding(horizontal = 16.dp))
            Box { row(item) }
        }
    }

/** One pixel line drawn on top of the row that follows, so it adds no height. */
@Composable
fun Line(modifier: Modifier = Modifier) {
    val color = kh.line
    Box(modifier.fillMaxWidth().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, 0) { placeable.place(0, 0, 1f) }
    }.height(1.dp).background(color))
}

/** The customer chose large characters in the phone's settings: texts wrap instead of being cut. */
@Composable
fun largeText(): Boolean = LocalDensity.current.fontScale >= 1.2f

/**
 * Row of a list: icon, name, detail, and something at the end. [inset] is the side padding: 16 in a panel,
 * 0 in a sheet. [wrap] lets long texts go to the next line; they always do with large characters. [lines] allows
 * a few lines to a row that has only one in English.
 */
@Composable
fun Item(
    title: String,
    detail: String? = null,
    icon: ImageVector? = null,
    iconColor: Color = kh.t2,
    leading: (@Composable () -> Unit)? = null,
    minHeight: Dp = 64.dp,
    inset: Dp = 16.dp,
    wrap: Boolean = false,
    lines: Int = 1,
    titleWeight: Int = 600,
    titleColor: Color = kh.t1,
    detailMono: Boolean = false,
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: (() -> Unit)? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val large = largeText()
    val most = if (wrap || large) Int.MAX_VALUE else lines
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.tap(enabled, role = role, onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else .45f)
            .heightIn(min = minHeight)
            .padding(horizontal = inset, vertical = if (wrap) 12.dp else if (large) 14.dp else if (lines > 1) 12.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = if (wrap) Alignment.Top else Alignment.CenterVertically,
    ) {
        if (leading != null) leading()
        else if (icon != null) Icon(icon, 22.dp, iconColor)
        Column(Modifier.weight(1f)) {
            Txt(title, size = 15, line = 20, weight = titleWeight, color = titleColor, maxLines = most)
            if (!detail.isNullOrEmpty()) Txt(detail, size = 13, line = 18, color = kh.t2, maxLines = most, mono = detailMono)
        }
        end?.invoke(this)
    }
}

/** Small arrow at the end of a row that opens a screen. */
@Composable
fun Chevron() = Icon(Carbon.ChevronRight, 20.dp, kh.t3, flip = true)

/** Gray value at the end of a row. */
@Composable
fun Value(text: String) = Txt(text, size = 14, line = 20, color = kh.t2, maxLines = 1)

/** Label above, value below. */
@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier, mono: Boolean = false) = Column(modifier) {
    Txt(label, size = 12, line = 16, color = kh.t2)
    Spacer(Modifier.height(2.dp))
    Txt(value, size = if (mono) 13 else 14, line = 20, mono = mono)
}

/** Two columns of [Fact], 18 dp between lines and 24 dp between columns. */
@Composable
fun Facts(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(18.dp)) {
    facts.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            pair.forEach { (label, value) -> Fact(label, value, Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Row of filters. It scrolls under the edge of the screen. */
@Composable
fun Chips(labels: List<String>, selected: Int, modifier: Modifier = Modifier, bleed: Dp = 16.dp, onSelect: (Int) -> Unit) {
    Row(
        modifier.fillMaxWidth().layout { measurable, constraints ->
            // The row goes past the page margin on both sides, so chips leave at the edge of the screen.
            val extra = bleed.roundToPx()
            val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * extra, maxWidth = constraints.maxWidth + 2 * extra))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
        }.horizontalScroll(rememberScrollState()).padding(horizontal = bleed),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { labels.forEachIndexed { index, label -> Chip(label, index == selected) { onSelect(index) } } }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.height(36.dp).clip(shape).then(if (selected) Modifier.background(kh.tint) else Modifier.border(1.dp, kh.field, shape))
            .tap(shape = shape, role = Role.Tab, onClick = onClick).padding(horizontal = 15.dp),
        Alignment.Center,
    ) { Txt(label, size = 14, line = 20, weight = if (selected) 600 else 400, color = if (selected) kh.onTint else kh.t1, maxLines = 1) }
}

/** Icon in a 64 dp square, a title, a sentence and a button: empty lists and failures. */
@Composable
fun Empty(
    icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier,
    button: String? = null, kind: Kind = Kind.Outline, onClick: () -> Unit = {},
) = Column(modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 40.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    IconBox(icon)
    Spacer(Modifier.height(20.dp))
    Txt(title, size = 18, line = 24, weight = 600, align = androidx.compose.ui.text.style.TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Txt(text, Modifier.widthIn290(), 14, 21, color = kh.t2, align = androidx.compose.ui.text.style.TextAlign.Center)
    if (button != null) {
        Spacer(Modifier.height(24.dp))
        KhButton(button, Modifier.defaultMinSize(minWidth = 168.dp), kind, onClick = onClick)
    }
}

private fun Modifier.widthIn290() = this.then(Modifier.padding(0.dp)).layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(maxWidth = minOf(constraints.maxWidth, 290.dp.roundToPx()), minWidth = 0))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
fun IconBox(icon: ImageVector, color: Color = kh.t2) =
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(kh.l1), Alignment.Center) { Icon(icon, 28.dp, color) }

/** Title of a group on a page, with an optional link at the end. */
@Composable
fun SectionTitle(title: String, link: String? = null, onLink: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Txt(title, Modifier.weight(1f), 16, 22, 600)
    if (link != null) {
        Spacer(Modifier.width(12.dp))
        Link(link, onClick = onLink)
    }
}
