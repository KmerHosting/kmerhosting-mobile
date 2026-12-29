package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.components.Switch
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.vps.VpsDetail
import com.kmerhosting.shared.vps.VpsKind
import com.kmerhosting.shared.vps.VpsOutcome
import com.kmerhosting.shared.vps.VpsWork
import kotlinx.coroutines.launch

/** Subscription of the server and its automatic renewal. [documents]: how many, null when it is not known. */
@Composable
fun VpsBillingScreen(
    view: VpsView?, documents: Int? = null, refreshing: Boolean = false, onRefresh: () -> Unit = {},
    onRenewal: (Boolean) -> Unit = {}, onDocuments: () -> Unit = {}, over: @Composable BoxScope.() -> Unit = {},
) = Page(top = { TopBar(t("Billing")) }, tab = Tab.Services, onRefresh = onRefresh, refreshing = refreshing, over = over) {
    if (view == null) {
        Rows(listOf(.5f, .42f, .46f)) { Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(it, .3f, end = false, icon = false) } }
        return@Page
    }
    val vps = view.vps
    if (view.offline) VpsStrip(Carbon.WifiOff, offlineSince(view.savedAt), 10)
    VpsFacts(
        t("Subscription"),
        listOf(
            t("Current plan") to if (vps.kind == VpsKind.Kvm && vps.plan.isBlank()) t("KVM VPS") else vps.plan,
            (if (vps.autoRenew) t("Next renewal") else t("Expires")) to fullDay(vps.cancelAt ?: vps.renewsAt),
            t("Renewal period") to tn(vps.months, "1 month", "{0} months"),
            t("Storage") to vps.diskGb?.let { t("{0} GB", it) },
        ),
    )
    if (!vps.free) Rows({
        val changing = view.work as? VpsWork.Renewal
        val detail = if (vps.autoRenew) t("From your account credit") else if (vps.billing == "cancellation_scheduled") billingLine(vps) else t("Off")
        Item(t("Automatic renewal"), detail) {
            if (changing != null) Spinner()
            Switch(changing?.enabled ?: vps.autoRenew, t("Automatic renewal"), vps.canChangeRenewal && view.rights.spend && !view.quiet, onRenewal)
        }
    })
    if (view.rights.billing) Rows({ Item(t("Documents"), documents?.let { tn(it, "1 invoice or receipt", "{0} invoices and receipts") }, onClick = onDocuments) { Chevron() } })
}

/** Turning it off ends the server; turning it on will use the credit. Both are said before. */
@Composable
fun BoxScope.VpsRenewalConfirm(vps: VpsDetail, enable: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) = Modal(
    t(if (enable) "Turn on automatic renewal?" else "Turn off automatic renewal?"),
    listOf(ModalButton(t("Cancel"), Kind.Outline, onClick = onClose), ModalButton(t(if (enable) "Turn on" else "Turn off"), onClick = onConfirm)),
    onClose,
) {
    if (enable) ModalText(t("{0} renews from your account credit before it expires. You can turn this off at any time.", vps.hostname))
    else {
        // Once the renewal is overdue, the date above the actions of the page is the one that counts.
        val end = day(vps.renewsAt).takeIf { vps.billing == "active" }
        if (end != null) ModalText(t("Ends on {0}", end))
        if (end != null && vps.kind == VpsKind.Lxc) ModalText(t("The server remains active until then. Its data is deleted seven days later."))
    }
}

@Composable
internal fun VpsBillingLive(id: String) {
    val kmer = LocalKmer.current
    val open = openVps(id)
    val store = open.store ?: return VpsBillingScreen(null)
    val state by store.state.collectAsState()
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    var asked by remember { mutableStateOf<Boolean?>(null) }
    var offline by remember { mutableStateOf<Boolean?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    KeepFresh(store)

    fun change(enabled: Boolean) {
        if (!platform.online()) {
            offline = enabled
            return
        }
        store.setAutoRenew(enabled) { outcome ->
            when (outcome) {
                VpsOutcome.Done -> {
                    toasts.show(Mood.Ok, t(if (enabled) "Automatic renewal is on." else "Automatic renewal is off."))
                    // The lists and the upcoming renewals show it too.
                    scope.launch { kmer.store.refresh() }
                }
                is VpsOutcome.Failed -> toasts.show(Mood.Error, refusal(outcome.error))
                VpsOutcome.Unconfirmed -> Unit
            }
        }
    }
    val detail = state.detail
    val view = detail?.let { VpsView(it, state.sample, state.savedAt, kmer.clock.now(), !platform.isOnline() || state.offline, state.work, open.rights) }
    fun refresh() {
        scope.launch {
            refreshing = true
            store.refresh()
            refreshing = false
        }
    }
    val error = state.error
    if (view == null && error != null) return Page(top = { TopBar(t("Billing")) }, tab = Tab.Services) { VpsProblem(error, ::refresh) }
    VpsBillingScreen(view, null, refreshing, ::refresh, { asked = it }, { nav.open(BillingRoute.Documents) }) {
        val enable = asked
        val again = offline
        if (enable != null && detail != null) VpsRenewalConfirm(detail, enable, { asked = null; change(enable) }) { asked = null }
        if (again != null) VpsOffline({ offline = null; change(again) }) { offline = null }
    }
}
