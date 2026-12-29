package com.kmerhosting.app.ui.domains

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.domains.DnsDraft
import com.kmerhosting.shared.domains.DnsProblems
import com.kmerhosting.shared.domains.DnsRecord
import com.kmerhosting.shared.domains.DomainErrors
import com.kmerhosting.shared.domains.DomainsStore
import com.kmerhosting.shared.domains.protectingEmail
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

@Composable
internal fun DnsPage(store: DomainsStore, service: Service) {
    val nav = LocalNavigator.current
    val account = accountState()
    val online = LocalPlatform.current.isOnline()
    val state by store.state(service).collectAsState()
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf<DnsRecord?>(null) }
    var reading by remember { mutableStateOf(false) }
    val read: () -> Unit = {
        scope.launch {
            reading = true
            store.readZone(service)
            reading = false
        }
    }
    LaunchedEffect(service.uuid, online) { store.readZone(service, 60_000) }

    val email = account.data?.summary?.services.orEmpty().any { it.kind == Service.Kind.Email && it.title.equals(service.title, ignoreCase = true) && !ServiceState.ended(it) }
    val zone = remember(state.zone, email) { state.zone?.protectingEmail(email) }
    DnsScreen(
        DnsView(
            zone?.records, state.zoneFailed && !reading, state.managed != false, account.may(Permission.ManageServices),
            filter, offlineSentence(online, state.zone?.readAt),
        ),
        onFilter = { filter = it },
        onAdd = { nav.open(RecordForm(service.id)) },
        onOpen = { if (it.readOnly) shown = it else nav.open(RecordForm(service.id, it)) },
        onRetry = read, onRefresh = read, refreshing = reading,
    ) { shown?.let { RecordSheet(it) { shown = null } } }
}

private enum class FormWindow { Type, Ttl, Delete }

@Composable
internal fun RecordFormPage(store: DomainsStore, service: Service, record: DnsRecord?) {
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val online = LocalPlatform.current.isOnline()
    val state by store.state(service).collectAsState()
    val scope = rememberCoroutineScope()
    val abilities = remember(state.data.link) { store.abilities(service) }
    val first = remember { record?.let(DnsDraft::of) ?: DnsDraft() }
    var draft by remember { mutableStateOf(first) }
    var problems by remember { mutableStateOf(DnsProblems()) }
    var window by remember { mutableStateOf<FormWindow?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** What to do again when the network is back. */
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun send(deleting: Boolean, done: () -> Unit, action: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                action()
                nav.up()
                done()
            } catch (error: ApiError) {
                window = null
                val field = if (deleting) null else fieldProblem(error.code)
                when {
                    field != null -> problems = field
                    error.code == DomainErrors.OLD_RECORD_LEFT -> {
                        nav.up()
                        toasts.show(Mood.Warn, t("The new record is saved, but the old one is still there."))
                    }
                    error.code == DomainErrors.RECORD_GONE -> {
                        nav.up()
                        toasts.show(Mood.Warn, t("This record no longer exists."))
                    }
                    error.code == DomainErrors.UNCONFIRMED -> toasts.show(Mood.Error, t("The change could not be confirmed. Check your connection, then try again."))
                    else -> toasts.show(Mood.Error, error.sentence())
                }
            } finally {
                busy = false
            }
        }
    }

    fun save() {
        if (busy) return
        if (draft == first) {
            nav.up()
            return
        }
        problems = draft.check(service.title, abilities, state.zone?.records.orEmpty().filterNot { record != null && it.sameAs(record) })
        if (!problems.none) return
        if (!online) {
            waiting = ::save
            return
        }
        val new = draft.record(service.title)
        send(false, { toasts.show(Mood.Ok, savedSentence(new.ttl)) }) { store.save(service, record, new) }
    }

    fun delete() {
        if (busy || record == null) return
        if (!online) {
            window = null
            waiting = ::delete
            return
        }
        send(true, {}) { store.delete(service, record) }
    }

    // While the answer is awaited, leaving would hide it.
    OnBack(busy) {}
    RecordFormScreen(
        RecordFormView(draft, editing = record != null, problems = problems, saving = busy && window == null),
        onChange = { draft = it; problems = DnsProblems() },
        onPickType = { window = FormWindow.Type }, onPickTtl = { window = FormWindow.Ttl },
        onSave = ::save, onDelete = { window = FormWindow.Delete },
        onBack = { if (!busy) nav.up() },
    ) {
        when (window) {
            // The type of an existing record is part of what it is: only the current one is listed.
            FormWindow.Type -> TypeSheet(if (record == null) abilities.types else listOf(draft.type), draft.type, { window = null }) { draft = if (it == draft.type) draft else draft.withType(it); problems = DnsProblems(); window = null }
            FormWindow.Ttl -> TtlSheet(draft.ttl, { window = null }) { draft = draft.copy(ttl = it); window = null }
            FormWindow.Delete -> if (record != null) DeleteRecord(record, busy, { window = null }, ::delete)
            null -> Unit
        }
        waiting?.let { again -> OfflineModal({ waiting = null }) { waiting = null; again() } }
    }
}
