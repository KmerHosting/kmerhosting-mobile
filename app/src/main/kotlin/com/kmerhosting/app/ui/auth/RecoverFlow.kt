package com.kmerhosting.app.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.auth.Cooldown
import com.kmerhosting.shared.auth.EmailProblem
import com.kmerhosting.shared.auth.Emails
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Address of the last recovery link asked on this phone: the link itself does not say whose it is. */
internal const val RECOVERY_EMAIL = "recovery_email"

/** Sends one kind of email: human check, call, then the wait before the next one. */
internal class EmailSender(val wait: Cooldown, private val send: suspend (email: String, captcha: String) -> Unit) {
    val check = HumanCheck()
    var busy by mutableStateOf(false)
        private set
    var left by mutableStateOf(wait.left())
        private set

    /** Null when the email is on its way, otherwise what to say. */
    suspend fun send(email: String, online: Boolean): String? {
        if (!online) return t("This action needs a connection. Nothing was sent.")
        busy = true
        return try {
            val token = check.token() ?: return t("Try again in a moment.")
            send(email, token)
            wait.start()
            tick()
            null
        } catch (error: ApiError) {
            failureText(error, error.waitMinutes ?: if (wait.left() > 0) minutes(wait.left()) else 5)
        } finally {
            busy = false
        }
    }

    fun tick() {
        left = wait.left()
    }
}

/** Counts the seconds down while the page is shown. */
@Composable
internal fun Countdown(sender: EmailSender) = LaunchedEffect(sender, sender.left > 0) {
    while (sender.left > 0) {
        delay(500)
        sender.tick()
    }
}

/** Forgotten password: the address, then "Check your email". */
@Composable
fun RecoverFlow(email: String, onClose: () -> Unit) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val sender = remember { EmailSender(Cooldown(kmer.prefs, kmer.clock, Cooldown.RECOVERY), kmer.auth::sendRecovery) }
    var typed by remember { mutableStateOf(email) }
    var error by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf<Job?>(null) }

    fun send() {
        val address = Emails.clean(typed)
        if (!Emails.isValid(address)) {
            error = emailProblemText(EmailProblem.Invalid)
            return
        }
        focus.clearFocus()
        sender.tick()
        if (sender.left > 0) {
            // The link is already on its way to this address; another address waits its turn.
            if (address == kmer.prefs.get(RECOVERY_EMAIL)) sent = true
            else toasts.show(Mood.Error, failureText(ApiError("wait", status = 429), minutes(sender.left)))
            return
        }
        running = scope.launch {
            val problem = sender.send(address, platform.online())
            if (problem != null) toasts.show(Mood.Error, problem) else {
                kmer.prefs.set(RECOVERY_EMAIL, address)
                typed = address
                sent = true
            }
        }
    }

    val back = {
        running?.cancel()
        if (sent) sent = false else onClose()
    }
    OnBack(action = back)
    val captcha: (@Composable () -> Unit)? = if (sender.check.running) ({ sender.check.Row() }) else null
    if (sent) {
        Countdown(sender)
        CheckEmailScreen(
            sentTo(t("If an account uses this address, a recovery link is on its way:"), typed), sender.left, t("Use another email"),
            sender.busy, captcha, platform::openMailApp, ::send, back,
        )
    } else {
        RecoverScreen(typed, { typed = it; error = null }, error, sender.busy, captcha = captcha, onBack = back, onSend = ::send)
    }
}

/**
 * "Check your email" after a sign-up. Also for a customer who signs in before opening the link:
 * [sendNow] then sends a new one, unless the last one is still on its way.
 */
@Composable
fun ConfirmEmail(email: String, sendNow: Boolean = false, onOther: () -> Unit) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val sender = remember { EmailSender(Cooldown(kmer.prefs, kmer.clock, Cooldown.CONFIRMATION), kmer.auth::resendConfirmation) }

    suspend fun resend() = sender.send(email, platform.online())?.let { toasts.show(Mood.Error, it) }

    LaunchedEffect(Unit) { if (sendNow && sender.left == 0) resend() }
    Countdown(sender)
    OnBack(action = onOther)
    CheckEmailScreen(
        sentTo(t("We sent a confirmation link to"), email, t("Open it to finish creating your account. Check your spam folder too.")), sender.left, t("Use a different email"),
        sender.busy, if (sender.check.running) ({ sender.check.Row() }) else null, platform::openMailApp, { scope.launch { resend() } }, onOther,
    )
}
