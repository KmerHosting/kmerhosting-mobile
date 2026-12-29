package com.kmerhosting.app.ui.notifications

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.kmerhosting.app.ui.theme.kh

/** Touch and long touch, with the same light veil as the other rows. [selected]: null outside a selection. */
internal fun Modifier.press(selected: Boolean?, onLong: () -> Unit, onClick: () -> Unit): Modifier = composed {
    val touch by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val veil = kh.t1.copy(alpha = if (kh.dark) .08f else .06f)
    drawWithContent {
        drawContent()
        if (pressed) drawRect(veil)
    }.semantics(mergeDescendants = true) {
        role = if (selected == null) Role.Button else Role.Checkbox
        if (selected != null) toggleableState = ToggleableState(selected)
        onClick { touch(); true }
        onLongClick { long(); true }
    }.pointerInput(Unit) {
        detectTapGestures(
            onPress = {
                pressed = true
                tryAwaitRelease()
                pressed = false
            },
            onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                long()
            },
            onTap = { touch() },
        )
    }
}
