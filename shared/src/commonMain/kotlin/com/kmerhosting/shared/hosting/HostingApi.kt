package com.kmerhosting.shared.hosting

import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.num
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import com.kmerhosting.shared.store.Cache
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Measures of the hosting server. [disk] and [bandwidth] are in bytes; [at] is when this phone received them. */
@Serializable
data class HostingUsage(val disk: Quota, val bandwidth: Quota, val emails: Quota, val databases: Quota, val at: Long) {
    val known: Boolean get() = listOf(disk, bandwidth, emails, databases).any { it.used != null }
}

/** Where to sign in to the panel, without the password. */
data class PanelSignIn(val url: String?, val username: String?, val passwordAvailable: Boolean) {
    /** "cpanel.example.com:2083" of "https://cpanel.example.com:2083/". */
    val shortUrl: String? get() = url?.substringAfter("://")?.trimEnd('/')
}

/** Address that signs in once and for a short time. Not a data class: it must never end in a log. */
class PanelAccess(val url: String, val reactivated: Boolean)

data class InvoiceCount(val count: Int, val more: Boolean)

/** Shared and reseller hosting. Every [uuid] is the id of the service without "service:". */
class HostingApi(private val backend: Backend, private val cache: Cache, private val clock: Clock) {
    private suspend fun call(path: String, uuid: String, repeat: Repeat = Repeat.Never, vararg more: Pair<String, Any?>): JsonObject =
        backend.product("hosting", path, body("serviceId" to uuid, *more), repeat)

    private fun cacheName(uuid: String) = "hosting-${backend.memberAccount ?: "own"}-$uuid"

    fun savedUsage(uuid: String): HostingUsage? =
        cache.read(cacheName(uuid))?.let { runCatching { json.decodeFromString(HostingUsage.serializer(), it) }.getOrNull() }

    suspend fun usage(uuid: String): HostingUsage {
        val name = cacheName(uuid)
        val account = call("/service/stats", uuid, Repeat.Read).obj("account")
        val usage = HostingUsage(
            disk = account.quota("diskUsedMb", "diskLimitMb", MEGABYTE),
            bandwidth = account.quota("bandwidthUsedMb", "bandwidthLimitMb", MEGABYTE),
            emails = account.quota("emailsUsed", "emailsLimit"),
            databases = account.quota("databasesUsed", "databasesLimit"),
            at = clock.now(),
        )
        if (!usage.known) throw ApiError("stats_unavailable", status = 200)
        cache.write(name, json.encodeToString(HostingUsage.serializer(), usage))
        return usage
    }

    /** Asked at the touch and opened at once: the answer works once. */
    suspend fun openPanel(uuid: String): PanelAccess {
        val answer = call("/service/login", uuid, Repeat.Never, "target" to "panel")
        val url = answer.str("url")?.takeIf { it.startsWith("https://") } ?: throw ApiError("login_unavailable", status = 200)
        return PanelAccess(url, answer.bool("reactivated"))
    }

    suspend fun signIn(uuid: String): PanelSignIn {
        val answer = call("/service/credentials", uuid, Repeat.Read)
        return PanelSignIn(answer.str("panelUrl")?.takeIf { it.isNotBlank() }, answer.str("username")?.takeIf { it.isNotBlank() }, answer.bool("passwordAvailable"))
    }

    /** Only when the customer asks to see it. Kept nowhere. */
    suspend fun password(uuid: String): String =
        call("/service/credentials", uuid, Repeat.Never, "reveal" to true).str("password")?.takeIf { it.isNotEmpty() } ?: throw ApiError("password_unavailable", status = 200)

    suspend fun invoices(uuid: String): InvoiceCount {
        val answer = call("/service/invoices", uuid, Repeat.Read, "limit" to 100)
        return InvoiceCount(answer.list("invoices").size, answer.str("nextCursor") != null)
    }

    private fun JsonObject?.quota(used: String, limit: String, unit: Double = 1.0): Quota {
        // "unlimited", an empty text and zero all mean that there is nothing to compare with.
        val max = this?.num(limit)?.takeIf { it > 0 && (unit != 1.0 || it < UNLIMITED) }
        return Quota(this?.num(used)?.takeIf { it >= 0 }?.times(unit), max?.times(unit))
    }

    private companion object {
        const val MEGABYTE = 1024.0 * 1024
        const val UNLIMITED = 1_000_000.0
    }
}
