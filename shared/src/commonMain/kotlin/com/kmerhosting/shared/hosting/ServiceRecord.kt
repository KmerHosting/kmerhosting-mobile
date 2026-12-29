package com.kmerhosting.shared.hosting

import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.store.Cache
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** What the account keeps about one service: dates, plan and the id used by its product. */
@Serializable
data class ServiceRecord(
    /** Without "service:". */
    val id: String,
    @SerialName("source_record_id") val productId: String? = null,
    val status: String = "",
    @SerialName("plan_name") val plan: String? = null,
    @SerialName("activated_at") val activatedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("renews_at") val renewsAt: String? = null,
    @SerialName("auto_renew") val autoRenew: Boolean = false,
    @SerialName("grace_ends_at") val graceEndsAt: String? = null,
    val details: Details? = null,
    @SerialName("suspension_source") val suspensionSource: String? = null,
    @SerialName("cancel_at") val cancelAt: String? = null,
) {
    @Serializable
    data class Details(@SerialName("control_panel") val controlPanel: String? = null)
}

/** Reads the records and keeps the last ones on the phone, so a page opens at once and stays readable offline. */
class ServiceRecords(private val backend: Backend, private val cache: Cache) {
    private val name get() = "records-${backend.memberAccount ?: "own"}"

    fun saved(): List<ServiceRecord> =
        cache.read(name)?.let { runCatching { json.decodeFromString(ListSerializer(ServiceRecord.serializer()), it) }.getOrNull() }.orEmpty()

    suspend fun load(): List<ServiceRecord> {
        val name = name
        val rows = backend.call("dashboard-service-inventory-v2", "?path=%2Fhosting%2Fsummary", repeat = Repeat.Read).list("services")
        // One unreadable row must not hide the others.
        val records = rows.mapNotNull { runCatching { json.decodeFromJsonElement(ServiceRecord.serializer(), it) }.getOrNull() }
        cache.write(name, json.encodeToString(ListSerializer(ServiceRecord.serializer()), records))
        return records
    }
}
