package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.auth.PasswordNeed
import com.kmerhosting.shared.auth.Passwords
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.CompletableDeferred

/**
 * Cloudflare check of one call. It starts when the customer presses the button, so the token is always fresh,
 * and each call gets a new one because a token works once.
 */
class HumanCheck {
    var running by mutableStateOf(false)
        private set
    private var round by mutableStateOf(0)
    private var answer = CompletableDeferred<String?>()

    /** Null when the check failed or expired. */
    suspend fun token(): String? {
        answer = CompletableDeferred()
        round++
        running = true
        return try {
            answer.await()
        } finally {
            running = false
        }
    }

    @Composable
    fun Row(modifier: Modifier = Modifier) = LocalPlatform.current.Captcha(round, modifier.fillMaxWidth(), {}) { answer.complete(it) }
}

/** What went wrong, in the customer's language. [wait]: minutes to say when the server asks to slow down. */
fun failureText(error: ApiError, wait: Int = error.waitMinutes ?: 5): String = when {
    error.offline -> t("Connection lost.")
    error.tooMany -> tn(wait, "For your security, wait 1 minute before you try again.", "For your security, wait {0} minutes before you try again.")
    error.status >= 500 || error.code == "captcha_failed" || error.code == "password_check_unavailable" || error.text.isBlank() -> t("Try again in a moment.")
    else -> error.text
}

fun minutes(seconds: Int): Int = ((seconds + 59) / 60).coerceAtLeast(1)

/** Sentence under a password that is not strong enough, or null. */
fun passwordProblem(password: String): String? = when (Passwords.missing(password)) {
    emptySet<PasswordNeed>() -> null
    setOf(PasswordNeed.Length) -> t("Use at least 10 characters.")
    setOf(PasswordNeed.Uppercase, PasswordNeed.Symbol) -> t("Add an uppercase letter and a symbol.")
    else -> passwordRule()
}

fun passwordRule(): String = t("At least 10 characters, with a lowercase letter, an uppercase letter, a number and a symbol.")

fun leakedPassword(): String = t("This password appears in known breach data. Choose a different, unique password.")
