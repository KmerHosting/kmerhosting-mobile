package com.kmerhosting.shared.signin

import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Crypto
import com.kmerhosting.shared.auth.LastSignIn
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.auth.SignIn
import com.kmerhosting.shared.auth.SignInProblem
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.opening.CustomerStart
import com.kmerhosting.shared.opening.LanguageSync
import com.kmerhosting.shared.opening.PlatformStatus
import com.kmerhosting.shared.opening.PlatformStatusApi
import com.kmerhosting.shared.opening.syncLanguage
import com.kmerhosting.shared.store.Cache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val NOW = 1_798_536_240_000L
private const val SESSION = """{"access_token":"a.b.c","refresh_token":"r","expires_in":3600,"user":{"id":"u1","email":"aicha@agence.example"}}"""

/** Answers by the end of the address; anything else is a lost network. */
private class FakeHttp(val answers: MutableMap<String, Pair<Int, String>>) : HttpEngine {
    val sent = mutableListOf<HttpRequest>()
    override suspend fun send(request: HttpRequest): HttpResponse {
        sent += request
        val (status, text) = answers.entries.firstOrNull { request.url.contains(it.key) }?.value ?: throw NoAnswer()
        return HttpResponse(status, emptyMap(), text.encodeToByteArray())
    }
    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
}

private class Memory : SecretStore, Prefs, Cache {
    val values = mutableMapOf<String, String>()
    override fun read(name: String) = values[name]
    override fun write(name: String, value: String?) = set(name, value)
    override fun get(name: String) = values[name]
    override fun set(name: String, value: String?) { if (value == null) values.remove(name) else values[name] = value }
    override fun clear() = values.clear()
}

private object NoCrypto : Crypto {
    override fun random(size: Int) = ByteArray(size) { it.toByte() }
    override fun sha256(bytes: ByteArray) = bytes.copyOf(32)
    override fun sha1(bytes: ByteArray) = bytes.copyOf(20)
}

class SignInTest {
    private val http = FakeHttp(mutableMapOf("/auth/attempt" to (200 to """{"ok":true}""")))
    private val prefs = Memory()
    private val kmer = Kmer(http, Memory(), prefs, Memory(), object : Clock { override fun now() = NOW }, NoCrypto, "KmerHosting/1.0.0")

    private fun posted(path: String) = http.sent.filter { path in it.url }.map { it.body.orEmpty() }

    @Test fun passwordOpensTheSession() = runTest {
        http.answers["grant_type=password"] = 200 to SESSION
        assertNull(SignIn(kmer, backgroundScope).withPassword(" Aicha@Agence.example ", "secret", "token"))
        testScheduler.advanceUntilIdle()
        assertIs<SessionManager.State.SignedIn>(kmer.sessions.state.value)
        assertEquals("a•••@agence.example", LastSignIn.read(prefs, NOW)?.email)
        assertNull(LastSignIn.read(prefs, NOW + 181L * 86_400_000))
        assertTrue("\"captcha_token\":\"token\"" in posted("grant_type=password").single())
    }

    @Test fun refusalsHaveTheirOwnReason() = runTest {
        val signIn = SignIn(kmer, backgroundScope)
        suspend fun problem(status: Int, body: String): SignInProblem? {
            http.answers["grant_type=password"] = status to body
            return signIn.withPassword("a@b.co", "x", "t")?.problem
        }
        assertEquals(SignInProblem.WrongPassword, problem(400, """{"code":"invalid_credentials","message":"Invalid login credentials"}"""))
        assertEquals(SignInProblem.EmailNotConfirmed, problem(400, """{"code":400,"error_code":"email_not_confirmed","msg":"Email not confirmed"}"""))
        assertEquals(SignInProblem.CaptchaRefused, problem(400, """{"code":"captcha_failed","message":"captcha protection"}"""))
        assertEquals(SignInProblem.TooMany, problem(429, """{"code":"over_request_rate_limit"}"""))
        assertEquals(SignInProblem.Suspended, problem(403, """{"code":"user_banned"}"""))
        assertEquals(SignInProblem.Unavailable, problem(500, "oops"))
        http.answers.remove("grant_type=password")
        assertEquals(SignInProblem.Offline, signIn.withPassword("a@b.co", "x", "t")?.problem)
        testScheduler.advanceUntilIdle()
        assertNull(kmer.sessions.session)
    }

    @Test fun theWaitOfTheServerIsTheOneSaid() = runTest {
        http.answers["grant_type=password"] = 429 to """{"error":{"code":"rate_limited","message":"","details":{"retryAfterSeconds":181}}}"""
        val signIn = SignIn(kmer, backgroundScope)
        assertEquals(4, signIn.withPassword("a@b.co", "x", "t")?.minutes)
        http.answers["grant_type=password"] = 429 to """{"code":"over_request_rate_limit"}"""
        assertEquals(5, signIn.withPassword("a@b.co", "x", "t")?.minutes)
        assertEquals(1, ApiError.of(429, "", "60").waitMinutes)
        assertNull(ApiError.of(429, "", "Tue, 29 Dec 2026 10:30:00 GMT").waitMinutes)
        assertNull(ApiError.of(429, "", "0").waitMinutes)
    }

