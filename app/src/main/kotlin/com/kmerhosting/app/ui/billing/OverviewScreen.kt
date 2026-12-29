package com.kmerhosting.app.ui.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.common.ErrorPage
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.common.rememberAction
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SectionTitle
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Label
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.billing.BillingApi
import com.kmerhosting.shared.billing.BillingState
import com.kmerhosting.shared.billing.CreditEntry
import com.kmerhosting.shared.billing.Movement
import com.kmerhosting.shared.billing.RenewalPlan
import com.kmerhosting.shared.store.AccountState

data class OverviewView(
    val creditMicros: Long,
    /** Shown only when something is owed. */
    val debtMicros: Long,
    /** Number of documents; null when it is not known. */
    val documents: Int?,
    val plan: RenewalPlan,
    val history: List<CreditEntry>,
    val more: More = More.None,
    /** Page of the history to read next. */
    val nextPage: Int = 1,
) {
    enum class More { None, Loading, Failed }
}

@Composable
internal fun Overview(billing: Billing, account: AccountState, state: BillingState, onRefresh: () -> Unit) {
    val nav = LocalNavigator.current
    val kmer = LocalKmer.current
    LaunchedEffect(Unit) { billing.forgetChoices() }
    val data = account.data
    val history = state.history
    if (data == null || history == null) {
        if ((account.error ?: state.error) != null && !account.loading && !state.loading) ErrorPage(Tab.Account, t("Billing"), onRefresh) else OverviewSkeleton()
        return
    }
    val plan = remember(data.renewals) { RenewalPlan.of(data.renewals, kmer.clock.now(), formats::millis) }
    OverviewScreen(
        OverviewView(
            data.summary.credit.balanceMicros, data.summary.debt.balanceMicros, state.documents?.size, plan, history,
            if (!state.hasMore) OverviewView.More.None else if (state.moreError != null) OverviewView.More.Failed else OverviewView.More.Loading,
            state.historyPages,
        ),
        onDocuments = { nav.open(BillingRoute.Documents) }, onRenewals = { nav.open(BillingRoute.Renewals) },
        onMore = billing.store::loadMore, onRefresh = onRefresh, refreshing = account.loading || state.loading,
    )
}

@Composable
fun OverviewScreen(
    view: OverviewView, onDocuments: () -> Unit = {}, onRenewals: () -> Unit = {}, onMore: suspend () -> Unit = {},
    onRefresh: (() -> Unit)? = null, refreshing: Boolean = false,
) = Page({ TopBar(t("Billing")) }, Tab.Account, NoPadding, onRefresh = onRefresh, refreshing = refreshing, scroll = false) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OfflineLine()
                CreditPanel(view.creditMicros, view.debtMicros)
                if (view.plan.exceeds(view.creditMicros)) Note(Mood.Warn, t("Not enough credit for upcoming renewals"), shortfall(view.plan), t("View renewals"), onLink = onRenewals)
                Rows(
                    { Item(t("Invoices and receipts"), view.documents?.let(::documentCount), Carbon.Receipt, onClick = onDocuments) { Chevron() } },
                    { Item(t("Upcoming renewals"), t("{0} before {1}", view.plan.charged.size, formats.day(view.plan.until)), Carbon.Renew, onClick = onRenewals) { Chevron() } },
                )
                if (view.history.isNotEmpty()) SectionTitle(t("History"))
            }
        }
        itemsIndexed(view.history, key = { _, entry -> entry.id }) { index, entry ->
            PanelRow(index == 0, index == view.history.lastIndex && view.more == OverviewView.More.None) { MovementRow(entry) }
        }
        if (view.more != OverviewView.More.None) item {
            PanelRow(first = false, last = true) {
                if (view.more == OverviewView.More.Failed) Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), Alignment.Center) { MoreAgain(onMore) }
                else {
                    // Drawn only when the end of the list comes near: that is when the next page is asked.
                    LaunchedEffect(view.nextPage) { onMore() }
                    HistorySkeletonRow(.62f)
                }
            }
        }
    }
}

@Composable
private fun MoreAgain(onMore: suspend () -> Unit) {
    val again = rememberAction(block = onMore)
    Link(t("Try again")) { again() }
}

private fun documentCount(count: Int): String = when {
    count == 1 -> t("1 document")
    // The server stops there: there may be more.
    count >= BillingApi.MOST -> t("{0} documents", "${BillingApi.MOST}+")
    else -> t("{0} documents", count)
}

private fun shortfall(plan: RenewalPlan): String {
    val date = formats.day(plan.until)
    val total = formats.money(plan.totalMicros)
    return if (plan.charged.size == 1) t("1 renewal before {0} costs {1}. Services without enough credit are not renewed.", date, total)
    else t("{0} renewals before {1} cost {2}. Services without enough credit are not renewed.", plan.charged.size, date, total)
}

@Composable
private fun CreditPanel(credit: Long, debt: Long) = Panel {
    Label(t("Available account credit"))
    Spacer(Modifier.height(4.dp))
    Txt(formats.money(credit), size = 32, line = 40, weight = 600)
    if (debt > 0) {
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(kh.line))
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Sub(t("Outstanding amount"), Modifier.weight(1f))
            Txt(formats.money(debt), weight = 600, color = kh.errText, maxLines = 1)
        }
    }
}

@Composable
private fun MovementRow(entry: CreditEntry) = Item(
    movementText(Movement.of(entry.description, entry.type)), formats.millis(entry.createdAt)?.let(formats::fullDay),
) { Txt(formats.money(entry.amountMicros, signed = true), size = 15, line = 21, weight = 600, color = if (entry.amountMicros > 0) kh.ok else kh.t1, maxLines = 1) }

/** Same shape as the loaded page, so nothing moves when it arrives. */
@Composable
fun OverviewSkeleton() = Page({ TopBar(t("Billing")) }, Tab.Account) {
    Panel(Modifier.height(92.dp)) {
        Skeleton(Modifier.padding(top = 2.dp).size(136.dp, 11.dp))
        Skeleton(Modifier.padding(top = 14.dp).size(112.dp, 26.dp))
    }
    Rows(listOf(.56f to .36f, .52f to .40f)) { (first, second) -> Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second, end = false) } }
    Column {
        SectionTitle(t("History"))
        Rows(listOf(.62f, .38f, .68f, .48f)) { HistorySkeletonRow(it) }
    }
}

@Composable
private fun HistorySkeletonRow(width: Float) = Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Skeleton(Modifier.fillMaxWidth(width).height(14.dp))
        Skeleton(Modifier.padding(top = 9.dp).fillMaxWidth(.32f).height(11.dp))
    }
    Skeleton(Modifier.size(52.dp, 14.dp))
}
