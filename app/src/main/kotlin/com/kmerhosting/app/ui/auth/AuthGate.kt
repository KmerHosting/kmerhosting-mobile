package com.kmerhosting.app.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.Incoming
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.home.Updates
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.opening.LocalVersionCode
import com.kmerhosting.app.ui.opening.MaintenanceScreen
import com.kmerhosting.app.ui.opening.OpeningScreen
import com.kmerhosting.app.ui.opening.UpdateRequiredScreen
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.auth.SignIn
import com.kmerhosting.shared.opening.CustomerStart
import com.kmerhosting.shared.opening.PlatformStatus
import com.kmerhosting.shared.opening.PlatformStatusApi
import kotlinx.coroutines.delay

/**
 * Decides what is on the screen: opening, sign-in, two-factor, lock, or a reason to wait. [content] is shown only to
 * a signed-in customer. The open screens live in the navigator, so they are found again after a new sign-in.
 */
@Composable
fun AuthGate(content: @Composable () -> Unit) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    val installed = LocalVersionCode.current
    val foreground = platform.inForeground()
    val state by kmer.sessions.state.collectAsState()

    val statusApi = remember { PlatformStatusApi(kmer.http, kmer.userAgent) }
    var status by remember { mutableStateOf(PlatformStatus()) }
    var statusAsked by remember { mutableStateOf(0) }
    var statusRead by remember { mutableStateOf(0) }
    LaunchedEffect(foreground, statusAsked) {
        while (foreground) {
            status = statusApi.read()
            statusRead = statusAsked
            Updates.follow(status.offersUpdate(installed), platform)
            delay(if (status.maintenance) 60_000 else REFRESH)
        }
    }

    var emailLink by remember { mutableStateOf<String?>(null) }
    var returned by remember { mutableStateOf<String?>(null) }
    val link = Incoming.link
    LaunchedEffect(link) {
        // Anything else, a notification for example, is read by the screens behind the gate.
        if (link == null) return@LaunchedEffect
        if (SignIn.isReturn(link)) returned = link else if (isEmailLink(link)) emailLink = link else return@LaunchedEffect
        Incoming.link = null
    }

    LaunchedEffect(state is SessionManager.State.SignedOut) {
        if (state is SessionManager.State.SignedOut) {
            CustomerStart(kmer.account, kmer.store, kmer.prefs).forget()
            nav.reset()
        }
    }

    val current = state
    val opened = emailLink
    when {
        status.requiresUpdate(installed) -> UpdateRequiredScreen(platform::startUpdate)
        status.maintenance && statusRead < statusAsked -> OpeningScreen()
        status.maintenance -> MaintenanceScreen(expectedEnd(status.expectedEnd, kmer.clock.now())) { statusAsked++ }
        opened != null -> key(opened) { EmailLinkFlow(opened) { emailLink = null } }
        current is SessionManager.State.CodeNeeded -> CodeFlow(current.session)
        current is SessionManager.State.SignedIn -> key(current.session.userId) { SignedIn(current.session, foreground, content) }
        else -> SignedOut(kmer, scope, (current as? SessionManager.State.Ended)?.email, returned) { returned = null }
    }
    // Back from the browser with a session already open: there is nothing left to finish.
    LaunchedEffect(returned, current) { if (returned != null && current is SessionManager.State.SignedIn) returned = null }
}

/** How often the account and the platform are read again while the app is on the screen. */
internal const val REFRESH = 5 * 60_000L

/** The site keeps these addresses for the emails of the account. */
private fun isEmailLink(link: String) = link.startsWith("${Config.DASH_URL}/auth/callback") || link.startsWith("${Config.DASH_URL}/reset-password")

/** "11:30 AM", with the day when it is not today. Nothing once the moment has passed. */
@Composable
private fun expectedEnd(iso: String?, now: Long): String? {
    val end = formats.millis(iso)?.takeIf { it > now } ?: return null
    return if (formats.isToday(end)) formats.time(end) else t("{0}, {1}", formats.day(end), formats.time(end))
}
