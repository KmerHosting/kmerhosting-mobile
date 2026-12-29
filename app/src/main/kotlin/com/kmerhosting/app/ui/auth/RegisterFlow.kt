package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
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
import com.kmerhosting.shared.auth.Cooldown
import com.kmerhosting.shared.auth.EmailProblem
import com.kmerhosting.shared.auth.Emails
import com.kmerhosting.shared.auth.Passwords
import com.kmerhosting.shared.auth.PhoneCountries
import com.kmerhosting.shared.net.ApiError
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class RegisterStep { Email, Form, Sent }

/** Opens an account: email, details, then the confirmation link. */
@Composable
fun RegisterFlow(onSignIn: () -> Unit, onLanguage: () -> Unit, onGoogle: () -> Unit, onGithub: () -> Unit, over: @Composable BoxScope.() -> Unit) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val check = remember { HumanCheck() }
    val passwords = remember { Passwords(kmer.http, kmer.crypto) }
    var step by remember { mutableStateOf(RegisterStep.Email) }
    var choosing by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf<Job?>(null) }
    var view by remember {
        val country = PhoneCountries.of(platform.phoneCountry())
        mutableStateOf(RegisterView(country = country?.code.orEmpty(), calling = prefilled(country?.calling)))
    }

    /** Checks on the phone first, then the public lists, the human check, and the account. */
    suspend fun create() {
        val weak = passwordProblem(view.password)
        val different = if (view.confirm != view.password) t("Passwords do not match.") else null
        val unknown = PhoneCountries.digits(view.calling).isNotEmpty() && !PhoneCountries.isKnown(view.calling)
        view = view.copy(passwordError = weak, confirmError = different, callingWrong = unknown)
        if (weak != null || different != null || unknown) return
        if (!platform.online()) return toasts.show(Mood.Error, t("This action needs a connection. Nothing was sent."))
        view = view.copy(busy = true)
        try {
            if (passwords.isLeaked(view.password)) {
                view = view.copy(passwordError = leakedPassword())
                return
            }
            val token = check.token() ?: return toasts.show(Mood.Error, t("Try again in a moment."))
            val session = kmer.auth.signUp(view.email, view.password, token, details(view))
            Cooldown(kmer.prefs, kmer.clock, Cooldown.CONFIRMATION).start()
            if (session != null) kmer.sessions.save(session) else step = RegisterStep.Sent
        } catch (error: ApiError) {
            val refused = Emails.refusal(error)
            when {
                refused != null -> {
                    view = view.copy(emailError = emailProblemText(refused))
                    step = RegisterStep.Email
                }
                error.code == "weak_password" -> view = view.copy(passwordError = passwordRule())
                else -> toasts.show(Mood.Error, failureText(error))
            }
        } finally {
            view = view.copy(busy = false)
        }
    }

    val back = {
        running?.cancel()
        step = RegisterStep.Email
    }
    OnBack { if (step == RegisterStep.Email) onSignIn() else back() }
    when (step) {
        RegisterStep.Email -> RegisterScreen(
            view, { view = it }, onLanguage, onGoogle, onGithub,
            onContinue = {
                val problem = Emails.problem(view.email)
                view = view.copy(email = view.email.trim(), emailError = problem?.let(::emailProblemText))
                if (problem == null) step = RegisterStep.Form
            },
            onSignIn, over,
        )
        RegisterStep.Form -> RegisterFormScreen(
            view.copy(
                countryName = if (view.country.isEmpty()) "" else platform.countryName(view.country),
                // A known code of another country is only pointed out: a customer may live abroad.
                callingWrong = view.callingWrong || (PhoneCountries.isKnown(view.calling) && !PhoneCountries.matches(view.calling, view.country)),
            ),
            { view = it.copy(callingWrong = view.callingWrong && it.calling == view.calling) }, back,
            onCountry = {
                focus.clearFocus()
                choosing = true
            },
            onSubmit = {
                focus.clearFocus()
                running = scope.launch { create() }
            },
            captcha = if (check.running) ({ check.Row() }) else null,
        ) {
            if (choosing) CountrySheet(countryRows(view.country), view.country, { choosing = false }) { chosen ->
                val before = PhoneCountries.of(view.country)?.calling.orEmpty()
                val untouched = PhoneCountries.digits(view.calling) == before || view.calling.isEmpty()
                view = view.copy(country = chosen.code, calling = if (untouched) prefilled(chosen.calling) else view.calling, callingWrong = false)
                choosing = false
            }
        }
        RegisterStep.Sent -> ConfirmEmail(view.email, onOther = back)
    }
}

fun emailProblemText(problem: EmailProblem): String = when (problem) {
    EmailProblem.Invalid -> t("This email address doesn't look valid. Please check it and try again.")
    EmailProblem.Disposable -> t("We can't accept temporary or disposable email addresses. Please sign up with a permanent email address (for example Gmail, Outlook or your company email).")
    EmailProblem.NotAccepted -> t("Sign-ups with this email provider aren't accepted. Please use another address (for example Gmail, Outlook or your company email), or contact support.")
    EmailProblem.Deleted -> t("This email address belonged to a deleted account and can't be used yet. Please use another address.")
}

private fun prefilled(calling: String?) = if (calling.isNullOrEmpty()) "" else "+$calling"

private fun details(view: RegisterView): Map<String, Any?> = mapOf(
    "full_name" to view.name.trim().take(120),
    "phone" to view.phone.filter { it in '0'..'9' }.take(20),
    "country_code" to PhoneCountries.digits(view.calling),
    "country" to view.country.uppercase(),
    "timezone" to TimeZone.getDefault().id,
    "source" to "kmerhosting_android",
    "newsletter_opt_in" to view.newsletter,
    "preferred_language" to I18n.language.code,
    "preferred_language_source" to "detected",
)
