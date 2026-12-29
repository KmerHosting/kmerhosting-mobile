package com.kmerhosting.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

/** Action refused because the phone has no network, kept until the customer answers [OfflineModal]. */
internal object Offline {
    var retry: (() -> Unit)? by mutableStateOf(null)
}

/** To put once above all screens: what can happen anywhere in the app, whatever is open. */
@Composable
fun BoxScope.CommonWindows() {
    val store = LocalKmer.current.store
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val back = t("You are back online.")
    WhenBackOnline {
        toasts.show(Mood.Ok, back)
        store.refresh()
    }
    val lost = accountState().lostAccess
    LaunchedEffect(lost) {
        if (lost == null) return@LaunchedEffect
        // The screens of the lost account close; the person's own account is read again.
        nav.reset()
        store.refresh()
    }
    if (lost != null) AccessRemovedModal(lost, store::forgetLostAccess)
    Offline.retry?.let { retry ->
        OfflineModal(onClose = { Offline.retry = null }) {
            Offline.retry = null
            retry()
        }
    }
}

@Composable
fun BoxScope.OfflineModal(onClose: () -> Unit, onRetry: () -> Unit) =
    Modal(t("You are offline"), listOf(ModalButton(t("Close"), Kind.Outline, onClick = onClose), ModalButton(t("Try again"), onClick = onRetry)), onClose) {
        ModalText(t("This action needs a connection. Nothing was sent."))
    }

/** The owner of [account] removed this person while the account was open. */
@Composable
fun BoxScope.AccessRemovedModal(account: String, onClose: () -> Unit) =
    Modal(t("You no longer have access to {0}", account), listOf(ModalButton(t("OK"), onClick = onClose)), onClose) {
        ModalText(t("Its owner removed your access. You are back on your own account."))
    }

/** Runs each time the network returns, for a screen to read its data again. Not at the first display. */
@Composable
fun WhenBackOnline(action: suspend () -> Unit) {
    val online = LocalPlatform.current.isOnline()
    val latest by rememberUpdatedState(action)
    val was = remember { mutableStateOf(online) }
    LaunchedEffect(online) {
        val returned = online && !was.value
        was.value = online
        if (returned) latest()
    }
}

/** First line of a page that shows data saved on this phone. Draws nothing while the server answers. */
@Composable
fun OfflineLine() {
    val state = accountState()
    val savedAt = state.data?.savedAt ?: return
    if (state.offline || !LocalPlatform.current.isOnline()) OfflineLine(savedAt)
}

@Composable
fun OfflineLine(savedAt: Long) = Row(
    Modifier.fillMaxWidth().background(kh.l1, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Icon(Carbon.WifiOff, 18.dp, kh.t2)
    val text = if (formats.isToday(savedAt)) t("Offline. Last updated today at {0}.", formats.time(savedAt)) else t("Offline. Last updated on {0}.", formats.day(savedAt))
    Txt(text, Modifier.weight(1f), 13, 18)
}
