package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.LoadingBar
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
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.vps.PowerAction
import com.kmerhosting.shared.vps.VpsDetail
import com.kmerhosting.shared.vps.VpsKind
import com.kmerhosting.shared.vps.VpsNotice
import com.kmerhosting.shared.vps.VpsSample
import com.kmerhosting.shared.vps.VpsState
import com.kmerhosting.shared.vps.VpsWork
import com.kmerhosting.shared.vps.can
import com.kmerhosting.shared.vps.diskPercent
import com.kmerhosting.shared.vps.DISK_WARNING
import com.kmerhosting.shared.vps.notices
import com.kmerhosting.shared.vps.state

/** What the page of a server draws. [savedAt] and [now] are in milliseconds. */
data class VpsView(
    val vps: VpsDetail,
    val sample: VpsSample? = null,
    val savedAt: Long = 0,
    val now: Long = 0,
    val offline: Boolean = false,
    val work: VpsWork? = null,
    val rights: VpsRights = VpsRights(),
) {
    val state: VpsState = vps.state()

    /** Nothing can be asked to the server now. */
    val quiet: Boolean get() = offline || work != null
}

class VpsActions(
    val power: (PowerAction) -> Unit = {},
    val terminal: () -> Unit = {},
    val password: () -> Unit = {},
    val snapshots: () -> Unit = {},
    val access: () -> Unit = {},
    val usage: () -> Unit = {},
    val billing: () -> Unit = {},
    val history: () -> Unit = {},
    val support: () -> Unit = {},
    val keep: () -> Unit = {},
    val reactivate: () -> Unit = {},
    val copy: (value: String, said: String) -> Unit = { _, _ -> },
    val menu: () -> Unit = {},
    val refresh: () -> Unit = {},
)

/** Page of a server, in all its states. [view] is null until the first answer. */
@Composable
fun VpsOverviewScreen(view: VpsView?, actions: VpsActions = VpsActions(), refreshing: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) = Page(
    top = { TopBar { if (view == null || hasMenu(view)) IconButton(Carbon.OverflowMenuVertical, t("More actions"), enabled = view != null, onClick = actions.menu) } },
    tab = Tab.Services,
    padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    onRefresh = actions.refresh, refreshing = refreshing, over = over,
) {
    if (view == null) VpsSkeleton() else {
        Header(view)
        if (view.offline) VpsStrip(Carbon.WifiOff, offlineSince(view.savedAt), 10)
        if (view.rights.viewer) VpsStrip(Carbon.Locked, t("You can view this server. Ask its owner for more access."), 12, kh.t2)
        when (view.state) {
            VpsState.Deploying -> Preparing(view.vps)
            VpsState.CreationFailed -> CreationFailed(view, actions)
            VpsState.Inactive -> Inactive(view, actions)
            VpsState.Suspended, VpsState.Cancelled -> Closed(view, actions)
            else -> Usual(view, actions)
        }
    }
}

/** A server that is being created, failed or asleep has one thing to do, already on its page. */
private fun hasMenu(view: VpsView) = !view.rights.viewer && view.state !in setOf(VpsState.Deploying, VpsState.CreationFailed, VpsState.Inactive)

@Composable
private fun Header(view: VpsView) {
    val power = (view.work as? VpsWork.Power)?.let { PowerWords.of(it.action, view.state) }
    val shown = view.state.shown
    val plan = if (view.vps.kind == VpsKind.Kvm) t("KVM VPS") else if (view.vps.free) t("Free VPS") else view.vps.plan
    VpsHeader(view.vps.hostname, t(power?.doing ?: shown.word), if (power != null) kh.link else kh.of(shown.tone), plan)
}

@Composable
private fun Usual(view: VpsView, actions: VpsActions) {
    Notices(view, actions)
    Tiles(view, actions)
    if (view.vps.kind == VpsKind.Kvm) {
        KvmServer(view.vps)
        if (!view.rights.viewer) KvmConnection(view.vps, actions)
        VpsLinks(view, actions)
    } else {
        Usage(view)
        if (!view.rights.viewer) {
            LxcConnection(view.vps, actions)
            VpsLinks(view, actions)
        }
        LxcServer(view)
    }
}

