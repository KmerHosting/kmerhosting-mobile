package com.kmerhosting.shared.email

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.hosting.FakeProducts
import com.kmerhosting.shared.hosting.ServiceDetails
import com.kmerhosting.shared.hosting.ServiceRecord
import com.kmerhosting.shared.net.ApiError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class EmailTest {
    private val service = Service("service:s1", "Email Hosting · example.com", "Business", "active", "Email Hosting")
    private val answer = """{"ok":true,"wallet":null,"services":[
        {"id":"m1","domain_name":"example.com","mailbox_limit":10},{"id":"m2","domain_name":"other.com","mailbox_limit":null}],
        "mailboxes":[
        {"id":"b1","service_id":"m1","email":"jean@example.com","quota_bytes":100,"used_bytes":0,"imap_enabled":true,"pop3_enabled":false},
        {"id":"b2","service_id":"m1","email":"contact@example.com","quota_bytes":"100","used_bytes":"93","imap_enabled":true},
        {"id":"b3","service_id":"m1","email":"aicha@example.com","quota_bytes":100,"used_bytes":0},
        {"id":"b4","service_id":"m2","email":"x@other.com","quota_bytes":100}]}"""

    @Test
    fun mailboxesOfOneServiceWithUnknownSpaceNeverShownAsEmpty() = runTest {
        val phone = FakeProducts(answer = answer)
        val api = EmailApi(phone.kmer.backend, phone)
        val mail = api.load()
        val details = ServiceDetails(service, ServiceRecord("s1", productId = "m1", status = "active"))
        val mailboxes = mail.mailboxes(details)
        assertEquals(listOf("contact", "aicha", "jean"), mailboxes.map { it.name })
        assertEquals(93, mailboxes.first().storage.percent)
        assertNull(mailboxes.last().storage.used)
        assertEquals(100.0, mailboxes.last().storage.limit)
        assertEquals(10, mail.domain(details)?.mailboxLimit)
        // Without its record the service is found by its domain.
        assertEquals("m1", mail.domain(ServiceDetails(service))?.id)
        assertEquals(mail, api.saved())
    }

    @Test
    fun passwordIsCheckedOnThePhoneAndSentOnce() = runTest {
        assertEquals(PasswordProblem.TooShort, PasswordProblem.of("123456789"))
        assertNull(PasswordProblem.of(" 12345678 "))
        assertEquals(PasswordProblem.TooLong, PasswordProblem.of("a".repeat(129)))

        val phone = FakeProducts(502, "")
        assertTrue(assertFailsWith<ApiError> { EmailApi(phone.kmer.backend, phone).changePassword("b1", " 12345678 ") }.offline)
        assertTrue("\" 12345678 \"" in phone.sent.single().body!!)
    }

    @Test
    fun refusalsOfAPasswordHaveACodeAndKeepTheSession() = runTest {
        suspend fun refusal(code: String): ApiError {
            val phone = FakeProducts(401, """{"error":{"code":"$code","message":"No."}}""")
            return assertFailsWith<ApiError> { EmailApi(phone.kmer.backend, phone).changePassword("b1", "1234567890") }.also {
                assertEquals(1, phone.sent.size)
                assertTrue(phone.kmer.sessions.session != null)
            }
        }
        assertEquals(PasswordProblem.TooShort, PasswordProblem.of(refusal("password_too_short")))
        assertEquals(PasswordProblem.TooLong, PasswordProblem.of(refusal("password_too_long")))
        assertNull(PasswordProblem.of(refusal("mailbox_not_found")))
        assertNull(PasswordProblem.of(refusal("product_request_failed")))
    }
}
