package com.kmerhosting.shared.vps

import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.auth.SessionManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** The servers that were opened, one [VpsStore] each. Lives as long as the app, like the actions it runs. */
class VpsServers(private val kmer: Kmer, dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    val session = VpsSession(kmer.http, kmer.backend, kmer.sessions, kmer.secrets, kmer.userAgent)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val works = CoroutineScope(SupervisorJob() + dispatcher)
    private val stores = MutableStateFlow(emptyMap<String, VpsStore>())

    init {
        scope.launch {
            kmer.sessions.state.collect { if (it is SessionManager.State.SignedOut || it is SessionManager.State.Ended) signedOut() }
        }
    }

    /** Null for a service that is not a server, or whose server does not exist yet. */
    fun of(service: Service): VpsStore? {
        val key = "${kmer.backend.memberAccount.orEmpty()} ${service.id} ${service.instanceId.orEmpty()}"
        stores.value[key]?.let { return it }
        val api = when (service.kind) {
            Service.Kind.Kvm -> KvmApi(kmer.backend, service.uuid)
            Service.Kind.Lxc -> service.instanceId?.takeIf(LxcApi::known)?.let { LxcApi(session, kmer.account, service.uuid, it) }
            else -> null
        } ?: return null
        return VpsStore(service.id, api, kmer.cache, kmer.clock, works) { share(service.id, it) }.also { store -> stores.update { it + (key to store) } }
    }

    /** The home and the services list show what was just read, without waiting for their own refresh. */
    private fun share(serviceId: String, detail: VpsDetail) = kmer.store.change { data ->
        data.copy(
            live = data.live.map { if (it.serviceId == serviceId && detail.status.isNotEmpty()) it.copy(status = detail.status) else it },
            summary = data.summary.copy(services = data.summary.services.map { if (it.id == serviceId) it.copy(autoRenew = detail.autoRenew) else it }),
        )
    }

    private suspend fun signedOut() {
        works.coroutineContext.job.cancelChildren()
        stores.value = emptyMap()
        session.close()
    }

    companion object {
        private var only: VpsServers? = null

        internal fun of(kmer: Kmer): VpsServers = only?.takeIf { it.kmer === kmer } ?: VpsServers(kmer).also { only = it }
    }
}

/** Opened once at the start of the app, so a sign-out also closes a session left by an earlier launch. */
val Kmer.vps: VpsServers get() = VpsServers.of(this)