@Composable
private fun Notices(view: VpsView, actions: VpsActions) {
    val vps = view.vps
    vps.notices(view.sample).forEach { notice ->
        when (notice) {
            VpsNotice.Overdue -> Note(Mood.Warn, t("Renewal overdue"), day(vps.graceEndsAt)?.let { t("There is not enough credit for this renewal. The server will be suspended on {0}.", it) })
            VpsNotice.Cancelling -> Note(
                Mood.Info, t("Cancellation is scheduled for {0}", day(vps.cancelAt) ?: day(vps.renewsAt).orEmpty()),
                // A KVM cancellation is final, and what happens to its data is not told by the server.
                if (vps.kind == VpsKind.Lxc) t("The server remains active until then. Its data is deleted seven days later.") else null,
                if (vps.kind == VpsKind.Lxc && view.rights.delete && !view.quiet) t("Keep server") else null, onLink = actions.keep,
            )
            VpsNotice.TrafficReached -> Note(Mood.Error, t("Monthly traffic quota reached"), day(vps.traffic?.periodEnd)?.let { t("Network access is limited until the next billing cycle on {0}.", it) })
            VpsNotice.DiskFull -> Note(Mood.Warn, t("Disk {0}% full", vps.diskPercent(view.sample)), t("Free some space to keep your services running."))
        }
    }
}

@Composable
private fun Tiles(view: VpsView, actions: VpsActions) {
    val vps = view.vps
    fun power(action: PowerAction) = !view.quiet && vps.can(action)
    val tiles = buildList {
        if (view.rights.manage) when (view.state) {
            VpsState.Stopped -> {
                add(VpsTile(Carbon.PlayOutline, t("Start"), power(PowerAction.Start)) { actions.power(PowerAction.Start) })
                add(VpsTile(Carbon.Restart, t("Restart"), power(PowerAction.Restart)) { actions.power(PowerAction.Restart) })
            }
            else -> {
                if (view.state == VpsState.Frozen) add(VpsTile(Carbon.PlayOutline, t("Unfreeze"), power(PowerAction.Start)) { actions.power(PowerAction.Start) })
                else add(VpsTile(Carbon.Restart, t("Restart"), power(PowerAction.Restart)) { actions.power(PowerAction.Restart) })
                add(VpsTile(Carbon.StopOutline, t("Stop"), power(PowerAction.Stop)) { actions.power(PowerAction.Stop) })
            }
        }
        if (view.rights.access) {
            if (vps.kind == VpsKind.Kvm) add(VpsTile(Carbon.Password, t("Password"), !view.quiet && vps.acceptsPassword, actions.password))
            else add(VpsTile(Carbon.Terminal, t("Terminal"), !view.quiet && view.state == VpsState.Running, actions.terminal))
        }
    }
    if (tiles.isNotEmpty()) VpsTiles(tiles)
}

@Composable
private fun Usage(view: VpsView) {
    val vps = view.vps
    val sample = view.sample
    val stopped = view.state == VpsState.Stopped
    val still = stopped || view.state == VpsState.Frozen
    val minutes = formats.millis(sample?.at)?.let { ((view.now - it) / 60_000).coerceAtLeast(1) }
    val since = when {
        view.offline -> formats.time(view.savedAt)
        view.work is VpsWork.Power -> t("Updating")
        stopped -> t("Not running")
        still -> t("Paused")
        minutes == null -> ""
        minutes < 60 -> t("{0} min ago", minutes)
        else -> formats.time(formats.millis(sample?.at) ?: view.savedAt)
    }
    val cpu = if (still) 0.0 else sample?.cpu
    val memory = if (stopped) 0L else sample?.memoryUsed
    val disk = vps.diskPercent(sample)
    val traffic = vps.traffic?.takeIf { it.quotaBytes > 0 }
    val measures = buildList {
        val cores = vps.vcpu ?: 1
        add(VpsMeasure(t("CPU"), if (cpu == null) t("{0} vCPU", cores) else t("{0}% of {1} vCPU", formats.number(cpu, 0), cores), cpu?.let { (it / 100).toFloat() }, kh.link))
        vps.ramMb?.let { limit -> add(VpsMeasure(t("RAM"), memoryUse(memory, limit), memory?.let { it / (limit * 1_048_576f) }, kh.link)) }
        vps.diskGb?.let { limit -> add(VpsMeasure(t("Storage"), diskUse(sample?.diskUsed, limit), disk?.let { it / 100f }, if ((disk ?: 0) >= DISK_WARNING) kh.warn else kh.link)) }
        if (traffic != null) add(VpsMeasure(t("Monthly traffic"), trafficUse(traffic.usedBytes, traffic.quotaBytes), traffic.usedBytes.toFloat() / traffic.quotaBytes, if (vps.trafficBlocked) kh.err else kh.link))
    }
    VpsUsagePanel(since, measures)
}

