package com.kmerhosting.app.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.opening.NoNetworkScreen
import com.kmerhosting.app.ui.opening.OpeningScreen
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.opening.CustomerStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The account behind the opening. What the phone already knows opens the app at once and is refreshed behind. */
@Composable
internal fun SignedIn(session: Session, foreground: Boolean, content: @Composable () -> Unit) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    // Before the first frame: with data on the phone, the opening is never seen.
    val start = remember { CustomerStart(kmer.account, kmer.store, kmer.prefs).also { if (!it.open(session.userId)) nav.reset() } }
    val account = accountState()
    val online = platform.isOnline()
    var attempt by remember { mutableStateOf(0) }
    var answered by remember { mutableStateOf(0) }
    var slow by remember { mutableStateOf(false) }

    LaunchedEffect(foreground, online, attempt) {
        while (foreground) {
            start.load(online, { I18n.language.code }, platform::setLanguage)
            answered = attempt
            // Without a network, its return starts this again.
            if (online) delay(REFRESH) else break
        }
    }
    LaunchedEffect(attempt) {
        slow = false
        delay(6_000)
        slow = true
    }

    val error = account.error
    val offline = error?.offline == true
    val opened = account.data != null || (error != null && !offline)
    when {
        error?.code == "account_unavailable" && account.open == null ->
            SuspendedScreen({ platform.openApp("mailto:${Config.SUPPORT_EMAIL}") }) { scope.launch { kmer.sessions.signOut() } }
        !opened && answered == attempt && !account.loading && (offline || !online) -> NoNetworkScreen { attempt++ }
        else -> Box(Modifier.fillMaxSize()) {
            // Without data but with an answer, the home says what went wrong and offers to try again.
            if (opened) Inside(content)
            AnimatedVisibility(!opened, enter = EnterTransition.None, exit = fadeOut(tween(220))) { OpeningScreen(slow) }
        }
    }
}

/** First sign-in on this phone: two short offers. Then the app, behind its lock when there is one. */
@Composable
private fun Inside(content: @Composable () -> Unit) {
    val nav = LocalNavigator.current
    val prefs = LocalKmer.current.prefs
    var first by remember { mutableStateOf(prefs.get(FIRST_STEPS) == null) }
    if (first) FirstSteps {
        prefs.set(FIRST_STEPS, "done")
        first = false
    } else LockGate {
        DisposableEffect(nav) {
            nav.covered = false
            onDispose { nav.covered = true }
        }
        content()
    }
}

private const val FIRST_STEPS = "first-steps"
