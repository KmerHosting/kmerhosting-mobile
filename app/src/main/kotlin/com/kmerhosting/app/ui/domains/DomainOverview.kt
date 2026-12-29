package com.kmerhosting.app.ui.domains

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Facts
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.LoadingBar
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.Switch
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.ServiceState

/** Which page a domain gets. */
enum class DomainPhase {
    /** Works: renewal, dates, records. */
    Live,
    Transfer,
    Expired,

    /** Suspended, failed or ended: its dates only. */
    Closed,
}

enum class RenewalSwitch { Shown, Disabled, Hidden }

/** Dates are in milliseconds; null values are unknown and left out. */
data class DomainView(
    val name: String,
    val state: ServiceState,
    val phase: DomainPhase = DomainPhase.Live,
    val registered: Long? = null,
    val expires: Long? = null,
    val transferLock: Boolean? = null,
    val privacy: Boolean? = null,
    /** The registration is still being read. */
    val loading: Boolean = false,
    val autoRenew: Boolean = false,
    /** Close to the date, the credit is taken before it and not on it. */
    val renewsSoon: Boolean = false,
    val switch: RenewalSwitch = RenewalSwitch.Shown,
    /** Number of DNS records, once read. */
    val records: Int? = null,
    val managed: Boolean? = null,
    /** False when the registrar is out of reach: no renewal, records or nameservers here. */
    val connected: Boolean = true,
    val offline: String? = null,
)

@Composable
fun DomainOverviewScreen(
    view: DomainView,
    onRenewal: (Boolean) -> Unit = {},
    onRecords: () -> Unit = {},
    onNameservers: () -> Unit = {},
    /** Null when the person may not write to support for this account. */
    onSupport: (() -> Unit)? = {},
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(top = { TopBar() }, tab = Tab.Services, padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), onRefresh = onRefresh, refreshing = refreshing, over = over) {
    DomainHead(view.name, view.state)
    if (view.offline != null) OfflineLine(view.offline)
    when (view.phase) {
        DomainPhase.Live -> {
            if (view.state.word == "Expires soon" && view.expires != null)
                Note(Mood.Warn, t("Expires on {0}", formats.fullDay(view.expires)), t("After this date, your site and email stop working."))
            if (view.connected) Renewal(view, onRenewal)
            Registration(view)
            if (view.connected) Rows(
                { Item(t("DNS records"), view.records?.let { tn(it, "1 record", "{0} records") }, onClick = onRecords) { Chevron() } },
                {
                    Item(t("Nameservers"), view.managed?.let { t(if (it) "KmerHosting nameservers" else "Other nameservers are in use") }, onClick = onNameservers) { Chevron() }
                },
            )
        }
        DomainPhase.Expired -> {
            Note(
                Mood.Error, t("This domain has expired"), t("It may still be possible to restore it. Contact support as soon as you can."),
                if (onSupport != null) t("Contact support") else null, onLink = { onSupport?.invoke() },
            )
            Registration(view)
        }
        DomainPhase.Transfer -> Panel {
            H2(t("Transfer in progress"))
            Sub(t("The current registrar has up to 5 days to release this domain. Your site keeps working."), Modifier.padding(top = 4.dp, bottom = 16.dp))
            LoadingBar(Modifier.fillMaxWidth())
        }
        DomainPhase.Closed -> Registration(view)
    }
}

@Composable
private fun Renewal(view: DomainView, onRenewal: (Boolean) -> Unit) = Rows({
    val day = view.expires?.let(formats::day)
    Item(
        t("Automatic renewal"),
        when {
            !view.autoRenew -> t("Off")
            day == null -> t("From your account credit")
            else -> t(if (view.renewsSoon) "From your account credit, before {0}" else "From your account credit, on {0}", day)
        },
        end = if (view.switch == RenewalSwitch.Hidden) null else ({ Switch(view.autoRenew, t("Automatic renewal"), view.switch == RenewalSwitch.Shown, onRenewal) }),
    )
})

