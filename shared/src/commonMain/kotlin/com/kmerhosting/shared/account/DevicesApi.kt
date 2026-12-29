package com.kmerhosting.shared.account

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.read
import com.kmerhosting.shared.store.Cache
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray

/** A phone or a browser where the customer is signed in. */
@Serializable
data class Device(
    val id: String,
    val lastSeenAt: String? = null,
    val userAgent: String? = null,
    val ipAddress: String? = null,
    val current: Boolean = false,
) {
    /** "Chrome", "KmerHosting"; null when the browser does not say. */
    val app: String? get() = userAgent?.let { agent -> APPS.firstOrNull { it.first in agent }?.second }

    /** "Windows", "Android", "iPhone"; null when unknown. */
    val system: String? get() = userAgent?.let { agent -> SYSTEMS.firstOrNull { it.first in agent }?.second }

    val handheld: Boolean get() = system in setOf("Android", "iPhone", "iPad")

    /** Address of the network, short enough to stay on one line with the date. */
    val address: String? get() {
        val ip = ipAddress?.trim().orEmpty()
        return if (ip.isEmpty()) null else shortAddress(ip)
    }
}

/** An IPv6 address is cut after its network. */
internal fun shortAddress(ip: String): String {
    val groups = ip.split(':')
    return if (groups.size > 4) groups.take(3).joinToString(":") + "…" else ip
}

// Order matters: most browsers also name the ones they come from.
private val APPS = listOf(
    "KmerHosting/" to "KmerHosting", "Edg" to "Edge", "OPR/" to "Opera", "SamsungBrowser/" to "Samsung Internet",
    "Firefox/" to "Firefox", "FxiOS/" to "Firefox", "CriOS/" to "Chrome", "Chrome/" to "Chrome", "Safari/" to "Safari",
)
private val SYSTEMS = listOf(
    "Windows" to "Windows", "Android" to "Android", "iPhone" to "iPhone", "iPad" to "iPad",
    "Macintosh" to "macOS", "Mac OS X" to "macOS", "CrOS" to "ChromeOS", "Linux" to "Linux",
)

/** Connected devices of the signed-in person. The last list stays on the phone, to be read without a network. */
class DevicesApi(private val backend: Backend, private val cache: Cache) {

    fun saved(): List<Device>? = cache.read(FILE)?.let { runCatching { json.decodeFromString(LIST, it) }.getOrNull() }

    suspend fun load(): List<Device> {
        val answer = backend.call(CORE, "/account/sessions", repeat = Repeat.Read, personal = true)
        return keep(json.read(LIST, answer["sessions"] ?: JsonArray(emptyList())))
    }

    /** A device that is already gone is a success. Gives the list without it. */
    suspend fun signOut(device: Device, among: List<Device>): List<Device> {
        try {
            backend.call(CORE, "/account/sessions/revoke", body("sessionId" to device.id), Repeat.Write, personal = true)
        } catch (error: ApiError) {
            if (error.code != "session_not_found") throw error
        }
        return keep(among.filterNot { it.id == device.id })
    }

    suspend fun signOutOthers(among: List<Device>): List<Device> {
        backend.call(CORE, "/account/sessions/revoke-others", repeat = Repeat.Write, personal = true)
        return keep(among.filter { it.current })
    }

    private fun keep(devices: List<Device>) = devices.also { cache.write(FILE, json.encodeToString(LIST, it)) }

    private companion object {
        const val CORE = "dashboard-auth-v2"
        const val FILE = "devices"
        val LIST = ListSerializer(Device.serializer())
    }
}
