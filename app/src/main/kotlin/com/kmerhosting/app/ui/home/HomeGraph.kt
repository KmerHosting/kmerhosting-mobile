package com.kmerhosting.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.initials
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.HomeRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.NotificationsRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.services.serviceRoute
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.home.homeOf
import com.kmerhosting.shared.store.AccountState
import kotlinx.coroutines.launch

/** Screens of this area. */
@Composable
fun HomeGraph(route: HomeRoute) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val state = accountState()
    val refresh = rememberRefresh()
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    val email = kmer.sessions.session?.email.orEmpty()
    val offline = state.offline || !LocalPlatform.current.isOnline()
    val view = homeView(state, email, offline, refresh.byHand, kmer.clock.now())

    fun openAccount(id: String?) {
        choosing = false
        if (id == state.open?.id) return
        kmer.store.openAccount(state.accounts.firstOrNull { it.id == id })
        // Its services belong to another account now.
        nav.reset()
        scope.launch { kmer.store.refresh() }
    }

    UpdateNotice()
    HomeScreen(
        view,
        HomeActions(
            refresh = refresh.ask,
            notifications = { nav.open(NotificationsRoute.List) },
            account = { if (state.accounts.isEmpty()) nav.openIn(Tab.Account) else choosing = true },
            leave = { openAccount(null) },
            services = { nav.openIn(Tab.Services) },
            renewals = { nav.open(BillingRoute.Renewals) },
            open = { service -> serviceRoute(service)?.let(nav::open) },
        ),
        refresh.byHand,
    ) {
        if (choosing) AccountsSheet(me(state, email), state.accounts, state.open, { choosing = false }) { openAccount(it?.id) }
    }
}

private fun me(state: AccountState, email: String): Me {
    val summary = state.data?.summary
    val name = if (state.open != null) summary?.member?.fullName else summary?.profile?.fullName?.ifBlank { summary.user.fullName }
    return Me(initials(name.orEmpty().ifBlank { email }), email, summary?.profile?.profilePhotoUrl.takeIf { state.open == null })
}

internal fun homeView(state: AccountState, email: String, offline: Boolean, byHand: Boolean, now: Long): HomeView {
    val open = state.open
    val data = state.data
    val me = me(state, email)
    val home = data?.let { homeOf(it, state.may(Permission.ViewBilling), now, formats::millis) }
    return HomeView(
        title = open?.label ?: t("Hello, {0}", data?.summary?.profile?.shortName.orEmpty().ifBlank { email.substringBefore('@') }),
        initials = if (open != null) initials(open.label) else me.initials,
        photo = me.photo,
        bell = open == null,
        unread = (data?.summary?.unreadNotificationCount ?: 0) > 0,
        offlineSince = data?.savedAt?.takeIf { offline },
        member = open?.let { MemberAccount(it.label, roleName(it.role)) },
        // Nothing to look at yet: the refresh that was asked shows the skeleton.
        home = home?.takeUnless { byHand && it.services.isEmpty() },
        failed = data == null && state.error != null && !state.loading,
    )
}
