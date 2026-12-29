package com.kmerhosting.app.ui.vps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.nav.VpsRoute
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.store.AccountState
import com.kmerhosting.shared.vps.VpsStore
import com.kmerhosting.shared.vps.vps

data class VpsHistoryRoute(override val id: String) : VpsRoute
data class VpsBillingRoute(override val id: String) : VpsRoute

/** Screens of a server. */
@Composable
fun VpsGraph(route: VpsRoute) = when (route) {
    is VpsRoute.Overview -> VpsOverview(route.id)
    is VpsHistoryRoute -> VpsHistoryLive(route.id)
    is VpsBillingRoute -> VpsBillingLive(route.id)
    else -> VpsMoreGraph(route)
}

/** What the person may do on this server. On one's own account, everything. */
data class VpsRights(
    val manage: Boolean = true, val access: Boolean = true, val delete: Boolean = true,
    val spend: Boolean = true, val billing: Boolean = true, val owner: Boolean = true,
) {
    /** Role "viewer": nothing to do on the page but read. */
    val viewer: Boolean get() = !manage && !access && !delete && !spend

    companion object {
        fun of(state: AccountState) = VpsRights(
            state.may(Permission.ManageServices), state.may(Permission.AccessServices), state.may(Permission.DeleteServices),
            state.may(Permission.Spend), state.may(Permission.ViewBilling), state.open == null,
        )
    }
}

/** The service [id] of the account that is open, and its server: null while unknown, or when there is none. */
class OpenVps(val service: Service?, val store: VpsStore?, val rights: VpsRights, val account: AccountState)

@Composable
fun openVps(id: String): OpenVps {
    val servers = LocalKmer.current.vps
    val account = accountState()
    val service = account.data?.service(id)
    val store = remember(servers, service?.id, service?.instanceId, account.open?.id) { service?.let(servers::of) }
    return OpenVps(service, store, VpsRights.of(account), account)
}
