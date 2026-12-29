package com.kmerhosting.shared.opening

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlinx.serialization.json.jsonObject

/** What KmerHosting publishes about the platform and about this app. */
data class PlatformStatus(
    val maintenance: Boolean = false,
    /** ISO 8601, when it is known. */
    val expectedEnd: String? = null,
    /** Oldest build that may still be used, or null when nothing is published. */
    val minVersionCode: Int? = null,
)

/** Public status, without a session. Whatever goes wrong, the app opens as usual. */
class PlatformStatusApi(private val http: HttpEngine, private val userAgent: String) {
    suspend fun read(): PlatformStatus {
        val answer = try {
            http.send(HttpRequest("GET", "${Config.SITE_URL}/api/platform-status", mapOf("User-Agent" to userAgent), timeoutMillis = 2_500))
        } catch (_: NoAnswer) {
            return PlatformStatus()
        }
        if (answer.status != 200) return PlatformStatus()
        return runCatching { json.parseToJsonElement(answer.text).jsonObject }.getOrNull()?.let {
            val target = it.obj("targets")?.obj("dash")
            PlatformStatus(target?.bool("maintenance") == true, target?.str("expectedEnd"), it.obj("app")?.obj("android")?.int("minVersionCode"))
        } ?: PlatformStatus()
    }
}
