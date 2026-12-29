package com.kmerhosting.app.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.platform.OutsideSignIn
import com.kmerhosting.app.ui.platform.Platform
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.SignIn
import com.kmerhosting.shared.auth.Emails
import com.kmerhosting.shared.auth.SignInProblem
import com.kmerhosting.shared.auth.SignInRefusal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What happens on the sign-in page. The robot check starts as soon as something is typed, so most of the time its
 * answer is there before the button is touched; otherwise the button waits for it. A check is good for one attempt.
 */
internal class SignInSteps(private val kmer: Kmer, private val platform: Platform, private val scope: CoroutineScope, email: String) {
    enum class Page { SignIn, Register, Recover, Confirm, TooMany, Suspended }
    enum class Missing { Email, Password }

    private val signIn = SignIn(kmer, scope)

    var page by mutableStateOf(Page.SignIn)
    var email by mutableStateOf(email)
        private set
    var password by mutableStateOf("")
        private set
    var emailWrong by mutableStateOf(false)
        private set
    var passwordMissing by mutableStateOf(false)
        private set
    var passwordRefused by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    /** English sentence of the message above the buttons, or null. */
    var trouble by mutableStateOf<String?>(null)
        private set

    /** Set when an action was asked without a network: what to do again. */
    var offlineRetry by mutableStateOf<(() -> Unit)?>(null)
    var minutes by mutableStateOf(5)
        private set

    var round by mutableStateOf(0)
        private set
    var checking by mutableStateOf(false)
        private set
    /** The robot check waits for a touch of the customer. */
    var touchAsked by mutableStateOf(false)
    private var stuck by mutableStateOf(false)
    private var token by mutableStateOf<String?>(null)
    val checkStuck: Boolean get() = stuck && token == null
    val checkWanted: Boolean get() = email.isNotBlank() || password.isNotEmpty()
    private var refusedChecks = 0

    /** The window of Google is open, or about to be. */
    private var outside = false

    fun changeEmail(value: String) {
        email = value
        emailWrong = false
        passwordRefused = false
    }

    fun changePassword(value: String) {
        password = value
        passwordMissing = false
        passwordRefused = false
    }

    /** First field to correct, colored, or null when the form can go. */
    fun missing(): Missing? {
        emailWrong = !ADDRESS.matches(email.trim())
        passwordMissing = password.isEmpty()
        return if (emailWrong) Missing.Email else if (passwordMissing) Missing.Password else null
    }

    fun submit() {
        if (busy || checking) return
        if (offline(::submit)) return
        trouble = null
        passwordRefused = false
        val ready = token
        if (ready != null) return send(ready)
        if (stuck) round++
        stuck = false
        checking = true
    }

    /** Answer of the robot check; null when it expired or failed, it then tries again by itself. */
    fun captcha(value: String?) {
        token = value
        if (value != null && checking) send(value)
    }

    fun checkIsStuck() {
        checking = false
        stuck = true
        trouble = NO_ANSWER
    }

    private fun send(captcha: String) {
        checking = false
        stuck = false
        token = null
        run { signIn.withPassword(email, password, captcha).also { if (it != null) round++ } }
    }

    fun google() {
        if (busy || outside || offline(::google)) return
        outside = true
        trouble = null
        platform.signInWithGoogle { result ->
            outside = false
            when (result) {
                is OutsideSignIn.GoogleToken -> {
                    page = Page.SignIn
                    run { signIn.withGoogle(result.idToken, result.nonce) }
                }
                OutsideSignIn.Failed -> openBrowser("google")
                OutsideSignIn.Cancelled -> Unit
            }
        }
    }

    fun github() {
        if (busy || outside || offline(::github)) return
        trouble = null
        openBrowser("github")
    }

    fun finishBrowser(link: String) {
        page = Page.SignIn
        trouble = null
        run { signIn.finish(link) }
    }

    private fun openBrowser(provider: String) = platform.openPage(signIn.browserAddress(provider))

    private fun offline(retry: () -> Unit): Boolean {
        if (platform.online()) return false
        offlineRetry = retry
        return true
    }

    private fun run(attempt: suspend () -> SignInRefusal?) {
        if (busy) return
        busy = true
        scope.launch {
            val refusal = attempt()
            // After a success the button keeps waiting until the page closes.
            busy = refusal == null && kmer.sessions.session != null
            if (refusal != null) explain(refusal)
        }
    }

    private fun explain(refusal: SignInRefusal) {
        if (refusal.problem != SignInProblem.CaptchaRefused) refusedChecks = 0
        when (refusal.problem) {
            SignInProblem.WrongPassword -> passwordRefused = true
            SignInProblem.EmailNotConfirmed -> page = Page.Confirm
            SignInProblem.Suspended -> page = Page.Suspended
            SignInProblem.TooMany -> {
                minutes = refusal.minutes
                page = Page.TooMany
            }
            SignInProblem.CaptchaRefused -> if (refusedChecks++ == 0) checking = true else trouble = LATER
            SignInProblem.Offline -> offlineRetry = when (refusal.method) {
                "google" -> ::google
                "github" -> ::github
                else -> ::submit
            }
            SignInProblem.Unavailable -> when {
                // A new customer whose address is not accepted: Google and GitHub give the reason too.
                refusal.error?.let(Emails::refusal) != null -> trouble = emailProblemText(Emails.refusal(refusal.error!!)!!)
                refusal.browserMayHelp -> openBrowser("google")
                refusal.method == "google" -> trouble = "We could not complete the Google sign-in."
                refusal.method == "github" -> trouble = "We could not complete the GitHub sign-in."
                refusal.error == null || refusal.error!!.status !in 400..499 -> trouble = NO_ANSWER
                else -> trouble = refusal.error!!.text.ifBlank { LATER }
            }
        }
    }

    private companion object {
        val ADDRESS = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}")
        const val NO_ANSWER = "The service did not answer. Your servers are not affected."
        const val LATER = "Try again in a moment."
    }
}
