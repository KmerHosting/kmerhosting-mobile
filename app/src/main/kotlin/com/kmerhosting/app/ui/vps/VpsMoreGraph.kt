package com.kmerhosting.app.ui.vps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.nav.VpsRoute
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.UsageRange
import kotlinx.coroutines.launch

/** Usage, access, snapshots and terminal of one server. */
@Composable
fun VpsMoreGraph(route: VpsRoute) {
    val kmer = LocalKmer.current
    val scope = rememberCoroutineScope()
    val open = openVps(route.id)
    val store = open.store
    when {
        store == null && open.account.data == null && open.account.error == null -> Waiting(route)
        store == null -> Closed(open.account.error?.takeIf { open.service == null } ?: ApiError("service_not_found", status = 404)) { scope.launch { kmer.store.refresh() } }
        route is Usage -> UsageLive(store)
        route is Access -> AccessLive(store)
        route is Snapshots -> SnapshotsLive(store, open.rights)
        route is Terminal && open.rights.access -> TerminalLive(store, open.service?.title.orEmpty())
        else -> Closed(ApiError("member_permission_required", status = 403)) { }
    }
}

/** The services of the account are being read. */
@Composable
private fun Waiting(route: VpsRoute) = when (route) {
    is Access -> AccessScreen(null)
    is Snapshots -> SnapshotsScreen(SnapshotsView())
    else -> UsageScreen(UsageRange.Day, UsageContent.Loading)
}

@Composable
private fun Closed(error: ApiError, onRetry: () -> Unit) = Page({ TopBar() }, Tab.Services) { VpsProblem(error, onRetry) }
