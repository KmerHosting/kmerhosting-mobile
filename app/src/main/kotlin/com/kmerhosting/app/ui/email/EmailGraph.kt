package com.kmerhosting.app.ui.email

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.hosting.OfflineModal
import com.kmerhosting.app.ui.hosting.ServiceProblem
import com.kmerhosting.app.ui.hosting.follow
import com.kmerhosting.app.ui.hosting.quietly
import com.kmerhosting.app.ui.hosting.rememberNow
import com.kmerhosting.app.ui.hosting.rememberService
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.EmailRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.email.EmailApi
import com.kmerhosting.shared.email.MailData
import com.kmerhosting.shared.email.Mailbox
import com.kmerhosting.shared.email.PasswordProblem
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One mailbox of the service [id]. */
data class MailboxRoute(override val id: String, val mailboxId: String) : EmailRoute

/** Email service of a domain and its mailboxes. */
@Composable
fun EmailGraph(route: EmailRoute) {
    val kmer = LocalKmer.current
    val account = accountState()
    val online = LocalPlatform.current.isOnline()
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    val api = remember(kmer) { EmailApi(kmer.backend, kmer.cache) }
    val source = rememberService(route.id)
    val service = source.details

    var mail by remember(account.open?.id) { mutableStateOf<MailData?>(api.saved()) }
    var failed by remember(account.open?.id) { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    suspend fun load() {
        failed = false
        failed = !kmer.quietly { mail = api.load() } && mail == null
    }
    LaunchedEffect(account.open?.id, online) { load() }

    val offlineSince = if (online) null else account.data?.savedAt
    val mailbox = (route as? MailboxRoute)?.let { opened -> mail?.mailboxes?.firstOrNull { it.id == opened.mailboxId } }
    val problem = source.problem
    when {
        problem != null -> ServiceProblem(problem)
        mailbox != null -> MailboxPage(api, mailbox, mayChange = service?.active == true && account.may(Permission.AccessServices), offlineSince)
        else -> EmailScreen(
            EmailView(service, service?.let { mail?.mailboxes(it) }, service?.let { mail?.domain(it) }?.mailboxLimit, failed, now, offlineSince),
            EmailActions(
                mailbox = { nav.open(MailboxRoute(route.id, it.id)) },
                billing = { nav.open(BillingRoute.Renewals) },
                support = { nav.open(SupportRoute.New(route.id)) },
                retry = {
                    scope.launch {
                        // The skeleton says that the mailboxes are being read again.
                        if (service != null && mail?.mailboxes(service).isNullOrEmpty()) mail = null
                        load()
                    }
                },
            ),
            refreshing,
            onRefresh = {
                if (!refreshing) scope.launch {
                    refreshing = true
                    coroutineScope {
                        launch { kmer.store.refresh() }
                        launch { source.reload() }
                        launch { load() }
                    }
                    refreshing = false
                }
            },
        )
    }
}

@Composable
private fun MailboxPage(api: EmailApi, mailbox: Mailbox, mayChange: Boolean, offlineSince: Long?) {
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    var changing by remember(mailbox.id) { mutableStateOf(false) }
    MailboxScreen(
        mailbox,
        onWebmail = { platform.openPage(EmailApi.WEBMAIL) },
        onPassword = if (mayChange) ({ changing = true }) else null,
        onCopy = {
            platform.copy(mailbox.email)
            toasts.show(Mood.Ok, t("Address copied."))
        },
        offlineSince = offlineSince,
    ) { if (changing) ChangePassword(api, mailbox) { changing = false } }
}

private val PasswordProblem.sentence: String get() = when (this) {
    PasswordProblem.TooShort -> t("Use at least 10 characters.")
    PasswordProblem.TooLong -> t("10 to 128 characters.")
}

/** The password lives in this window only and leaves with it. */
@Composable
private fun BoxScope.ChangePassword(api: EmailApi, mailbox: Mailbox, onClose: () -> Unit) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var offlineAsked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Once the window is in place, or the keyboard would open under it.
        delay(260)
        focus.requestFocus()
    }

    fun submit() {
        if (busy || password.isEmpty()) return
        error = PasswordProblem.of(password)?.sentence
        if (error != null) return
        if (!platform.online()) {
            offlineAsked = true
            return
        }
        busy = true
        scope.launch {
            try {
                api.changePassword(mailbox.id, password)
                toasts.show(Mood.Ok, t("Mailbox password changed."))
                onClose()
            } catch (refusal: ApiError) {
                kmer.follow(refusal)
                // Without an answer nobody knows whether it was changed: saying it again is safe.
                error = if (refusal.offline) t("No answer was received. Set the password again to be sure.")
                else PasswordProblem.of(refusal)?.sentence ?: t("Unable to change the password. Try again in a moment.")
            } finally {
                busy = false
            }
        }
    }

    MailboxPasswordSheet(
        mailbox.email, password,
        onChange = {
            password = it
            error = null
        },
        error = error, busy = busy, field = Modifier.focusRequester(focus), onClose = onClose, onSubmit = ::submit,
    )
    if (offlineAsked) OfflineModal({ offlineAsked = false }) {
        offlineAsked = false
        submit()
    }
}
