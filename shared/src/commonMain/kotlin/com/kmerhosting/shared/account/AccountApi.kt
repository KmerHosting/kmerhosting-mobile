package com.kmerhosting.shared.account

import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.str
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray

private const val CORE = "dashboard-auth-v2"
private const val INVENTORY = "dashboard-service-inventory-v2"

/** Calls behind the first screens. */
class AccountApi(private val backend: Backend) {

    /** Creates the profile at the first sign-in; harmless afterwards. */
    suspend fun ensureProfile(language: String?, newsletter: Boolean? = null) {
        backend.call(CORE, "/auth/profile/ensure", body("client" to "mobile", "preferredLanguage" to language, "newsletterOptIn" to newsletter), Repeat.Write, personal = true)
    }

    suspend fun summary(): Summary {
        val summary = json.decodeFromJsonElement(Summary.serializer(), backend.call(INVENTORY, "?path=%2Faccount%2Fsummary", repeat = Repeat.Read))
        // The central inventory lists LXC servers; older rows of the same servers are dropped.
        val central = summary.services.any { it.id.startsWith("service:") && it.kind == Service.Kind.Lxc }
        if (!central) return summary
        return summary.copy(services = summary.services.filterNot { it.id.startsWith("lxc:") || (it.id.startsWith("legacy:") && it.name.startsWith("LXC VPS")) })
    }

    suspend fun liveServers(): List<LiveServer> =
        json.decodeFromJsonElement(ListSerializer(LiveServer.serializer()), backend.call(INVENTORY, "?path=%2Faccount%2Flxc-usage", repeat = Repeat.Read)["servers"] ?: JsonArray(emptyList()))

    /** Day the data of suspended hosting, KVM and email services is deleted, by service uuid. */
    suspend fun dataKeptUntil(): Map<String, String> =
        backend.call(INVENTORY, "?path=%2Fhosting%2Fsummary", repeat = Repeat.Read).list("services")
            // The same field of an LXC server is the day it is suspended.
            .filter { it.str("service_type") != "lxc_vps" }
            .mapNotNull { row -> row.str("id")?.let { id -> row.str("grace_ends_at")?.let { id to it } } }.toMap()

    suspend fun renewals(): List<Renewal> =
        json.decodeFromJsonElement(ListSerializer(Renewal.serializer()), backend.call("dashboard-renewals", "/summary", repeat = Repeat.Read)["items"] ?: JsonArray(emptyList()))

    /** Turns automatic renewal on or off, for any service. Charges nothing by itself. */
    suspend fun setAutoRenew(serviceUuid: String, enabled: Boolean) {
        backend.call("dashboard-renewals", "/set", body("serviceId" to serviceUuid, "enabled" to enabled), Repeat.Write)
    }

    suspend fun accounts(): List<TeamAccount> =
        json.decodeFromJsonElement(ListSerializer(TeamAccount.serializer()), backend.call("dashboard-team", "/overview", repeat = Repeat.Read, personal = true)["accounts"] ?: JsonArray(emptyList()))

    /** Only what changed, with the server's own field names. */
    suspend fun updateProfile(fields: Map<String, Any?>): Profile =
        json.decodeFromJsonElement(Profile.serializer(), backend.call(CORE, "/account/profile/update", body(*fields.entries.map { it.key to it.value }.toTypedArray()), Repeat.Write, personal = true).getValue("profile"))
}
