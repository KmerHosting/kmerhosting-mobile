package com.kmerhosting.shared.domains

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.str
import com.kmerhosting.shared.store.AppStore
import com.kmerhosting.shared.store.Cache
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** What is known of one domain, kept on the phone between two openings. */
@Serializable
data class DomainData(val link: DomainLink? = null, val domain: Domain? = null, val zone: Zone? = null)

data class DomainState(
    val data: DomainData = DomainData(),
    /** Failure of the last reading, or null. */
    val domainError: ApiError? = null,
    val zoneError: ApiError? = null,
) {
    val domain: Domain? get() = data.domain
    val zone: Zone? get() = data.zone

    /** False when the registrar cannot be reached from this account: no records, no nameservers. */
    val connected: Boolean get() = data.link?.source != DomainLink.Source.None
    val managed: Boolean? get() = zone?.managed ?: domain?.managed
}

/** Domains of the account that is open, and their DNS zones. */
class DomainsStore(
    private val backend: Backend,
    private val account: AccountApi,
    private val app: AppStore,
    private val cache: Cache,
    private val clock: Clock,
) {
    private class Slot(val name: String, data: DomainData) {
        val state = MutableStateFlow(DomainState(data))

        /** Readings and writes of one domain never cross. */
        val lock = Mutex()
        var provider: DomainProvider? = null
        var checkedAt = 0L

        /** Sent, but nobody knows yet whether it was applied. */
        var unconfirmed: DnsChange? = null
    }

    private val owner = app.state.value.open?.id ?: "own"
    private val slots = mutableMapOf<String, Slot>()

    private fun slot(service: Service): Slot = slots.getOrPut(service.uuid) {
        val file = "domain-$owner-${service.uuid}"
        Slot(file, cache.read(file)?.let { runCatching { json.decodeFromString(DomainData.serializer(), it) }.getOrNull() } ?: DomainData())
    }

    fun state(service: Service): StateFlow<DomainState> = slot(service).state.asStateFlow()

    /** What the DNS of this domain accepts; the smaller set until it is known. */
    fun abilities(service: Service): DnsAbilities = provider(service, slot(service))?.abilities ?: DnsAbilities(DnsType.entries - DnsType.ALIAS, wildcard = false, underscoreTarget = false)

    /** Dates, lock, privacy, nameservers. */
    suspend fun readDomain(service: Service) = slot(service).let { slot -> slot.lock.withLock { runCatchingApi { domain(service, slot) } } }

    /** The records, unless they were read less than [maxAge] ago. */
    suspend fun readZone(service: Service, maxAge: Long = 0) {
        val slot = slot(service)
        slot.lock.withLock {
            if (slot.state.value.zoneError == null && maxAge > 0 && clock.now() - (slot.state.value.zone?.readAt ?: 0) < maxAge) return
            try {
                if (slot.state.value.domain == null) domain(service, slot)
                val provider = provider(service, slot) ?: return
                zone(slot, provider, refresh = maxAge == 0L)
            } catch (error: ApiError) {
                refused(error)
                slot.state.update { it.copy(zoneError = error) }
            }
        }
    }

    /** Asks the registrar for fresh dates now and then. Nothing is said when it fails. */
    suspend fun sync(service: Service) {
        val slot = slot(service)
        if (!app.state.value.may(Permission.ManageServices) || clock.now() - slot.checkedAt < SYNC_EVERY) return
        slot.lock.withLock {
            slot.checkedAt = clock.now()
            runCatchingApi { if (provider(service, slot)?.sync() == true) domain(service, slot) }
        }
    }

    suspend fun save(service: Service, old: DnsRecord?, new: DnsRecord) = write(service, DnsChange(old, new))

    suspend fun delete(service: Service, record: DnsRecord) = write(service, DnsChange(record, null))

    /** Charges nothing now. The other screens see the change at once. */
    suspend fun setAutoRenew(service: Service, enabled: Boolean) = withContext(NonCancellable) {
        try {
            account.setAutoRenew(service.uuid, enabled)
        } catch (error: ApiError) {
            refused(error)
            throw error
        }
        app.change { data ->
            data.copy(
                summary = data.summary.copy(services = data.summary.services.map { if (it.uuid == service.uuid) it.copy(autoRenew = enabled) else it }),
                renewals = data.renewals.map { if (it.serviceId.substringAfter(':') == service.uuid) it.copy(autoRenew = enabled) else it },
            )
        }
    }

    /**
     * Sends one change, once. When the answer is lost, the zone is read again: it alone says whether the
     * change was made. If even that fails, the next attempt starts by reading. Leaving the screen does not
     * stop a change halfway.
     */
    private suspend fun write(service: Service, change: DnsChange) = withContext(NonCancellable) {
        val slot = slot(service)
        slot.lock.withLock {
            val provider = provider(service, slot) ?: throw ApiError(DomainErrors.NOT_CONNECTED, status = 409)
            if (slot.unconfirmed != null) {
                val zone = confirm(slot, provider)
                val before = slot.unconfirmed
                slot.unconfirmed = null
                if (before == change && change.doneIn(zone)) return@withLock
            }
            val known = slot.state.value.zone?.takeIf { clock.now() - it.readAt < FRESH } ?: zone(slot, provider)
            try {
                publish(slot, provider.apply(known, change))
            } catch (error: ApiError) {
                refused(error)
                // Marked since the zone was read: the list must show the lock.
                if (error.code == DomainErrors.MANAGED) runCatchingApi { zone(slot, provider) }
                val uncertain = error.offline || error.status >= 500
                if (!uncertain && error.code != DomainErrors.OLD_RECORD_LEFT && error.code != DomainErrors.RECORD_GONE) throw error
                slot.unconfirmed = change
                val zone = confirm(slot, provider)
                slot.unconfirmed = null
                if (!change.doneIn(zone)) throw error
            }
        }
    }

    private suspend fun confirm(slot: Slot, provider: DomainProvider): Zone =
        try {
            zone(slot, provider, refresh = true)
        } catch (error: ApiError) {
            throw ApiError(DomainErrors.UNCONFIRMED, error.text, error.status)
        }

    private suspend fun zone(slot: Slot, provider: DomainProvider, refresh: Boolean = false): Zone {
        val zone = provider.zone(refresh)
        publish(slot, zone)
        return zone
    }

    private fun publish(slot: Slot, zone: Zone) {
        slot.state.update { it.copy(data = it.data.copy(zone = zone.copy(readAt = clock.now())), zoneError = null) }
        keep(slot)
    }

    private suspend fun domain(service: Service, slot: Slot) {
        try {
            var link = slot.state.value.data.link?.takeIf { it.source != DomainLink.Source.None }
            var known: Domain? = null
            if (link == null) {
                val row = backend.call("dashboard-service-inventory-v2", "?path=%2Fhosting%2Fsummary", repeat = Repeat.Read).list("services").firstOrNull { it.str("id") == service.uuid }
                    ?: throw ApiError("service_not_found", status = 404)
                link = DomainLink.of(row, service)
                known = Domain(service.title, service.status.lowercase(), row.str("activated_at"), row.str("renews_at"))
            }
            slot.state.update { it.copy(data = it.data.copy(link = link)) }
            val domain = try {
                provider(service, slot)?.domain() ?: known
            } catch (error: ApiError) {
                if (error.code != DomainErrors.NOT_CONNECTED) throw error
                link = DomainLink(DomainLink.Source.None)
                slot.provider = null
                known ?: slot.state.value.domain
            }
            slot.state.update { it.copy(data = it.data.copy(link = link, domain = domain), domainError = null) }
            keep(slot)
        } catch (error: ApiError) {
            slot.state.update { it.copy(domainError = error) }
            throw error
        }
    }

    private fun provider(service: Service, slot: Slot): DomainProvider? = slot.provider ?: slot.state.value.data.link?.let { link ->
        when (link.source) {
            DomainLink.Source.Native -> NativeDomains(backend, link.recordId, service.title.lowercase())
            DomainLink.Source.Partner -> PartnerDomains(backend, link.recordId, service.title.lowercase())
            DomainLink.Source.None -> null
        }
    }?.also { slot.provider = it }

    private fun keep(slot: Slot) = cache.write(slot.name, json.encodeToString(DomainData.serializer(), slot.state.value.data))

    /** A permission changed, or the account closed to the person: the shared data must follow. */
    private suspend fun refused(error: ApiError) {
        if (error.forbidden || error.code == "member_access_ended") app.refresh()
    }

    private suspend fun runCatchingApi(block: suspend () -> Unit) {
        try {
            block()
        } catch (error: ApiError) {
            refused(error)
        }
    }

    private companion object {
        const val SYNC_EVERY = 10 * 60_000L

        /** A list older than this is read again before one of its values is replaced. */
        const val FRESH = 2 * 60_000L
    }
}
