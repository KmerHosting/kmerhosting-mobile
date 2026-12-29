package com.kmerhosting.app.ui.domains

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.DomainRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.ServicesRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.domains.DnsRecord
import com.kmerhosting.shared.domains.DomainsStore
import kotlinx.coroutines.launch

data class DnsRecords(override val id: String) : DomainRoute
data class Nameservers(override val id: String) : DomainRoute

/** [record] is null for a new one. */
data class RecordForm(override val id: String, val record: DnsRecord? = null) : DomainRoute

/** Screens of this area. */
@Composable
fun DomainGraph(route: DomainRoute) {
    val kmer = LocalKmer.current
    val account = accountState()
    val service = account.data?.service(route.id)
    val store = domainsStore(kmer, account.open?.id)
    if (service == null) {
        LaunchedEffect(account.open?.id) { if (account.data == null) kmer.store.refresh() }
        val nav = LocalNavigator.current
        val scope = rememberCoroutineScope()
        return if (account.data == null && (account.error == null || account.loading)) DomainSkeletonScreen()
        else if (account.data == null) Page(top = { TopBar() }, tab = Tab.Services) {
            Empty(Carbon.WarningAlt, t("Something went wrong"), t("The page could not be displayed. Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary) { scope.launch { kmer.store.refresh() } }
        }
        else Page(top = { TopBar() }, tab = Tab.Services) {
            Empty(Carbon.Search, t("Service not found"), t("It was removed, or it belongs to another account."), Modifier.weight(1f), t("Back to services")) { nav.openIn(Tab.Services, ServicesRoute.List()) }
        }
    }
    when (route) {
        is DnsRecords -> DnsPage(store, service)
        is RecordForm -> RecordFormPage(store, service, route.record)
        is Nameservers -> NameserversPage(store, service)
        else -> OverviewPage(store, service)
    }
}

/** One store for the screens of this area; a new one when another person or account is open. */
private var latest: Pair<List<Any?>, DomainsStore>? = null

private fun domainsStore(kmer: Kmer, account: String?): DomainsStore {
    val owner = listOf(kmer, kmer.sessions.session?.userId, account)
    latest?.takeIf { it.first == owner }?.let { return it.second }
    return DomainsStore(kmer.backend, kmer.account, kmer.store, kmer.cache, kmer.clock).also { latest = owner to it }
}
