package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalSettings
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.MessagePage
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.UnlockResult

private enum class FirstStep(val key: String) { Unlock("asked_unlock"), Notifications("asked_notifications") }

/** After the first sign-in on this phone: the fingerprint, then the notifications. Each question is asked once. */
@Composable
fun FirstSteps(onDone: () -> Unit) {
    val prefs = LocalKmer.current.prefs
    val platform = LocalPlatform.current
    val settings = LocalSettings.current

    fun next(): FirstStep? = FirstStep.entries.firstOrNull { step ->
        prefs.get(step.key) == null && when (step) {
            FirstStep.Unlock -> !settings.locked && platform.unlockAvailable()
            FirstStep.Notifications -> !platform.notificationsAllowed()
        }
    }

    var step by remember { mutableStateOf(next()) }
    var waiting by remember { mutableStateOf(false) }

    fun answered(asked: FirstStep) {
        waiting = false
        prefs.set(asked.key, "yes")
        step = next()
    }

    LaunchedEffect(step) { if (step == null) onDone() }
    val current = step ?: return
    val skip = { if (!waiting) answered(current) }
    OnBack(action = skip)
    when (current) {
        FirstStep.Unlock -> OfferUnlockScreen(
            onTurnOn = {
                if (!waiting) {
                    waiting = true
                    platform.unlock(t("Unlock KmerHosting"), "") { result ->
                        if (result == UnlockResult.Unlocked) {
                            Recognized.now = true
                            settings.lock(true)
                            answered(current)
                        } else waiting = false
                    }
                }
            },
            onSkip = skip,
        )
        FirstStep.Notifications -> OfferNotificationsScreen(
            onAllow = {
                if (!waiting) {
                    waiting = true
                    platform.askNotifications { answered(current) }
                }
            },
            onSkip = skip,
        )
    }
}

@Composable
fun OfferUnlockScreen(onTurnOn: () -> Unit = {}, onSkip: () -> Unit = {}) = MessagePage(
    Carbon.FingerprintRecognition, t("Unlock with your fingerprint"),
    t("Open the app faster and keep your services private if someone else holds your phone."), onBack = onSkip,
) {
    KhButton(t("Turn on"), Modifier.fillMaxWidth(), onClick = onTurnOn)
    Spacer(Modifier.height(20.dp))
    Link(t("Not now"), onClick = onSkip)
}

@Composable
fun OfferNotificationsScreen(onAllow: () -> Unit = {}, onSkip: () -> Unit = {}) = MessagePage(
    Carbon.Notification, t("Know before it matters"),
    t("Get an alert when a service is about to expire, when support replies, or when someone signs in to your account."), onBack = onSkip,
) {
    KhButton(t("Allow notifications"), Modifier.fillMaxWidth(), onClick = onAllow)
    Spacer(Modifier.height(20.dp))
    Link(t("Not now"), onClick = onSkip)
}