    @Test fun browserReturnIsUsedOnce() = runTest {
        http.answers["grant_type=pkce"] = 200 to SESSION
        val signIn = SignIn(kmer, backgroundScope)
        assertTrue("provider=github" in signIn.browserAddress("github"))
        assertNull(signIn.finish("kmerhosting://auth/callback?code=abc"))
        assertTrue("\"auth_code\":\"abc\"" in posted("grant_type=pkce").single())
        assertNull(signIn.finish("kmerhosting://auth/callback?code=abc"))
        assertEquals(1, posted("grant_type=pkce").size)
    }

    @Test fun browserFailureAndCancel() = runTest {
        val signIn = SignIn(kmer, backgroundScope)
        signIn.browserAddress("google")
        assertNull(signIn.finish("kmerhosting://auth/callback?error=access_denied"))
        signIn.browserAddress("github")
        val refusal = assertNotNull(signIn.finish("kmerhosting://auth/callback#error=server_error&error_code=unexpected_failure"))
        assertEquals("github", refusal.method)
        assertEquals(SignInProblem.Unavailable, refusal.problem)
    }

    @Test fun statusFailsOpen() = runTest {
        val api = PlatformStatusApi(http, "KmerHosting/1.0.0")
        assertEquals(PlatformStatus(), api.read())
        http.answers["platform-status"] = 200 to """{"targets":{"dash":{"maintenance":true,"reason":null,"expectedEnd":"2026-12-29T10:30:00Z"}},"app":{"android":{"minVersionCode":42}}}"""
        assertEquals(PlatformStatus(true, "2026-12-29T10:30:00Z", 42), api.read())
        http.answers["platform-status"] = 200 to """{"targets":{},"app":{"android":{"minVersionCode":42,"latestVersionCode":50}}}"""
        val status = api.read()
        assertEquals(listOf(true, false, false), listOf(41, 42, 0).map(status::requiresUpdate))
        assertEquals(listOf<Boolean?>(true, false, false), listOf(49, 50, 0).map(status::offersUpdate))
        http.answers["platform-status"] = 200 to """{"app":{"android":{"minVersionCode":0,"latestVersionCode":0}}}"""
        assertEquals(false to false, api.read().let { it.requiresUpdate(1) to it.offersUpdate(1) })
        assertEquals(false to null, PlatformStatus().let { it.requiresUpdate(1) to it.offersUpdate(1) })
        http.answers["platform-status"] = 200 to "<html>"
        assertEquals(PlatformStatus(), api.read())
    }

    @Test fun lastLanguageChoiceWins() {
        // Never chosen: the phone wins, whatever its own language.
        assertEquals(LanguageSync(save = "fr", source = "detected"), syncLanguage("en", "default", null, null, "fr", null))
        // Picked before the sign-in: always saved as a choice.
        assertEquals(LanguageSync(save = "ar", source = "user"), syncLanguage("fr", "user", "ar", "ar", "ar", null))
        // New phone: the profile wins.
        assertEquals(LanguageSync(show = "fr"), syncLanguage("fr", "user", null, null, "en", null))
        // Changed on this phone since the last agreement, then changed elsewhere.
        assertEquals(LanguageSync(save = "de", source = "user"), syncLanguage("fr", "user", null, "de", "de", "fr"))
        assertEquals(LanguageSync(show = "es"), syncLanguage("es", "user", null, "fr", "fr", "fr"))
        assertEquals(LanguageSync(), syncLanguage("fr", "user", null, "fr", "fr", "fr"))
    }

    @Test fun anotherCustomerFindsNothing() = runTest {
        http.answers["grant_type=password"] = 200 to SESSION
        http.answers["profile/ensure"] = 200 to """{"profile":{},"created":false}"""
        http.answers["summary"] = 200 to """{"user":{"id":"u1"},"profile":{"preferredLanguage":"fr","preferredLanguageSource":"user"},"services":[]}"""
        SignIn(kmer, backgroundScope).withPassword("a@b.co", "x", "t")
        val start = CustomerStart(kmer.account, kmer.store, prefs)
        assertEquals(false, start.open("u1"))
        var shown = "en"
        start.load(true, { shown }) { shown = it }
        assertEquals("fr", shown)
        assertEquals("fr", kmer.store.state.value.data?.summary?.profile?.preferredLanguage)
        assertEquals(true, start.open("u1"))
        assertNotNull(kmer.store.state.value.data)
        assertEquals(false, start.open("u2"))
        assertNull(kmer.store.state.value.data)
    }
}
