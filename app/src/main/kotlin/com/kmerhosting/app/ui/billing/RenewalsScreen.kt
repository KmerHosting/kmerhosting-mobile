package com.kmerhosting.app.ui.billing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.common.ErrorPage
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.Value
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.billing.RenewalPlan
import com.kmerhosting.shared.store.AccountState

@Composable
internal fun Renewals(account: AccountState, onRefresh: () -> Unit) {
    val kmer = LocalKmer.current
    val data = account.data
    if (data == null) {
        if (account.error != null && !account.loading) ErrorPage(Tab.Account, t("Upcoming renewals"), onRefresh) else RenewalsSkeleton()
        return
    }
    val plan = remember(data.renewals) { RenewalPlan.of(data.renewals, kmer.clock.now(), formats::millis) }
    RenewalsScreen(plan, data.summary.credit.balanceMicros, onRefresh, account.loading)
}

@Composable
fun RenewalsScreen(plan: RenewalPlan, creditMicros: Long, onRefresh: (() -> Unit)? = null, refreshing: Boolean = false) =
    Page({ TopBar(t("Upcoming renewals")) }, Tab.Account, onRefresh = onRefresh, refreshing = refreshing) {
        OfflineLine()
        Sub(t("Next 30 days: {0}. Your credit is {1}.", formats.money(plan.totalMicros), formats.money(creditMicros)))
        if (plan.due.isNotEmpty()) Rows(plan.due) { due ->
            val date = formats.day(due.at)
            // Without automatic renewal nothing is taken: no price, only the day it ends.
            Item(due.renewal.title, if (due.charged) t("Renews {0}", date) else t("Expires on {0}", date), icon(due.renewal)) {
                if (due.charged && due.priceMicros != null) Value(formats.money(due.priceMicros!!))
            }
        }
        Small(t("Renewals are taken from your account credit."), Modifier.padding(horizontal = 16.dp))
    }

private fun icon(renewal: Renewal): ImageVector = "${renewal.serviceType} ${renewal.source}".lowercase().let {
    when {
        "vps" in it || "lxc" in it -> Carbon.VirtualMachine
        "domain" in it -> Carbon.Earth
        "email" in it -> Carbon.Email
        else -> Carbon.Application
    }
}

@Composable
private fun RenewalsSkeleton() = Page({ TopBar(t("Upcoming renewals")) }, Tab.Account) {
    Box(Modifier.height(20.dp).padding(vertical = 4.dp)) { Skeleton(Modifier.fillMaxWidth(.8f).height(12.dp)) }
    Rows(listOf(.52f to .34f, .44f to .36f, .36f to .36f)) { (first, second) -> Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second) } }
}
