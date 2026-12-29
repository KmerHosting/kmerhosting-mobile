package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalSettings
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Logo
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.UnlockResult
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import kotlinx.coroutines.launch

/** Time out of the app after which it locks again. */
private const val AWAY_MILLIS = 60_000L

/** The owner of the phone was recognized. Lives as long as the app: closing it locks it. */
internal object Recognized {
    var now by mutableStateOf(false)
}

/**
 * Asks for the fingerprint, the face or the phone PIN at the opening and after a minute out of the app,
 * when the customer turned it on. The screen that was open stays alive under the lock and comes back as it was.
 */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    val settings = LocalSettings.current
    val clock = LocalKmer.current.clock
    val shown = LocalPlatform.current.inForeground()
    var leftAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(shown) {
        if (!shown) leftAt = clock.now()
        else {
            if (leftAt?.let { clock.now() - it >= AWAY_MILLIS } == true) Recognized.now = false
            leftAt = null
        }
    }
    // Read here and not only in the effect: nothing of the account is drawn before the lock.
    val late = shown && leftAt?.let { clock.now() - it >= AWAY_MILLIS } == true
    val locked = settings.locked && (!Recognized.now || late)
    var started by remember { mutableStateOf(!locked) }
    if (!locked) started = true
    Box(Modifier.fillMaxSize()) {
        if (started) Box(if (locked) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) { content() }
        if (locked) Locked(shown)
    }
}

@Composable
private fun Locked(shown: Boolean) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val platform = LocalPlatform.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val name = accountState().data?.summary?.profile?.fullName.orEmpty()
    var asking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UnlockResult?>(null) }

    fun ask() {
        if (asking) return
        asking = true
        result = null
        platform.unlock(t("Unlock KmerHosting"), name) {
            asking = false
            result = it
            if (it == UnlockResult.Unlocked) Recognized.now = true
        }
    }
    LaunchedEffect(shown) {
        focus.clearFocus()
        // Once closed, the phone's window comes back only when asked: its PIN page also hides the app for a moment.
        if (shown && result == null) ask()
    }
    OnBack { }
    LockScreen(
        choices = result != null && result != UnlockResult.Unlocked, failed = result == UnlockResult.Failed, onRetry = ::ask,
        onSignIn = {
            // The next sign-in proves who holds the phone.
            Recognized.now = true
            nav.reset()
            kmer.store.clear()
            scope.launch { kmer.sessions.signOut() }
        },
    )
}

/** Page under the phone's own window. [choices]: that window is closed, the customer decides what to do. */
@Composable
fun LockScreen(choices: Boolean = false, failed: Boolean = false, onRetry: () -> Unit = {}, onSignIn: () -> Unit = {}) =
    Box(Modifier.fillMaxSize().background(kh.bg).clickable(remember { MutableInteractionSource() }, null) { }) {
        Page(padding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 40.dp), gap = 0.dp) {
            Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                Logo(64.dp)
                Spacer(Modifier.height(24.dp))
                Txt(t("KmerHosting is locked"), size = 18, line = 24, weight = 600, align = TextAlign.Center)
                if (failed) {
                    Spacer(Modifier.height(8.dp))
                    Sub(t("Fingerprint not recognized."), align = TextAlign.Center)
                }
                if (choices) {
                    Spacer(Modifier.height(28.dp))
                    KhButton(t("Try again"), Modifier.width(200.dp), onClick = onRetry)
                    Spacer(Modifier.height(20.dp))
                    Link(t("Sign in again"), onClick = onSignIn)
                }
            }
        }
    }
