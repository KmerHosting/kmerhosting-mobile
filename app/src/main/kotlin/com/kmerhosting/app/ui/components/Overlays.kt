package com.kmerhosting.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val Scrim = Color(0x80000000)

/** Swallows touches, so nothing behind a window reacts. */
@Composable
private fun Modifier.quiet(onClick: () -> Unit = {}) = clickable(remember { MutableInteractionSource() }, null, onClick = onClick)

@Composable
private fun appearing(): MutableTransitionState<Boolean> {
    val motion = LocalMotion.current
    return remember { MutableTransitionState(!motion).apply { targetState = true } }
}

/** One button of a window. */
class ModalButton(val text: String, val kind: Kind = Kind.Primary, val busy: Boolean = false, val enabled: Boolean = true, val onClick: () -> Unit)

/**
 * Window in the middle of the screen: questions and confirmations. Put it in the `over` part of a [Page],
 * inside an `if`. [closable] is false while an action is running.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BoxScope.Modal(title: String, buttons: List<ModalButton>, onClose: () -> Unit, closable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    OnBack { if (closable) onClose() }
    val visible = appearing()
    val bars = LocalBars.current
    AnimatedVisibility(visible, Modifier.matchParentSize(), fadeIn(tween(150)), fadeOut(tween(120))) {
        Box(Modifier.fillMaxSize().background(Scrim).quiet { if (closable) onClose() }.padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 16.dp + bars.keyboard), Alignment.Center) {
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.widthIn(max = 358.dp).fillMaxWidth().animateEnterExit(scaleIn(tween(180), .96f), fadeOut(tween(120)))
                    .clip(shape).background(kh.l1).border(1.dp, kh.line, shape).quiet().padding(1.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 20.dp, bottom = 8.dp)) {
                    Txt(title, Modifier.weight(1f), 16, 22, 600)
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.size(20.dp).tap(closable, CircleShape, onClick = onClose)) { Icon(Carbon.Close, 20.dp, if (closable) kh.t1 else kh.t3, label = t("Close")) }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp), content = content)
                if (buttons.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), Arrangement.spacedBy(8.dp)) {
                    buttons.forEach { KhButton(it.text, Modifier.weight(1f), it.kind, enabled = it.enabled, busy = it.busy, height = 44.dp, radius = 10.dp, textSize = 14, onClick = it.onClick) }
                }
            }
        }
    }
}

/** Sentence inside a [Modal]. */
@Composable
fun ModalText(text: String, color: Color = kh.t1) = Txt(text, size = 14, line = 21, color = color)

/**
 * Panel that rises from the bottom: menus, simple choices, short forms. It closes with Back, a touch outside
 * or a pull down. [height] fixes it (long lists); without it, the panel fits its content.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BoxScope.Sheet(title: String?, onClose: () -> Unit, height: Dp? = null, action: (@Composable () -> Unit)? = null, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    OnBack(action = onClose)
    val visible = appearing()
    val bars = LocalBars.current
    var pull by remember { mutableStateOf(0f) }
    AnimatedVisibility(visible, Modifier.matchParentSize(), fadeIn(tween(150)), fadeOut(tween(120))) {
        Box(Modifier.fillMaxSize().background(Scrim).quiet(onClose), Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 560.dp).animateEnterExit(slideInVertically(tween(240)) { it }, slideOutVertically(tween(180)) { it })
                    .offset { IntOffset(0, pull.roundToInt().coerceAtLeast(0)) }
                    .padding(top = bars.top + 16.dp)
                    .then(if (height != null) Modifier.height(height) else Modifier)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(kh.l1).quiet(),
            ) {
                Column(Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = { if (pull > 80.dp.toPx()) onClose() else pull = 0f }, onDragCancel = { pull = 0f }) { _, by -> pull += by }
                }) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), Alignment.Center) { Box(Modifier.size(32.dp, 4.dp).background(kh.field, CircleShape)) }
                    if (title != null) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(title, Modifier.weight(1f), 16, 22, 600)
                        if (action != null) action()
                        else Box(Modifier.size(20.dp).tap(shape = CircleShape, onClick = onClose)) { Icon(Carbon.Close, 20.dp, label = t("Close")) }
                    }
                }
                Column(
                    Modifier.weight(1f, fill = height != null).then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                    content = content,
                )
                Spacer(Modifier.height(maxOf(bars.keyboard, bars.bottom)))
            }
        }
    }
}

/** Rows of a [Sheet], 56 dp high, separated by lines, without a panel of their own. */
@Composable
fun <T> SheetRows(items: List<T>, row: @Composable (T) -> Unit) = Column {
    items.forEachIndexed { index, item ->
        if (index > 0) Line()
        row(item)
    }
}

enum class Mood(val icon: ImageVector?) { Ok(Carbon.CheckmarkFilled), Error(Carbon.ErrorFilled), Info(Carbon.InformationFilled), Warn(Carbon.WarningAltFilled), Busy(null), Update(Carbon.Upgrade) }

@Composable
fun Mood.color(): Color = when (this) { Mood.Ok -> kh.ok; Mood.Error -> kh.err; Mood.Warn -> kh.warn; else -> kh.link }

/** Message at the bottom of the screen. Kept by [ToastHost], so it survives a change of screen. */
data class ToastMessage(val mood: Mood, val text: String, val action: String? = null, val onAction: () -> Unit = {})

class Toasts {
    var current by mutableStateOf<ToastMessage?>(null)
        private set

    fun show(mood: Mood, text: String, action: String? = null, onAction: () -> Unit = {}) {
        current = ToastMessage(mood, text, action, onAction)
    }

    fun hide() {
        current = null
    }
}

/** Shows the message four seconds, eight with a button, and as long as needed while something is running. */
@Composable
fun BoxScope.ToastHost(toasts: Toasts, bottom: Dp) {
    val message = toasts.current
    LaunchedEffect(message) {
        if (message != null && message.mood != Mood.Busy) {
            delay(if (message.action != null) 8_000 else 4_000)
            toasts.hide()
        }
    }
    if (message != null) Toast(message, bottom) { toasts.hide() }
}

@Composable
fun BoxScope.Toast(message: ToastMessage, bottom: Dp, onHide: () -> Unit = {}) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = bottom).fillMaxWidth()
            .shadow(8.dp, shape).clip(shape).background(kh.toast).border(1.dp, kh.line, shape).quiet().heightIn(min = 50.dp).padding(horizontal = 17.dp, vertical = 15.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val icon = message.mood.icon
        if (icon == null) Spinner(18.dp) else Icon(icon, 20.dp, message.mood.color())
        Txt(message.text, Modifier.weight(1f), 14, 20)
        if (message.action != null) Link(message.action) {
            onHide()
            message.onAction()
        }
    }
}

/** Panel that says something important on the page itself. */
@Composable
fun Note(mood: Mood, title: String, text: String? = null, link: String? = null, modifier: Modifier = Modifier, onLink: () -> Unit = {}) = Row(
    modifier.fillMaxWidth().clip(PanelShape).background(kh.l1).padding(16.dp), Arrangement.spacedBy(12.dp),
) {
    val icon = mood.icon
    if (icon == null) Spinner(20.dp) else Icon(icon, 20.dp, mood.color())
    Column(Modifier.weight(1f)) {
        Txt(title, size = 15, line = 20, weight = 600)
        if (text != null) {
            Spacer(Modifier.height(4.dp))
            Txt(text, size = 14, line = 20, color = kh.t2)
        }
        if (link != null) {
            Spacer(Modifier.height(10.dp))
            Link(link, onClick = onLink)
        }
    }
}
