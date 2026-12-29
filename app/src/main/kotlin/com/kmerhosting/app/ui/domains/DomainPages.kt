package com.kmerhosting.app.ui.domains

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.common.tooManyText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.domains.DomainErrors
import com.kmerhosting.shared.domains.DomainState
import com.kmerhosting.shared.domains.DomainsStore
import com.kmerhosting.shared.domains.domainState
import com.kmerhosting.shared.domains.transferring
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

/** The number of records may be a little old on the first page; the list itself is read again. */
private const val COUNT_AGE = 10 * 60_000L

@Composable
internal fun OverviewPage(store: DomainsStore, service: Service) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val account = accountState()
    val online = LocalPlatform.current.isOnline()
    val state by store.state(service).collectAsState()
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    /** Choice to send again when the network is back. */
    var waiting by remember { mutableStateOf<Boolean?>(null) }

    val now = kmer.clock.now()
    val expires = formats.millis(state.domain?.expiresAt ?: service.renewsAt)
    val word = domainState(service, state.domain, now, expires)
    val phase = when {
        ServiceState.ended(service) || service.status.lowercase() == "suspended" -> DomainPhase.Closed
        word.word == "Expired" -> DomainPhase.Expired
        transferring(service, state.domain) -> DomainPhase.Transfer
        word.word in setOf("Active", "Expires soon", "Payment due") -> DomainPhase.Live
        else -> DomainPhase.Closed
    }

    LaunchedEffect(service.uuid, online) {
        if (!online) return@LaunchedEffect
        store.readDomain(service)
        if (phase == DomainPhase.Live) store.readZone(service, COUNT_AGE)
        store.sync(service)
    }

    fun set(on: Boolean) {
        if (!online) {
            asking = false
            waiting = on
            return
        }
        if (switching) return
        switching = true
        scope.launch {
            try {
                store.setAutoRenew(service, on)
                toasts.show(Mood.Ok, t(if (on) "Automatic renewal is on." else "Automatic renewal is off."))
                launch { kmer.store.refresh() }
            } catch (error: ApiError) {
                toasts.show(Mood.Error, error.renewalSentence())
            } finally {
                asking = false
                switching = false
            }
        }
    }

    val rule = account.data?.renewals?.firstOrNull { it.serviceId.substringAfter(':') == service.uuid }
    DomainOverviewScreen(
        DomainView(
            state.domain?.name ?: service.title, word, phase,
            formats.millis(state.domain?.registeredAt), expires, state.domain?.transferLock, state.domain?.privacy,
            loading = state.domain == null && state.domainError == null && online,
            autoRenew = service.autoRenew, renewsSoon = expires != null && expires - now < 30 * ServiceState.DAY,
            switch = when {
                !account.may(Permission.Spend) -> RenewalSwitch.Hidden
                switching || rule?.canToggle == false -> RenewalSwitch.Disabled
                else -> RenewalSwitch.Shown
            },
            records = state.zone?.records?.size, managed = state.managed, connected = state.connected,
            offline = offlineSentence(online, account.data?.savedAt),
        ),
        onRenewal = { on -> if (on) asking = true else set(false) },
        onRecords = { nav.open(DnsRecords(service.id)) },
        onNameservers = { nav.open(Nameservers(service.id)) },
        onSupport = if (account.may(Permission.Support)) ({ nav.openIn(Tab.Support, SupportRoute.New(service.id)) }) else null,
        onRefresh = {
            scope.launch {
                refreshing = true
                kmer.store.refresh()
                store.readDomain(service)
                if (phase == DomainPhase.Live) store.readZone(service)
                refreshing = false
            }
        },
        refreshing = refreshing,
    ) {
        if (asking) TurnOnRenewal(service.title, switching, { asking = false }) { set(true) }
        waiting?.let { on -> OfflineModal({ waiting = null }) { waiting = null; set(on) } }
    }
}

/** The server explains these refusals itself; the others only have a code. */
private fun ApiError.renewalSentence(): String = when {
    code == "auto_renew_unavailable" && text.isNotBlank() -> text
    status == 409 -> t("Automatic renewal cannot be changed for this domain. Contact support.")
    else -> sentence()
}

@Composable
internal fun NameserversPage(store: DomainsStore, service: Service) {
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val online = platform.isOnline()
    val state by store.state(service).collectAsState()
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    val read: () -> Unit = {
        scope.launch {
            reading = true
            store.readDomain(service)
            reading = false
        }
    }
    LaunchedEffect(service.uuid, online) { if (online || state.domain == null) read() }
    NameserversScreen(
        state.domain?.name ?: service.title, state.domain?.nameservers, failed = state.domainError != null && !reading,
        onCopy = { platform.copy(it); toasts.show(Mood.Ok, t("Address copied.")) }, onRetry = read, onRefresh = read,
    )
}

/** Null when the phone has a network. */
internal fun offlineSentence(online: Boolean, savedAt: Long?): String? = when {
    online -> null
    savedAt != null && savedAt > 0 && formats.isToday(savedAt) -> t("Offline. Last updated today at {0}.", formats.time(savedAt))
    else -> t("You are offline")
}

/** Sentence for a failure that belongs to no field. */
internal fun ApiError.sentence(): String = when {
    forbidden -> t("You can view these records. Ask the owner for more access.")
    tooMany -> tooManyText(this)
    code == DomainErrors.MANAGED -> t("This record is needed by your email service and cannot be changed here.")
    status == 0 || status >= 500 || text.isBlank() -> t("Something went wrong")
    else -> text
}

/** Reading of the zone that the list shows. */
internal val DomainState.zoneFailed: Boolean get() = zone == null && (zoneError != null || !connected)
