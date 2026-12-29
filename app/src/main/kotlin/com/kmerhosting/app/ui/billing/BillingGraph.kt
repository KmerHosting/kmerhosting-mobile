package com.kmerhosting.app.ui.billing

import androidx.compose.foundation.lazy.LazyListState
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
import com.kmerhosting.app.ui.common.WhenBackOnline
import com.kmerhosting.app.ui.common.errorText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.billing.BillingApi
import com.kmerhosting.shared.billing.BillingStore
import com.kmerhosting.shared.billing.DocumentFilter
import kotlinx.coroutines.launch

/** One invoice, receipt or credit note. */
data class DocumentDetail(val id: String) : BillingRoute

/** What the billing screens keep between them: going back from a document finds the same list at the same place. */
internal class Billing(val kmer: Kmer) {
    val store = BillingStore(BillingApi(kmer.backend), kmer.cache, kmer.store)

    /** Null until the customer chooses: the list then opens on the year of the newest document. */
    var filter: DocumentFilter? by mutableStateOf(null)
    var scroll = LazyListState()

    fun forgetChoices() {
        filter = null
        scroll = LazyListState()
    }

    companion object {
        private var made: Billing? = null

        fun of(kmer: Kmer): Billing = made?.takeIf { it.kmer === kmer } ?: Billing(kmer).also { made = it }
    }
}

/** Reading only: no payment, no added credit and no renewal by hand, here or behind a link. */
@Composable
fun BillingGraph(route: BillingRoute) {
    val kmer = LocalKmer.current
    val billing = remember(kmer) { Billing.of(kmer) }
    val account = accountState()
    val owner = BillingStore.ownerOf(account)
    remember(owner) {
        billing.store.enter()
        owner
    }
    val state by billing.store.state.collectAsState()

    if (!account.may(Permission.ViewBilling) || state.error?.forbidden == true) {
        PrivateBillingScreen(account.open?.let { it.name.ifBlank { it.email } }.orEmpty())
        return
    }
    LaunchedEffect(owner, route) { if (account.data != null && route != BillingRoute.Renewals) billing.store.refresh() }
    WhenBackOnline { billing.store.refresh() }
    LaunchedEffect(state.error) { if (state.error?.code == "member_access_ended") kmer.store.refresh() }

    val scope = rememberCoroutineScope()
    val toasts = LocalToasts.current
    val refresh: () -> Unit = {
        scope.launch {
            kmer.store.refresh()
            billing.store.refresh()
            (kmer.store.state.value.error ?: billing.store.state.value.error)?.let { toasts.show(Mood.Error, errorText(it)) }
        }
    }
    when (route) {
        BillingRoute.Renewals -> Renewals(account, refresh)
        BillingRoute.Documents -> Documents(billing, state, refresh)
        is DocumentDetail -> Document(route.id, billing.store, state, refresh)
        else -> Overview(billing, account, state, refresh)
    }
}
