package com.kmerhosting.shared.email

import com.kmerhosting.shared.hosting.Quota
import com.kmerhosting.shared.hosting.ServiceDetails
import com.kmerhosting.shared.hosting.product
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.num
import com.kmerhosting.shared.net.str
import com.kmerhosting.shared.store.Cache
import kotlinx.serialization.Serializable

/** [storage] is in bytes; its used part is null as long as the mailbox was not measured. */
@Serializable
data class Mailbox(val id: String, val serviceId: String, val email: String, val storage: Quota, val imap: Boolean, val pop3: Boolean) {
    /** "aicha" of "aicha@example.com". */
    val name: String get() = email.substringBefore('@')
}

/** Email service of one domain. A null [mailboxLimit] is a plan without a fixed number. */
@Serializable
data class MailDomain(val id: String, val domain: String, val mailboxLimit: Int? = null)

@Serializable
data class MailData(val domains: List<MailDomain> = emptyList(), val mailboxes: List<Mailbox> = emptyList()) {
    fun domain(service: ServiceDetails): MailDomain? =
        domains.firstOrNull { it.id == service.productId } ?: domains.firstOrNull { it.domain.equals(service.name, ignoreCase = true) }

    /** The fullest first, then by name. */
    fun mailboxes(service: ServiceDetails): List<Mailbox> {
        val domain = domain(service) ?: return emptyList()
        return mailboxes.filter { it.serviceId == domain.id }.sortedWith(compareByDescending<Mailbox> { it.storage.part ?: 0.0 }.thenBy { it.name })
    }
}

class EmailApi(private val backend: Backend, private val cache: Cache) {
    private val name get() = "email-${backend.memberAccount ?: "own"}"

    fun saved(): MailData? = cache.read(name)?.let { runCatching { json.decodeFromString(MailData.serializer(), it) }.getOrNull() }

    suspend fun load(): MailData {
        val name = name
        val answer = backend.product("emails", "/", body("action" to "dashboard"), Repeat.Read)
        val data = MailData(
            domains = answer.list("services").mapNotNull { row ->
                MailDomain(row.str("id") ?: return@mapNotNull null, row.str("domain_name").orEmpty(), row.int("mailbox_limit")?.takeIf { it > 0 })
            },
            mailboxes = answer.list("mailboxes").mapNotNull { row ->
                Mailbox(
                    id = row.str("id") ?: return@mapNotNull null,
                    serviceId = row.str("service_id").orEmpty(),
                    email = row.str("email") ?: return@mapNotNull null,
                    // Zero means not measured yet.
                    storage = Quota(row.num("used_bytes")?.takeIf { it > 0 }, row.num("quota_bytes")?.takeIf { it > 0 }),
                    imap = row.bool("imap_enabled"),
                    pop3 = row.bool("pop3_enabled"),
                )
            },
        )
        cache.write(name, json.encodeToString(MailData.serializer(), data))
        return data
    }

    /** Applied at once, and never sent twice by itself. */
    suspend fun changePassword(mailboxId: String, password: String) {
        backend.product("emails", "/", body("action" to "change_mailbox_password", "mailboxId" to mailboxId, "password" to password))
    }

    companion object {
        /** The user types their address and password there. */
        const val WEBMAIL = "https://mail.kmerhosting.com"
    }
}

/** Rule of a mailbox password: its length and nothing else, spaces included. */
enum class PasswordProblem {
    TooShort, TooLong;

    companion object {
        fun of(password: String): PasswordProblem? = when {
            password.length < 10 -> TooShort
            password.length > 128 -> TooLong
            else -> null
        }

        /** The same rule refused by the server. */
        fun of(error: ApiError): PasswordProblem? = when (error.code) {
            "password_too_short" -> TooShort
            "password_too_long" -> TooLong
            else -> null
        }
    }
}
