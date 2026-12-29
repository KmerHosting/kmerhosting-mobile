package com.kmerhosting.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Frame of every screen: title bar, scrolling body, tab bar, and what goes above everything ([over]: modals, sheets).
 * The body scrolls when it is too long and can still give the remaining height to a child with `Modifier.weight(1f)`.
 */
@Composable
fun Page(
    top: @Composable () -> Unit = {},
    tab: Tab? = null,
    padding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
    gap: Dp = 16.dp,
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    /** False when the body has its own scrolling list. */
    scroll: Boolean = true,
    /** Fixed under the body, above the keyboard (a message field, for example). */
    footer: (@Composable () -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    val bars = LocalBars.current
    Box(Modifier.fillMaxSize().background(kh.bg)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(bars.top))
            top()
            Refreshable(refreshing, onRefresh, Modifier.weight(1f)) {
                if (scroll) FillScroll { Column(Modifier.fillMaxWidth().padding(padding), Arrangement.spacedBy(gap), content = body) }
                else Column(Modifier.fillMaxSize().padding(padding), Arrangement.spacedBy(gap), content = body)
            }
            footer?.invoke()
            if (bars.keyboard > bars.bottom) Spacer(Modifier.height(bars.keyboard))
            else {
                if (tab != null) TabBar(tab)
                Spacer(Modifier.height(bars.bottom))
            }
        }
        over()
    }
}

/** Scrolls, but the content is at least as high as the screen, so `weight(1f)` works inside. */
@Composable
private fun FillScroll(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val screen = constraints.maxHeight
    Box(Modifier.verticalScroll(rememberScrollState())) {
        Box(Modifier.layout { measurable, inner ->
            val height = maxOf(measurable.minIntrinsicHeight(inner.maxWidth), screen)
            val placeable = measurable.measure(inner.copy(minHeight = height, maxHeight = height))
            layout(placeable.width, height) { placeable.place(0, 0) }
        }, propagateMinConstraints = true) { content() }
    }
}

/** Pull down to refresh. */
@Composable
fun Refreshable(refreshing: Boolean, onRefresh: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val limit = with(LocalDensity.current) { 72.dp.toPx() }
    var pull by remember { mutableStateOf(0f) }
    val refresh by rememberUpdatedState(onRefresh)
    // Only for a refresh asked by hand: a silent one shows nothing.
    var asked by remember { mutableStateOf(false) }
    val running by rememberUpdatedState(refreshing)
    LaunchedEffect(asked) {
        if (!asked) return@LaunchedEffect
        delay(600)
        snapshotFlow { running }.first { !it }
        asked = false
    }
    val shown by animateFloatAsState(if (asked && pull == 0f) limit * .8f else pull)
    val connection = remember(limit) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(-pull, available.y)
                pull += used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (refresh == null || available.y <= 0f) return Offset.Zero
                pull = (pull + available.y * .5f).coerceAtMost(limit * 1.3f)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull >= limit) {
                    asked = true
                    refresh?.invoke()
                }
                val had = pull > 0f
                pull = 0f
                return if (had) available else Velocity.Zero
            }
        }
    }
    Box(modifier.fillMaxWidth().then(if (onRefresh != null) Modifier.nestedScroll(connection) else Modifier)) {
        content()
        if (shown > 1f) Box(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (shown - 40.dp.toPx()).toInt()) }.size(36.dp).background(kh.l1, CircleShape), Alignment.Center) { Spinner(18.dp) }
    }
}

/** Title bar with the back arrow. */
@Composable
fun TopBar(title: String = "", onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNavigator.current
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        IconButton(Carbon.ArrowLeft, t("Back"), flip = true) { if (onBack != null) onBack() else nav.up() }
        Txt(title, Modifier.weight(1f).padding(start = 4.dp), 18, 24, 600, maxLines = 1)
        actions()
    }
}

/** Large title of the first screen of a tab. */
@Composable
fun TabTitle(title: String, actions: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    Txt(title, Modifier.weight(1f), 22, 28, 600, maxLines = 1)
    actions()
}

@Composable
fun TabBar(selected: Tab) {
    val nav = LocalNavigator.current
    Column {
        Row(Modifier.fillMaxWidth().height(if (largeText()) 72.dp else 64.dp)) {
            listOf(
                Triple(Tab.Home, Carbon.Home, "Home"), Triple(Tab.Services, Carbon.Application, "Services"),
                Triple(Tab.Support, Carbon.Chat, "Support"), Triple(Tab.Account, Carbon.User, "Account"),
            ).forEach { (tab, icon, label) ->
                val on = tab == selected
                Box(Modifier.weight(1f)) {
                    Column(Modifier.fillMaxSize().tap(role = Role.Tab) { nav.select(tab) }.padding(top = 1.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        Icon(icon, 22.dp, if (on) kh.link else kh.t2)
                        Txt(t(label), size = 12, line = 16, weight = if (on) 600 else 400, color = if (on) kh.link else kh.t2, maxLines = 1)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(kh.line))
                }
            }
        }
    }
}

/** Nothing else on the screen: an icon, a title, a sentence and one or two actions (confirmations, blocks). */
@Composable
fun MessagePage(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String,
    iconColor: androidx.compose.ui.graphics.Color = kh.t2, back: Boolean = true, onBack: (() -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit = {}, actions: @Composable ColumnScope.() -> Unit,
) = MessagePage(icon, title, androidx.compose.ui.text.AnnotatedString(text), iconColor, back, onBack, over, actions)

@Composable
fun MessagePage(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: androidx.compose.ui.text.AnnotatedString,
    iconColor: androidx.compose.ui.graphics.Color = kh.t2, back: Boolean = true, onBack: (() -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit = {}, actions: @Composable ColumnScope.() -> Unit,
) = Page(top = { if (back) TopBar(onBack = onBack) }, padding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 88.dp), gap = 0.dp, over = over) {
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        IconBox(icon, iconColor)
        Spacer(Modifier.height(20.dp))
        Txt(title, size = 20, line = 28, weight = 600, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Txt(text, Modifier.width(294.dp), 14, 21, color = kh.t2, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        actions()
    }
}