@Composable
internal fun LxcConnection(vps: VpsDetail, actions: VpsActions) {
    val rows = listOfNotNull(
        vps.sshHost?.let { Triple(t("Address"), it, t("Address copied.")) },
        vps.sshPort?.let { Triple(t("SSH port"), it.toString(), t("Port copied.")) },
    )
    if (rows.isNotEmpty()) VpsConnection(rows, actions.copy)
}

@Composable
private fun KvmConnection(vps: VpsDetail, actions: VpsActions) {
    val rows = listOfNotNull(vps.ipv4?.let { Triple("IPv4", it, t("Address copied.")) }, vps.ipv6?.let { Triple("IPv6", it, t("Address copied.")) })
    if (rows.isNotEmpty()) VpsConnection(rows, actions.copy)
}

/** Doors to the other screens of the server. */
@Composable
internal fun VpsLinks(view: VpsView, actions: VpsActions, all: Boolean = true) {
    val vps = view.vps
    val lxc = vps.kind == VpsKind.Lxc
    val links = buildList {
        add(Triple(t("Snapshots"), snapshotsLine(vps), actions.snapshots))
        if (!vps.free) add(Triple(t("Billing"), billingLine(vps), actions.billing))
        if (all && lxc) {
            val ports = vps.extraPorts?.count ?: 0
            add(Triple(t("Access and ports"), if (ports == 1) t("SSH command, 1 extra port") else if (ports > 0) t("SSH command, {0} extra ports", ports) else null, actions.access))
            add(Triple(t("Usage history"), t("CPU, memory and network"), actions.usage))
        }
        add(Triple(t("Activity"), lastEvent(vps), actions.history))
    }
    Rows(links) { (title, detail, open) -> Item(title, detail, onClick = open) { Chevron() } }
}

@Composable
internal fun LxcServer(view: VpsView) {
    val vps = view.vps
    val running = view.state == VpsState.Running
    VpsFacts(
        t("Server"),
        listOf(
            t("Operating system") to vps.os,
            t("Location") to place(vps),
            t("Uptime") to view.sample?.uptimeSeconds?.takeIf { running && it > 0 }?.let(::uptime),
            if (view.rights.viewer) t("Plan") to vps.plan else t("Created") to fullDay(vps.createdAt),
        ),
    )
}

@Composable
private fun KvmServer(vps: VpsDetail) = VpsFacts(
    t("Server"),
    listOf(
        t("CPU") to vps.vcpu?.let { t("{0} vCPU", it) }, t("Memory") to vps.ramMb?.let(::memory),
        t("Storage") to vps.diskGb?.let { t("{0} GB", it) }, t("Location") to place(vps),
        t("Operating system") to vps.os, t("Privileged user") to vps.user,
    ),
)

@Composable
private fun Preparing(vps: VpsDetail) {
    Panel {
        H2(t("Your server is being prepared"))
        Sub(t("It is usually ready in 2 to 4 minutes. We will send you a notification."), Modifier.padding(top = 4.dp))
        LoadingBar(Modifier.padding(top = 16.dp).fillMaxWidth())
    }
    VpsFacts(
        t("Server"),
        listOf(
            t("Plan") to vps.plan, t("Operating system") to vps.os,
            t("CPU") to vps.vcpu?.let { t("{0} vCPU", it) }, t("RAM") to vps.ramMb?.let(::memory),
            t("Storage") to vps.diskGb?.let { t("{0} GB", it) }, t("Location") to place(vps),
        ),
    )
}

