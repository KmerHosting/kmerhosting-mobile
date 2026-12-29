package com.kmerhosting.shared.auth

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.body
import io.ktor.http.decodeURLQueryComponent
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class SignInProblem { WrongPassword, EmailNotConfirmed, CaptchaRefused, TooMany, Suspended, Offline, Unavailable }

/** Why a sign-in did not succeed. [method]: "password", "google" or "github". */
class SignInRefusal(val problem: SignInProblem, val method: String, val error: ApiError? = null) {
    /** Minutes to wait after too many attempts. The server does not always say it. */
    val minutes: Int get() = error?.waitMinutes ?: 5

    /** Google signed the customer in, but the server did not accept the phone's token: the browser may still work. */
    val browserMayHelp: Boolean get() = method == "google" && problem == SignInProblem.Unavailable && error?.status == 400
}

/**
 * Every way to sign in. A null result is a success: the session is saved and the gate opens.
 * [scope] outlives the page, so the journal is still written after it closes.
 */
class SignIn(private val kmer: Kmer, private val scope: CoroutineScope) {

    suspend fun withPassword(email: String, password: String, captcha: String): SignInRefusal? =
        attempt("password", email) { kmer.auth.signIn(email, password, captcha) }

    suspend fun withGoogle(idToken: String, nonce: String): SignInRefusal? =
        attempt("google") { kmer.auth.signInWithGoogle(idToken, nonce) }

    /**
     * Address to open in the browser for "google" or "github". The verifier stays in the encrypted storage:
     * Android may close the app while the browser is in front.
     */
    @OptIn(ExperimentalEncodingApi::class)
    fun browserAddress(provider: String): String {
        val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val verifier = base64.encode(kmer.crypto.random(48))
        kmer.secrets.write(PENDING, "$provider $verifier")
        return kmer.auth.browserSignIn(provider, base64.encode(kmer.crypto.sha256(verifier.encodeToByteArray())))
    }

    /** End of a browser sign-in. Null too when the customer gave up, or when nothing was waiting for this link. */
    suspend fun finish(link: String): SignInRefusal? {
        val pending = kmer.secrets.read(PENDING) ?: return null
        val provider = pending.substringBefore(' ')
        val code = parameter(link, "code")
        val reason = parameter(link, "error_code") ?: parameter(link, "error")
        if (code == null && reason == null) return null
        kmer.secrets.write(PENDING, null)
        if (code != null) return attempt(provider) { kmer.auth.exchange(code, pending.substringAfter(' ')) }
        if (parameter(link, "error") == "access_denied" && reason in setOf("access_denied", "user_cancelled")) return null
        report(provider, "failure", "", reason.orEmpty())
        return SignInRefusal(if (reason == "user_banned") SignInProblem.Suspended else SignInProblem.Unavailable, provider, ApiError(reason.orEmpty(), parameter(link, "error_description")?.decodeURLQueryComponent(plusIsSpace = true).orEmpty(), 422))
    }

    private suspend fun attempt(method: String, email: String = "", call: suspend () -> Session): SignInRefusal? {
        val session = try {
            call()
        } catch (error: ApiError) {
            if (!error.offline) report(method, "failure", email, error.code)
            return SignInRefusal(problem(method, error), method, error)
        }
        report(method, "success", session.email)
        LastSignIn.save(kmer.prefs, method, session.email, kmer.clock.now())
        kmer.sessions.save(session)
        return null
    }

    private fun problem(method: String, error: ApiError) = when {
        error.offline -> SignInProblem.Offline
        error.tooMany -> SignInProblem.TooMany
        error.code == "user_banned" -> SignInProblem.Suspended
        error.code == "captcha_failed" -> SignInProblem.CaptchaRefused
        error.code == "email_not_confirmed" -> SignInProblem.EmailNotConfirmed
        method == "password" && error.code in setOf("invalid_credentials", "invalid_grant") -> SignInProblem.WrongPassword
        else -> SignInProblem.Unavailable
    }

    /** Journal of the sign-ins, for the security of the account. Never waited for. */
    private fun report(method: String, result: String, email: String, reason: String = "") {
        val headers = mapOf("Content-Type" to "application/json", "apikey" to Config.SUPABASE_KEY, "User-Agent" to kmer.userAgent)
        val line = body("method" to method, "result" to result, "email" to email.trim().lowercase(), "reason" to reason, "page" to "/login")
        scope.launch {
            try {
                kmer.http.send(HttpRequest("POST", "${Config.SUPABASE_URL}/functions/v1/dashboard-auth/auth/attempt", headers, line.toString(), 10_000))
            } catch (_: NoAnswer) {
                // The sign-in itself matters more than its trace.
            }
        }
    }

    companion object {
        private const val PENDING = "browser-sign-in"

        fun isReturn(link: String): Boolean = link.startsWith("${Config.OAUTH_REDIRECT}?") || link.startsWith("${Config.OAUTH_REDIRECT}#")

        /** Value in the query or in the fragment. Codes are plain letters, digits and signs: nothing to decode. */
        internal fun parameter(link: String, name: String): String? =
            link.split('?', '#', '&').drop(1).firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.ifEmpty { null }
    }
}
