package com.kmerhosting.shared.auth

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.long
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Supabase Auth, called directly: sign-in, sign-up, links, codes and tokens. */
class AuthApi(private val http: HttpEngine, private val clock: Clock, private val userAgent: String) {

    suspend fun signIn(email: String, password: String, captcha: String): Session =
        session(post("/token?grant_type=password", body("email" to email.trim().lowercase(), "password" to password, "gotrue_meta_security" to mapOf("captcha_token" to captcha))))

    /** Google account chosen on the phone. [nonce] is the raw value whose SHA-256 was given to Google. */
    suspend fun signInWithGoogle(idToken: String, nonce: String): Session =
        session(post("/token?grant_type=id_token", body("provider" to "google", "id_token" to idToken, "nonce" to nonce)))

    /** Address to open in the browser. [challenge] is the base64url SHA-256 of the verifier (PKCE). */
    fun browserSignIn(provider: String, challenge: String): String =
        "${Config.SUPABASE_URL}/auth/v1/authorize?provider=$provider&redirect_to=${Config.OAUTH_REDIRECT.replace(":", "%3A").replace("/", "%2F")}" +
            "&code_challenge=$challenge&code_challenge_method=s256"

    suspend fun exchange(code: String, verifier: String): Session =
        session(post("/token?grant_type=pkce", body("auth_code" to code, "code_verifier" to verifier)))

    /** Null when an email must be confirmed first (always, today). */
    suspend fun signUp(email: String, password: String, captcha: String, data: Map<String, Any?>): Session? {
        val answer = post(
            "/signup?redirect_to=${escape("${Config.DASH_URL}/auth/callback/")}",
            body("email" to email.trim().lowercase(), "password" to password, "gotrue_meta_security" to mapOf("captcha_token" to captcha), "data" to data.filterValues { it != null }),
        )
        return if (answer.str("access_token") != null) session(answer) else null
    }

    suspend fun resendConfirmation(email: String, captcha: String) {
        post("/resend?redirect_to=${escape("${Config.DASH_URL}/auth/callback/")}", body("type" to "signup", "email" to email.trim().lowercase(), "gotrue_meta_security" to mapOf("captcha_token" to captcha)))
    }

    suspend fun sendRecovery(email: String, captcha: String) {
        post("/recover?redirect_to=${escape("${Config.DASH_URL}/reset-password/")}", body("email" to email.trim().lowercase(), "gotrue_meta_security" to mapOf("captcha_token" to captcha)))
    }

    /** Uses the link of an email. [type]: email, recovery, email_change, magiclink or invite. Works once. */
    suspend fun useLink(type: String, tokenHash: String): Session =
        session(post("/verify", body("type" to type, "token_hash" to tokenHash)))

    suspend fun setPassword(session: Session, password: String) {
        send("PUT", "/user", body("password" to password), session.accessToken)
    }

    /** New session with the second factor. A wrong code gives `mfa_verification_failed`. */
    suspend fun confirmCode(session: Session, factorId: String, code: String): Session {
        val challenge = post("/factors/$factorId/challenge", JsonObject(emptyMap()), session.accessToken).str("id").orEmpty()
        return session(post("/factors/$factorId/verify", body("challenge_id" to challenge, "code" to code), session.accessToken), session)
    }

    suspend fun refresh(session: Session): Session =
        session(post("/token?grant_type=refresh_token", body("refresh_token" to session.refreshToken)), session)

    suspend fun signOut(token: String, scope: String) {
        send("POST", "/logout?scope=$scope", JsonObject(emptyMap()), token)
    }

    private fun session(answer: JsonObject, previous: Session? = null): Session {
        val user = answer.obj("user")
        val access = answer.str("access_token") ?: throw ApiError("unreadable_answer", status = 200)
        return Session(
            accessToken = access,
            refreshToken = answer.str("refresh_token").orEmpty(),
            expiresAt = answer.long("expires_at") ?: (clock.now() / 1000 + (answer.long("expires_in") ?: 3600)),
            userId = user?.str("id") ?: previous?.userId.orEmpty(),
            email = user?.str("email") ?: previous?.email.orEmpty(),
            factors = if (user != null) {
                user.list("factors").filter { it.str("status") == "verified" }.map { Session.Factor(it.str("id").orEmpty(), it.str("friendly_name").orEmpty()) }
            } else previous?.factors.orEmpty(),
            accountStatus = user?.obj("app_metadata")?.str("status") ?: previous?.accountStatus,
        )
    }

    private suspend fun post(path: String, body: JsonObject, token: String? = null) = send("POST", path, body, token)

    private suspend fun send(method: String, path: String, body: JsonObject, token: String?): JsonObject {
        val headers = buildMap {
            put("apikey", Config.SUPABASE_KEY)
            put("Content-Type", "application/json")
            put("X-Supabase-Api-Version", "2024-01-01")
            put("User-Agent", userAgent)
            token?.let { put("Authorization", "Bearer $it") }
        }
        val answer = try {
            http.send(HttpRequest(method, "${Config.SUPABASE_URL}/auth/v1$path", headers, body.toString()))
        } catch (_: NoAnswer) {
            throw ApiError(ApiError.NO_ANSWER)
        }
        if (answer.status !in 200..299) throw ApiError.of(answer.status, answer.text, answer.header("Retry-After"))
        return runCatching { json.parseToJsonElement(answer.text).jsonObject }.getOrElse { JsonObject(emptyMap()) }
    }

    private fun escape(value: String) = value.replace(":", "%3A").replace("/", "%2F")
}
