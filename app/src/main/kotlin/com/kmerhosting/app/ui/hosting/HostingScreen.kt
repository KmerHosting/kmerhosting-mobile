package com.kmerhosting.app.ui.hosting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Facts
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.LoadingBar
import com.kmerhosting.app.ui.components.Meter
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Label
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.hosting.ControlPanel
import com.kmerhosting.shared.hosting.HostingUsage
import com.kmerhosting.shared.hosting.InvoiceCount
import com.kmerhosting.shared.hosting.Level
import com.kmerhosting.shared.hosting.Phase
import com.kmerhosting.shared.hosting.ServiceDetails

/** Measures of the server, read apart from the rest of the page. */
sealed interface UsageState {
    data object Loading : UsageState
    data object Failed : UsageState
    data class Known(val usage: HostingUsage) : UsageState
}

data class HostingView(
    /** Null while nothing is known: the whole page is a skeleton. */
    val service: ServiceDetails? = null,
    val usage: UsageState = UsageState.Loading,
    val now: Long = 0,
    /** The address of the panel is on its way. */
    val opening: Boolean = false,
    /** The person may open the panel and see its sign-in details. */
    val access: Boolean = true,
    /** The person may see the invoices. */
    val billing: Boolean = true,
    val invoices: InvoiceCount? = null,
    /** Time of the data on the page when there is no network. */
    val offlineSince: Long? = null,
)

class HostingActions(
    val open: () -> Unit = {},
    val signIn: () -> Unit = {},
    val billing: () -> Unit = {},
    val documents: () -> Unit = {},
    val support: () -> Unit = {},
    val retryUsage: () -> Unit = {},
)

@Composable
fun HostingScreen(
    view: HostingView, actions: HostingActions = HostingActions(),
    refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, over: @Composable BoxScope.() -> Unit = {},
) = Page({ TopBar() }, Tab.Services, PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), onRefresh = onRefresh, refreshing = refreshing, over = over) {
    val service = view.service
    if (service == null) {
        HostingSkeleton()
        return@Page
    }
    ServiceHead(Carbon.Application, service, t(if (service.reseller) "Reseller hosting" else "Shared hosting"))
    if (view.offlineSince != null) OfflineLine(view.offlineSince)
    when (service.phase) {
        Phase.Preparing -> Preparing()
        Phase.Ended -> Ended(view, service, actions)
        Phase.Suspended -> {
            SuspendedNote(t("Hosting suspended"), "The renewal was not paid. Your files are kept until {0}.", service, view.now, actions.support)
            PanelButton(view, service, actions)
            About(service)
            Rows({ BillingRow(service, view.now, actions.billing) })
        }
        Phase.Running -> {
            val disk = (view.usage as? UsageState.Known)?.usage?.disk
            if (disk?.level == Level.Full) Note(Mood.Warn, t("Disk {0}% full", disk.percent), t("Delete old files or backups to keep your site running."))
            PanelButton(view, service, actions)
            Usage(view.usage, view.now, actions.retryUsage)
            About(service)
            Rows(listOfNotNull<@Composable () -> Unit>(
                if (view.access) ({ Item(t("Panel sign-in details"), t("Address, username and password"), onClick = actions.signIn) { Chevron() } }) else null,
                { BillingRow(service, view.now, actions.billing) },
            )) { it() }
        }
    }
}

/** The sentence of cPanel with the name of the panel in use: product names are the same in every language. */
internal fun panelText(english: String, panel: ControlPanel?): String =
    if (panel == null || panel == ControlPanel.CPanel) t(english) else t(english).replace(ControlPanel.CPanel.label, panel.label)

@Composable
private fun PanelButton(view: HostingView, service: ServiceDetails, actions: HostingActions) {
    if (!view.access) return
    KhButton(
        panelText(if (view.opening) "Opening cPanel…" else "Open cPanel", service.panel), Modifier.fillMaxWidth(), icon = Carbon.Launch,
        enabled = service.panelOpens && view.offlineSince == null, busy = view.opening, onClick = actions.open,
    )
}

@Composable
private fun Preparing() = Panel {
    H2(t("Your hosting is being prepared"))
    Sub(t("Panel access will appear here when it is ready. We will send you a notification."), Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(16.dp))
    LoadingBar(Modifier.fillMaxWidth())
}

