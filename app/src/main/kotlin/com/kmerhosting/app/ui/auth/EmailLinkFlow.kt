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
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.EmailLink
import com.kmerhosting.shared.auth.Passwords
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Finishes what the link of an email started. Any other address opens in the browser. */
@Composable
fun EmailLinkFlow(link: String, onDone: () -> Unit) {
    val platform = LocalPlatform.current
    val read = remember(link) { EmailLink.of(link) }
    when {
        read == null -> LaunchedEffect(link) {
            platform.openPage(link)
            onDone()
        }
        read.recovery -> NewPasswordFlow(read, onDone)
        else -> ConfirmFlow(read, onDone)
    }
}

/** The person of the link becomes the one signed in on this phone. */
private fun Kmer.open(session: Session) {
    if (sessions.session?.userId != session.userId) store.clear()
    sessions.save(session)
}

private enum class ConfirmStep { Working, Done, Failed }

@Composable
private fun ConfirmFlow(link: EmailLink, onDone: () -> Unit) {
    val kmer = LocalKmer.current
    val toasts = LocalToasts.current
    var step by remember { mutableStateOf(ConfirmStep.Working) }
    // Kept for a second try: the link itself works once.
    var session by remember { mutableStateOf<Session?>(null) }
    LaunchedEffect(step) {
        if (step != ConfirmStep.Working) return@LaunchedEffect
        try {
            val opened = session ?: kmer.auth.useLink(link.type, link.token).also { session = it }
            kmer.open(opened)
            kmer.account.ensureProfile(I18n.language.code)
            step = ConfirmStep.Done
        } catch (error: ApiError) {
            if (session == null && error.status in 400..404) {
                // Often opened twice, the account being ready already: signing in tells.
                toasts.show(Mood.Warn, t("This link has expired"))
                onDone()
            } else step = ConfirmStep.Failed
        }
    }
    OnBack { if (step != ConfirmStep.Working) onDone() }
    when (step) {
        ConfirmStep.Working -> LinkWorkingScreen()
        ConfirmStep.Done -> EmailConfirmedScreen(onDone)
        ConfirmStep.Failed -> LinkFailedScreen(onDone) { step = ConfirmStep.Working }
    }
}

private enum class PasswordStep { Form, Code, Done, Expired, NewLink }

@Composable
private fun NewPasswordFlow(link: EmailLink, onDone: () -> Unit) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val passwords = remember { Passwords(kmer.http, kmer.crypto) }
    val email = remember { kmer.prefs.get(RECOVERY_EMAIL) }
    var step by remember { mutableStateOf(PasswordStep.Form) }
    var session by remember { mutableStateOf<Session?>(null) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun save(with: Session) {
        try {
            kmer.auth.setPassword(with, password)
        } catch (error: ApiError) {
            when (error.code) {
                "insufficient_aal" -> if (with.needsCode) step = PasswordStep.Code else throw error
                "same_password" -> passwordError = t("Choose a password different from the current one.")
                "weak_password" -> passwordError = passwordRule()
                else -> throw error
            }
            if (error.code != "insufficient_aal") step = PasswordStep.Form
            return
        }
        // From here the password is changed, whatever comes next.
        kmer.prefs.set(RECOVERY_EMAIL, null)
        kmer.open(with)
        try {
            kmer.auth.signOut(with.accessToken, "others")
        } catch (_: ApiError) {
            // The other phones keep their session until it ends by itself.
        }
        try {
            withTimeoutOrNull(10_000) { kmer.account.ensureProfile(I18n.language.code) }
        } catch (_: ApiError) {
            // The next screen reads the account again and says what is wrong.
        }
        step = PasswordStep.Done
    }

    /** The link is used only now: opening the page by mistake does not spend it. */
    suspend fun submit() {
        passwordError = passwordProblem(password)
        confirmError = if (confirm != password) t("Passwords do not match.") else null
        if (passwordError != null || confirmError != null) return
        if (!platform.online()) return toasts.show(Mood.Error, t("This action needs a connection. Nothing was sent."))
        busy = true
        try {
            if (passwords.isLeaked(password)) {
                passwordError = leakedPassword()
                return
            }
            val opened = session ?: try {
                kmer.auth.useLink(link.type, link.token).also { session = it }
            } catch (error: ApiError) {
                if (error.status !in 400..404) throw error
                step = PasswordStep.Expired
                return
            }
            save(opened)
        } catch (error: ApiError) {
            toasts.show(Mood.Error, failureText(error))
        } finally {
            busy = false
        }
    }

    OnBack { if (!busy) onDone() }
    when (step) {
        PasswordStep.Form -> NewPasswordScreen(
            email, password, confirm, passwordError, confirmError, busy,
            { password = it; passwordError = null }, { confirm = it; confirmError = null }, { if (!busy) onDone() },
            onSubmit = {
                focus.clearFocus()
                scope.launch { submit() }
            },
        )
        PasswordStep.Code -> CodeStep(
            session?.factors.orEmpty(),
            confirm = { factor, code ->
                val opened = kmer.auth.confirmCode(session!!, factor, code)
                session = opened
                save(opened)
            },
            onOther = onDone,
        )
        PasswordStep.Done -> PasswordChangedScreen(onDone)
        PasswordStep.Expired -> LinkExpiredScreen(onDone) { step = PasswordStep.NewLink }
        PasswordStep.NewLink -> RecoverFlow(email.orEmpty(), onDone)
    }
}
