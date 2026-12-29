package com.kmerhosting.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.ToastMessage
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.Platform

enum class UpdateState {
    None,

    /** The store has a newer version. */
    Available,

    /** Downloaded in the background: it only has to restart. */
    Ready,
}

/** New version of the app. The phone sets [state] and does what is needed in [onAction]; the home says it. */
object Updates {
    var state by mutableStateOf(UpdateState.None)
    var onAction: () -> Unit = {}

    /** Last state said to the customer, so it is not repeated each time the home opens. */
    internal var said = UpdateState.None

    /** [newer]: the store has a newer version; null when nobody could say, and what is known stays. */
    internal fun follow(newer: Boolean?, platform: Platform) {
        if (newer == null || !platform.fromStore) return
        onAction = platform::startUpdate
        state = if (newer) UpdateState.Available else UpdateState.None
    }
}

/** "A new version is available. Update", then "Update ready to install. Restart". Null when there is nothing to say. */
fun updateMessage(state: UpdateState): ToastMessage? = when (state) {
    UpdateState.None -> null
    UpdateState.Available -> ToastMessage(Mood.Update, t("A new version is available."), t("Update")) { Updates.onAction() }
    UpdateState.Ready -> ToastMessage(Mood.Ok, t("Update ready to install."), t("Restart")) { Updates.onAction() }
}

/** Said once. An update that is ready is said again when the customer comes back to the app. */
@Composable
internal fun UpdateNotice() {
    val toasts = LocalToasts.current
    val shown = LocalPlatform.current.inForeground()
    LaunchedEffect(Updates.state, shown) {
        val state = Updates.state
        if (!shown) {
            if (state == UpdateState.Ready) Updates.said = UpdateState.None
        } else if (state != Updates.said) {
            Updates.said = state
            updateMessage(state)?.let { toasts.show(it.mood, it.text, it.action, it.onAction) }
        }
    }
}