@Composable
private fun CreationFailed(view: VpsView, actions: VpsActions) {
    Note(Mood.Error, t("The server could not be created"), if (view.vps.refunded) t("The charge was returned to your account credit.") else null)
    KhButton(t("Contact support"), Modifier.fillMaxWidth(), onClick = actions.support)
    Rows({ Item(t("Activity"), lastEvent(view.vps), onClick = actions.history) { Chevron() } })
}

@Composable
private fun Inactive(view: VpsView, actions: VpsActions) {
    val vps = view.vps
    val since = day(vps.suspendedAt)
    Note(Mood.Info, if (since == null) t("Stopped") else t("Stopped since {0}", since), day(vps.deleteAt)?.let { t("It was not used for 7 days. Its data is kept until {0}. You can start it again at any time, free of charge.", it) })
    if (view.rights.owner) KhButton(t("Start"), Modifier.fillMaxWidth(), enabled = !view.offline, busy = view.work is VpsWork.Reactivate, onClick = actions.reactivate)
    VpsFacts(
        t("Server"),
        listOf(
            t("Operating system") to vps.os, t("Last used") to fullDay(vps.lastUsedAt),
            t("Storage") to vps.diskGb?.let { t("{0} GB", it) }, t("Monthly traffic") to vps.trafficTb?.let(::trafficLimit),
        ),
    )
}

/** Suspended for a missing payment, or cancelled: only the dates and the support are left. */
@Composable
private fun Closed(view: VpsView, actions: VpsActions) {
    val vps = view.vps
    val kept = day(vps.deleteAt)
    if (view.state == VpsState.Suspended) Note(Mood.Error, t("Server suspended"), kept?.let { t("The renewal was not paid. Your data is kept until {0}, then deleted.", it) }, t("Contact support"), onLink = actions.support)
    else Note(Mood.Info, t("This service is cancelled"), kept?.let { t("Its data is kept until {0}.", it) }, t("Contact support"), onLink = actions.support)
    Tiles(view, actions)
    if (!view.rights.viewer) VpsLinks(view, actions, all = false)
}

/** Same shapes and sizes as the page of a running server. */
@Composable
private fun VpsSkeleton() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Skeleton(Modifier.size(56.dp), RoundedCornerShape(16.dp))
        Column(Modifier.weight(1f)) {
            Skeleton(Modifier.fillMaxWidth(.56f).height(18.dp))
            Spacer(Modifier.height(12.dp))
            Skeleton(Modifier.fillMaxWidth(.44f).height(12.dp))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) {
            Panel(Modifier.weight(1f).height(76.dp), PaddingValues(0.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Skeleton(Modifier.size(22.dp))
                    Skeleton(Modifier.size(52.dp, 12.dp))
                }
            }
        }
    }
    Panel {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).height(22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Skeleton(Modifier.size(72.dp, 16.dp))
            Skeleton(Modifier.size(56.dp, 11.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { repeat(2) { SkeletonMeasure() } } }
        }
    }
    Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
        Skeleton(Modifier.padding(top = 3.dp, bottom = 6.dp).size(92.dp, 16.dp))
        repeat(2) {
            Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Skeleton(Modifier.size(64.dp, 12.dp))
                Skeleton(Modifier.size(128.dp, 14.dp))
            }
        }
    }
    Rows(listOf(.40f to .56f, .34f to .60f)) { (first, second) -> Row(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second, end = false, icon = false) } }
}

@Composable
private fun RowScope.SkeletonMeasure() = Column(Modifier.weight(1f).height(48.dp)) {
    Skeleton(Modifier.padding(top = 2.dp).fillMaxWidth(.44f).height(11.dp))
    Skeleton(Modifier.padding(top = 9.dp).fillMaxWidth(.78f).height(14.dp))
    Skeleton(Modifier.padding(top = 11.dp).fillMaxWidth().height(4.dp))
}
