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
    /** Oldest build that may still be used. Null when nobody could say, 0 without a limit. */
    val minVersionCode: Int? = null,
    /** Build offered by the store. Null when nobody could say, 0 when nothing is announced. */
    val latestVersionCode: Int? = null,
) {
    /** The [installed] build must be replaced. An unknown build (0) is never refused. */
    fun requiresUpdate(installed: Int): Boolean = installed > 0 && (minVersionCode ?: 0) > installed

    /** The store has a newer build than [installed], or null when nobody could say. */
    fun offersUpdate(installed: Int): Boolean? = latestVersionCode?.let { installed > 0 && it > installed }
}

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
            val app = it.obj("app")?.obj("android")
            PlatformStatus(target?.bool("maintenance") == true, target?.str("expectedEnd"), app?.int("minVersionCode"), app?.int("latestVersionCode"))
        } ?: PlatformStatus()
    }
}