@Composable
private fun Ended(view: HostingView, service: ServiceDetails, actions: HostingActions) {
    Note(Mood.Info, t(if (service.cancelled) "This service is cancelled" else service.state.word), t("Its control panel is no longer available."))
    if (view.billing) Rows({ Item(t("Documents"), view.invoices?.let(::invoicesText), onClick = actions.documents) { Chevron() } })
}

private fun invoicesText(invoices: InvoiceCount): String = when {
    invoices.more -> t("{0} invoices and receipts", "${invoices.count}+")
    invoices.count == 0 -> t("No billing documents yet")
    invoices.count == 1 -> t("1 invoice or receipt")
    else -> t("{0} invoices and receipts", invoices.count)
}

@Composable
private fun About(service: ServiceDetails) = Panel {
    H2(t("Hosting"), Modifier.padding(bottom = 12.dp))
    Facts(listOfNotNull(
        service.panel?.let { t("Panel") to it.label },
        t("Web server") to "LiteSpeed",
        service.plan?.let { t("Plan") to it },
        formats.millis(service.createdAt)?.let { t("Created") to formats.fullDay(it) },
    ))
}

@Composable
private fun Usage(state: UsageState, now: Long, onRetry: () -> Unit) = when (state) {
    UsageState.Loading -> UsageSkeleton()
    UsageState.Failed -> Panel {
        H2(t("Usage"))
        Sub(t("Usage is unavailable for the moment."), Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(10.dp))
        Link(t("Try again"), onClick = onRetry)
    }
    is UsageState.Known -> Panel {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            H2(t("Usage"), Modifier.weight(1f))
            Txt(agoText(state.usage.at, now), size = 12, line = 16, color = kh.t3)
        }
        val usage = state.usage
        // What the server did not measure is left out.
        val meters = listOf(
            Triple("Disk", usage.disk, sizeText(usage.disk)), Triple("Bandwidth", usage.bandwidth, sizeText(usage.bandwidth)),
            Triple("Email accounts", usage.emails, countText(usage.emails)), Triple("Databases", usage.databases, countText(usage.databases)),
        ).filter { it.second.used != null }
        Pairs(meters) { (label, quota, text) ->
            Label(t(label))
            Txt(text.orEmpty(), Modifier.padding(top = 2.dp))
            quota.part?.let { Meter(it.toFloat(), Modifier.padding(top = 8.dp), meterColor(quota)) }
        }
    }
}

/** Two columns, with the same spaces as [Facts]. */
@Composable
private fun <T> Pairs(items: List<T>, cell: @Composable ColumnScope.(T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
    items.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            pair.forEach { item -> Column(Modifier.weight(1f)) { cell(item) } }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun UsageSkeleton() = Panel {
    Row(Modifier.fillMaxWidth().height(22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Skeleton(Modifier.size(72.dp, 16.dp))
        Skeleton(Modifier.size(56.dp, 11.dp))
    }
    Spacer(Modifier.height(14.dp))
    Pairs(List(4) { it }) {
        Box(Modifier.height(48.dp)) {
            Column {
                Skeleton(Modifier.padding(top = 2.dp).fillMaxWidth(.44f).height(11.dp))
                Skeleton(Modifier.padding(top = 9.dp).fillMaxWidth(.78f).height(14.dp))
                Skeleton(Modifier.padding(top = 11.dp).fillMaxWidth().height(4.dp))
            }
        }
    }
}

@Composable
private fun HostingSkeleton() {
    ServiceHeadSkeleton(.48f)
    Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
    UsageSkeleton()
    Panel {
        Skeleton(Modifier.padding(top = 3.dp, bottom = 15.dp).size(72.dp, 16.dp))
        Pairs(List(4) { it }) {
            Box(Modifier.height(38.dp)) {
                Column {
                    Skeleton(Modifier.padding(top = 2.dp).fillMaxWidth(.44f).height(11.dp))
                    Skeleton(Modifier.padding(top = 9.dp).fillMaxWidth(.7f).height(14.dp))
                }
            }
        }
    }
    Rows(listOf(.48f to .60f, .30f to .56f)) { (first, second) ->
        Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second, end = false, icon = false) }
    }
}