@Composable
private fun Registration(view: DomainView) {
    if (view.loading) return RegistrationSkeleton()
    val facts = listOfNotNull(
        view.registered?.let { t("Registered") to formats.fullDay(it) },
        view.expires?.let { t("Expires") to formats.fullDay(it) },
        view.transferLock?.let { t("Transfer lock") to t(if (it) "On" else "Off") },
        view.privacy?.let { t("WHOIS privacy") to t(if (it) "On" else "Off") },
    )
    if (facts.isNotEmpty()) Panel {
        H2(t("Registration"))
        Spacer(Modifier.height(12.dp))
        Facts(facts)
    }
}

@Composable
private fun RegistrationSkeleton() = Panel {
    Skeleton(Modifier.padding(top = 3.dp, bottom = 15.dp).size(92.dp, 16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                repeat(2) {
                    Column(Modifier.weight(1f).height(38.dp).padding(top = 2.dp)) {
                        Skeleton(Modifier.fillMaxWidth(.44f).height(11.dp))
                        Spacer(Modifier.height(9.dp))
                        Skeleton(Modifier.fillMaxWidth(.78f).height(14.dp))
                    }
                }
            }
        }
    }
}

/** Before anything is known of the domain. */
@Composable
fun DomainSkeletonScreen() = Page(top = { TopBar() }, tab = Tab.Services, padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Skeleton(Modifier.size(56.dp), RoundedCornerShape(16.dp))
        Column(Modifier.weight(1f)) {
            Skeleton(Modifier.fillMaxWidth(.56f).height(18.dp))
            Spacer(Modifier.height(12.dp))
            Skeleton(Modifier.fillMaxWidth(.44f).height(12.dp))
        }
    }
    Rows({ SkeletonPadded(.4f, .56f) })
    RegistrationSkeleton()
    Rows({ SkeletonPadded(.4f, .56f) }, { SkeletonPadded(.34f, .6f) })
}

@Composable
private fun SkeletonPadded(first: Float, second: Float) = Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second, end = false, icon = false) }

@Composable
private fun DomainHead(name: String, state: ServiceState) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(kh.l1), Alignment.Center) { Icon(Carbon.Earth, 28.dp, kh.t2) }
    Column(Modifier.weight(1f)) {
        Txt(name, size = 18, line = 24, weight = 600, maxLines = 1)
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Status(state)
            Small(t("Domain name"))
        }
    }
}

/** Thin line at the top of a page: no network, or a limited access. */
@Composable
internal fun InfoLine(icon: ImageVector, text: String, vertical: Int = 12, soft: Boolean = true) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(kh.l1).padding(horizontal = 14.dp, vertical = vertical.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Icon(icon, 18.dp, kh.t2)
    Txt(text, Modifier.weight(1f), 13, 18, color = if (soft) kh.t2 else kh.t1)
}

@Composable
internal fun OfflineLine(text: String) = InfoLine(Carbon.WifiOff, text, vertical = 10, soft = false)

/** Asked before the credit may be used. */
@Composable
fun BoxScope.TurnOnRenewal(name: String, busy: Boolean = false, onClose: () -> Unit = {}, onConfirm: () -> Unit = {}) = Modal(
    t("Turn on automatic renewal?"),
    listOf(ModalButton(t("Cancel"), Kind.Outline, enabled = !busy, onClick = onClose), ModalButton(t("Turn on"), busy = busy, onClick = onConfirm)),
    onClose, closable = !busy,
) { ModalText(t("{0} renews from your account credit before it expires. You can turn this off at any time.", name)) }

/** An action was touched without a network. */
@Composable
internal fun BoxScope.OfflineModal(onClose: () -> Unit, onRetry: () -> Unit) = Modal(
    t("You are offline"),
    listOf(ModalButton(t("Close"), Kind.Outline, onClick = onClose), ModalButton(t("Try again"), onClick = onRetry)),
    onClose,
) { ModalText(t("This action needs a connection. Nothing was sent.")) }
