package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.Config
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.LastSignIn
import com.kmerhosting.shared.opening.CustomerStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

/**
 * Everything before the session: sign-in, new account, lost password.
 * [endedFor]: address of the session that has just ended, or null. [returned]: address that brought the customer
 * back from the browser; [onReturned] tells that it is read. [scope] outlives these pages.
 */
@Composable
internal fun SignedOut(kmer: Kmer, scope: CoroutineScope, endedFor: String?, returned: String?, onReturned: () -> Unit) {
    val platform = LocalPlatform.current
    val steps = remember { SignInSteps(kmer, platform, scope, endedFor.orEmpty()) }
    LaunchedEffect(returned) {
        if (returned != null) {
            onReturned()
            steps.finishBrowser(returned)
        }
    }
    var language by remember { mutableStateOf(false) }
    val over: @Composable BoxScope.() -> Unit = {
        if (language) LanguageSheet(
            I18n.language.code,
            onSelect = {
                platform.setLanguage(it.code)
                kmer.prefs.set(CustomerStart.CHOSEN, it.code)
                language = false
            },
            onClose = { language = false },
        )
        steps.offlineRetry?.let { retry ->
            OfflineModal(
                onRetry = {
                    steps.offlineRetry = null
                    retry()
                },
                onClose = { steps.offlineRetry = null },
            )
        }
    }
    OnBack(steps.page != SignInSteps.Page.SignIn) { steps.page = SignInSteps.Page.SignIn }
    when (steps.page) {
        SignInSteps.Page.SignIn -> SignInPage(steps, endedFor != null, language, { language = true }, over)
        SignInSteps.Page.Register -> RegisterFlow({ steps.page = SignInSteps.Page.SignIn }, { language = true }, steps::google, steps::github, over)
        SignInSteps.Page.Recover -> RecoverFlow(steps.email.trim()) { steps.page = SignInSteps.Page.SignIn }
        SignInSteps.Page.Confirm -> ConfirmEmail(steps.email.trim(), sendNow = true) { steps.page = SignInSteps.Page.SignIn }
        SignInSteps.Page.TooMany -> TooManyAttemptsScreen(steps.minutes) { steps.page = SignInSteps.Page.SignIn }
        SignInSteps.Page.Suspended -> SuspendedScreen({ platform.openApp("mailto:${Config.SUPPORT_EMAIL}") }) { steps.page = SignInSteps.Page.SignIn }
    }
}

@Composable
private fun SignInPage(steps: SignInSteps, ended: Boolean, languageOpen: Boolean, onLanguage: () -> Unit, over: @Composable BoxScope.() -> Unit) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val keyboard = LocalFocusManager.current
    val focus = remember { SignInFocus() }
    val last = remember { LastSignIn.read(kmer.prefs, kmer.clock.now())?.method }
    val trouble = steps.trouble
    val noticeFocus = remember { FocusRequester() }

    // A check that gives nothing for so long will not: say it, and let the customer start again. One that asks
    // the customer for a touch waits for them.
    LaunchedEffect(steps.checking, steps.touchAsked) {
        if (steps.checking && !steps.touchAsked) {
            delay(30_000)
            steps.checkIsStuck()
        }
    }
    // On a small phone the page is scrolled down to the button: the message comes into view, and is read aloud.
    LaunchedEffect(trouble) { if (trouble != null) runCatching { noticeFocus.requestFocus() } }

    SignInScreen(
        SignInView(
            steps.email, steps.password, steps.emailWrong,
            if (steps.passwordRefused) t("Incorrect email or password.") else if (steps.passwordMissing) "" else null,
            steps.busy, steps.checking, steps.checkStuck, last,
        ),
        onEmail = steps::changeEmail,
        onPassword = steps::changePassword,
        onGoogle = {
            keyboard.clearFocus()
            steps.google()
        },
        onGithub = {
            keyboard.clearFocus()
            steps.github()
        },
        onForgot = { steps.page = SignInSteps.Page.Recover },
        onSubmit = {
            when (steps.missing()) {
                SignInSteps.Missing.Email -> focus.email.requestFocus()
                SignInSteps.Missing.Password -> focus.password.requestFocus()
                null -> {
                    keyboard.clearFocus()
                    steps.submit()
                }
            }
        },
        onRegister = { steps.page = SignInSteps.Page.Register },
        onLanguage = onLanguage,
        focus = focus,
        compact = LocalBars.current.keyboard > 0.dp && !languageOpen,
        notice = when {
            trouble != null -> ({
                Box(Modifier.focusRequester(noticeFocus).focusable()) { Note(Mood.Error, t("Sign-in unavailable"), t(trouble)) }
            })
            ended -> ({ Note(Mood.Info, t("Your session has ended"), t("Sign in again to continue.")) })
            else -> null
        },
        captcha = if (steps.checkWanted) ({ platform.Captcha(steps.round, Modifier, { steps.touchAsked = it }, steps::captcha) }) else null,
        over = over,
    )
}
