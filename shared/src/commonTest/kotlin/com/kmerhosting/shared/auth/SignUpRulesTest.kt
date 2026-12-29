package com.kmerhosting.shared.auth

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SignUpRulesTest {
    private class Lists(private val answer: () -> HttpResponse) : HttpEngine {
        var asked: HttpRequest? = null
        override suspend fun send(request: HttpRequest): HttpResponse {
            asked = request
            return answer()
        }
        override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
    }

    /** The hash is always ABCDE12345..., so the test does not depend on a platform. */
    private object FixedHash : Crypto {
        override fun random(size: Int) = ByteArray(size)
        override fun sha256(bytes: ByteArray) = bytes
        override fun sha1(bytes: ByteArray) = ByteArray(20) { byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0xE1.toByte()).getOrElse(it) { 0x11 } }
    }

    private val suffix = "1" + "11".repeat(17)

    private fun lists(text: String, status: Int = 200) = Lists { HttpResponse(status, emptyMap(), text.encodeToByteArray()) }

    @Test fun passwordRule() {
        assertEquals(emptySet(), Passwords.missing("Bonjour-2026"))
        assertEquals(setOf(PasswordNeed.Uppercase, PasswordNeed.Symbol), Passwords.missing("bonjour2026"))
        assertEquals(setOf(PasswordNeed.Length), Passwords.missing("Bon-26"))
        // Only the symbols counted by the server.
        assertTrue(PasswordNeed.Symbol in Passwords.missing("Bonjour 2026£"))
    }

    @Test fun leakedPassword() = runTest {
        val http = lists("0000000000000000000000000000000000A:3\r\n$suffix:42\r\n")
        assertTrue(Passwords(http, FixedHash).isLeaked("x"))
        assertEquals("https://api.pwnedpasswords.com/range/ABCDE", http.asked?.url)
        assertFalse(Passwords(lists("$suffix:0"), FixedHash).isLeaked("x"))
        assertFailsWith<ApiError> { Passwords(lists("", 503), FixedHash).isLeaked("x") }
        assertTrue(assertFailsWith<ApiError> { Passwords(Lists { throw NoAnswer() }, FixedHash).isLeaked("x") }.offline)
    }

    @Test fun emailAddresses() {
        assertNull(Emails.problem(" Aicha@Agence.example "))
        listOf("", "aicha", "@agence.example", "a..b@agence.example", ".a@agence.example", "a@agence", "a@b@agence.example", "a b@agence.example")
            .forEach { assertEquals(EmailProblem.Invalid, Emails.problem(it), it) }
        assertEquals(EmailProblem.Disposable, Emails.problem("a@mail.yopmail.com"))
        assertEquals(EmailProblem.NotAccepted, Emails.problem("a@proton.me"))
        assertEquals(EmailProblem.Disposable, Emails.refusal(ApiError("unexpected_failure", "We can't accept temporary or disposable email addresses.", 400)))
        assertEquals(EmailProblem.Deleted, Emails.refusal(ApiError("unexpected_failure", "This email address can't be used to create a new account until 2027-03-29.", 400)))
        assertNull(Emails.refusal(ApiError("weak_password", "Password should be longer", 422)))
    }

    @Test fun emailLinks() {
        assertEquals(EmailLink("recovery", "pkce_4f-A"), EmailLink.of("https://dash.kmerhosting.com/reset-password/?token_hash=pkce_4f-A&type=recovery"))
        assertNull(EmailLink.of("https://dash.kmerhosting.com/auth/callback/?code=abc"))
        assertNull(EmailLink.of("https://dash.kmerhosting.com/auth/callback/?token_hash=a%22b&type=email"))
    }

    @Test fun countries() {
        assertEquals(249, PhoneCountries.all.size)
        assertEquals("237", PhoneCountries.of("CM")?.calling)
        assertEquals("237", PhoneCountries.digits("+237"))
        assertTrue(PhoneCountries.matches("00237", "cm"))
        assertFalse(PhoneCountries.matches("+234", "cm"))
        assertTrue(PhoneCountries.matches("", "cm") && PhoneCountries.matches("+44", "aq"))
        assertFalse(PhoneCountries.isKnown("999"))
        assertEquals("cotedivoire", PhoneCountries.plain("Côte d’Ivoire"))
    }

    @Test fun waitBetweenEmails() {
        val saved = mutableMapOf<String, String?>()
        val prefs = object : Prefs {
            override fun get(name: String) = saved[name]
            override fun set(name: String, value: String?) { saved[name] = value }
        }
        var now = 1_000_000_000L
        val wait = Cooldown(prefs, object : Clock { override fun now() = now }, Cooldown.RECOVERY)
        assertEquals(0, wait.left())
        wait.start()
        assertEquals(60, wait.left())
        now += 60_000
        assertEquals(0, wait.left())
        wait.start()
        assertEquals(120, wait.left())
        // The next day starts again at one minute.
        now += 86_400_000
        wait.start()
        assertEquals(60, wait.left())
        assertEquals("0:42", Cooldown.clock(42))
        assertEquals("15:00", Cooldown.clock(900))
    }
}
