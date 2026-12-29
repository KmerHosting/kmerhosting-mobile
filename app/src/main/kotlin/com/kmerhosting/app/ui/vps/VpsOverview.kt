package com.kmerhosting.app.ui.vps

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
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Toasts
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.Platform
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.PowerAction
import com.kmerhosting.shared.vps.VpsDetail
import com.kmerhosting.shared.vps.VpsOutcome
import com.kmerhosting.shared.vps.VpsStore
import com.kmerhosting.shared.vps.state
import kotlinx.coroutines.launch

/** What is open above the page. */
private sealed interface Window {
    data object Menu : Window
    data object Password : Window
    data class Confirm(val action: PowerAction) : Window
    data class Offline(val retry: () -> Unit) : Window
}

@Composable
internal fun VpsOverview(id: String) {
    val kmer = LocalKmer.current
    val open = openVps(id)
    val store = open.store
    if (store == null) return NoServer(open)

    val state by store.state.collectAsState()
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val platform = LocalPlatform.current
    val online = platform.isOnline()
    val scope = rememberCoroutineScope()
    var window by remember { mutableStateOf<Window?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val power = remember(store) { VpsPower(store, toasts, platform) }
    KeepFresh(store)

    // Without a network an action is not even tried, and never sent later.
    fun connected(action: () -> Unit) {
        if (platform.online()) action() else window = Window.Offline { connected(action) }
    }
    val detail = state.detail
    val view = detail?.let { VpsView(it, state.sample, state.savedAt, kmer.clock.now(), !online || state.offline, state.work, open.rights) }
    fun refresh() {
        scope.launch {
            refreshing = true
            store.refresh()
            refreshing = false
        }
    }
    val actions = VpsActions(
        power = { if (it == PowerAction.Restart || it == PowerAction.Stop) window = Window.Confirm(it) else connected { power.run(it) } },
        terminal = { nav.open(Terminal(id)) }, password = { window = Window.Password }, snapshots = { nav.open(Snapshots(id)) },
        access = { nav.open(Access(id)) }, usage = { nav.open(Usage(id)) }, billing = { nav.open(VpsBillingRoute(id)) }, history = { nav.open(VpsHistoryRoute(id)) },
        support = { nav.open(SupportRoute.New(id)) },
        keep = { connected { store.keep { if (it is VpsOutcome.Failed) toasts.show(Mood.Error, refusal(it.error)) } } },
        reactivate = { connected { store.reactivate { if (it is VpsOutcome.Failed) toasts.show(Mood.Error, refusal(it.error)) } } },
        copy = { value, said ->
            platform.copy(value)
            toasts.show(Mood.Ok, said)
        },
        menu = { window = Window.Menu }, refresh = ::refresh,
    )
    val error = state.error
    // What the phone kept is not shown for a server that is gone or that this person may no longer see.
    val closed = error != null && (error.status == 404 || error.forbidden)
    if (error != null && (view == null || closed)) {
        return Page(top = { TopBar() }, tab = Tab.Services, onRefresh = ::refresh, refreshing = refreshing) { VpsProblem(error, ::refresh) }
    }
    VpsOverviewScreen(view, actions, refreshing) {
        when (val shown = window) {
            Window.Menu -> if (view != null) VpsMenu(view, actions) { if (window == Window.Menu) window = null }
            Window.Password -> RootPasswordSheet(id) { window = null }
            is Window.Confirm -> VpsConfirm(shown.action, detail?.hostname.orEmpty(), { window = null; connected { power.run(shown.action) } }) { window = null }
            is Window.Offline -> VpsOffline({ window = null; shown.retry() }) { window = null }
            null -> Unit
        }
    }
}

/** Reads the server again while the page is on the screen, and as soon as the network is back. */
@Composable
internal fun KeepFresh(store: VpsStore) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val watching = platform.inForeground() && platform.isOnline()
    LaunchedEffect(store, watching) { if (watching) store.watch() else if (store.state.value.detail == null) store.refresh() }
    // The owner removed this person: the account says it, everywhere at once.
    val state by store.state.collectAsState()
    val ended = state.error?.code == "member_access_ended"
    LaunchedEffect(ended) { if (ended) kmer.store.refresh() }
}

/** The service is unknown, still loading, or its server is not created yet. */
@Composable
private fun NoServer(open: OpenVps) {
    val kmer = LocalKmer.current
    val scope = rememberCoroutineScope()
    val service = open.service
    val retry: () -> Unit = { scope.launch { kmer.store.refresh() } }
    when {
        open.account.data == null && open.account.error == null -> VpsOverviewScreen(null)
        service != null && service.status in setOf("pending", "provisioning", "processing") ->
            VpsOverviewScreen(VpsView(VpsDetail(hostname = service.title, plan = service.plan.orEmpty(), order = "provisioning")), VpsActions(refresh = retry))
        else -> Page(top = { TopBar() }, tab = Tab.Services) {
            VpsProblem(open.account.error?.takeIf { service == null } ?: ApiError("service_not_found", status = if (service == null) 404 else 503), retry)
        }
    }
}

/** Start, restart, stop, freeze: says what is happening and how it ended, even after the page was left. */
internal class VpsPower(private val store: VpsStore, private val toasts: Toasts, private val platform: Platform) {
    fun run(action: PowerAction) {
        val detail = store.state.value.detail ?: return
        if (store.state.value.work != null) return
        val words = PowerWords.of(action, detail.state())
        val name = detail.hostname
        toasts.show(Mood.Busy, t(words.doingNamed, name))
        val started = store.power(action) { outcome ->
            when (outcome) {
                VpsOutcome.Done -> toasts.show(Mood.Ok, t(words.done, name))
                is VpsOutcome.Failed -> toasts.show(Mood.Error, t(words.failed), t("Try again")) { if (platform.online()) run(action) else toasts.show(Mood.Error, t("You are offline")) }
                VpsOutcome.Unconfirmed -> hideBusy()
            }
        }
        if (!started) hideBusy()
    }

    private fun hideBusy() {
        if (toasts.current?.mood == Mood.Busy) toasts.hide()
    }
}
