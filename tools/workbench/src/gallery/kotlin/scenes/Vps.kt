package scenes

import NOW
import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.*
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.vps.*
import com.kmerhosting.shared.vps.*

private const val GIB = 1_073_741_824.0

internal val douala = VpsDetail(
    hostname = "vps-douala-01", plan = "Tiny 4G", status = "running", vcpu = 2, ramMb = 4096, diskGb = 50, trafficTb = 5.0,
    os = "Ubuntu 24.04 LTS", country = "FR", continent = "EU", sshHost = "203.0.113.24", sshPort = 22041, extraPorts = VpsPorts(30120, 30134, 15),
    snapshots = listOf(VpsSnapshot("before-nginx-update", "2026-12-27T17:40:00Z"), VpsSnapshot("clean-install", "2026-10-11T13:05:00Z")), snapshotLimit = 3,
    autoRenew = true, renewsAt = "2027-01-11T05:00:00Z", createdAt = "2026-10-11T09:00:00Z",
    traffic = VpsTraffic(430_000_000_000, 5_000_000_000_000, "2027-01-11T05:00:00Z"),
    events = listOf(VpsEvent("9", "Instance restart completed", "2026-12-29T08:12:00Z")),
)
private val measure = VpsSample(
    "2026-12-29T09:23:00Z", 12.0, (2.2 * GIB).toLong(), (4 * GIB).toLong(), (18 * GIB).toLong(), (50 * GIB).toLong(), uptimeSeconds = 21 * 86_400L + 4 * 3_600,
)

private fun view(vps: VpsDetail = douala, sample: VpsSample? = measure, work: VpsWork? = null, offline: Boolean = false, rights: VpsRights = VpsRights()) =
    VpsView(vps, sample, 1_798_534_680_000L, NOW, offline, work, rights)

@Composable
internal fun Server(view: VpsView? = view(), over: @Composable BoxScope.() -> Unit = {}) = VpsOverviewScreen(view, over = over)

@Composable
internal fun BoxScope.Said(mood: Mood, text: String, action: String? = null) = Toast(ToastMessage(mood, text, action), 102.dp)

private val kvm = VpsDetail(
    kind = VpsKind.Kvm, hostname = "kvm-paris-02", status = "running", vcpu = 4, ramMb = 8192, diskGb = 100, os = "Debian 13", region = "France",
    ipv4 = "198.51.100.17", ipv6 = "2001:db8:41::17", snapshots = listOf(VpsSnapshot("a", "2026-12-12T10:00:00Z", "a")), autoRenew = true, renewsAt = "2027-01-22T05:00:00Z",
    accepted = setOf(PowerAction.Restart, PowerAction.Stop),
)

private fun event(id: String, message: String, at: String, member: String? = null) = VpsEvent(id, message, at, memberEmail = member)

fun vpsScenes() = listOf(
    Scene("5.1") { Server() },
    Scene("5.2") { Server(null) },
    Scene("5.3") {
        Page({ TopBar { IconButton(Carbon.OverflowMenuVertical, "") {} } }, Tab.Services, PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            LxcConnection(douala, VpsActions())
            VpsLinks(view(), VpsActions())
            LxcServer(view())
        }
    },
    Scene("5.4") { Server { VpsMenu(view(), VpsActions()) {} } },
    Scene("5.5") { Server { VpsConfirm(PowerAction.Restart, "vps-douala-01", {}) {} } },
    Scene("5.6") { Server { VpsConfirm(PowerAction.Stop, "vps-douala-01", {}) {} } },
    Scene("5.7") { Server(view(work = VpsWork.Power(PowerAction.Restart))) { Said(Mood.Busy, "Restarting vps-douala-01…") } },
    Scene("5.8") { Server { Said(Mood.Ok, "vps-douala-01 restarted.") } },
    Scene("5.9") { Server { Said(Mood.Error, "The server could not restart.", "Try again") } },
    Scene("5.10") { Server(view(douala.copy(status = "stopped"))) },
    Scene("5.11") { Server(view(douala.copy(status = "frozen"))) },
    Scene("5.12") { Server(view(douala.copy(hostname = "shop-prod", order = "provisioning", status = "deploying"), null)) },
    Scene("5.13") {
        Server(view(VpsDetail(hostname = "test-node", plan = "Tiny 1G", status = "failed", order = "refunded", refunded = true, events = listOf(event("1", "x", "2026-12-29T09:12:00Z"))), null))
    },
    Scene("5.14") { Server(view(douala.copy(billing = "past_due", renewsAt = "2027-01-04T05:00:00Z", graceEndsAt = "2027-01-09T05:00:00Z"))) },
    Scene("5.15") {
        Server(view(douala.copy(billing = "suspended", status = "stopped", renewsAt = "2027-01-04T05:00:00Z", deleteAt = "2027-01-16T05:00:00Z", events = listOf(event("1", "x", "2026-12-29T05:00:00Z")))))
    },
    Scene("5.16") { Server(view(douala.copy(billing = "cancellation_scheduled", cancelAt = "2027-01-11T05:00:00Z"))) },
    Scene("5.17") { Server(view(douala.copy(trafficBlocked = true, traffic = VpsTraffic(5_000_000_000_000, 5_000_000_000_000, "2027-01-11T05:00:00Z")))) },
    Scene("5.18") { Server(view(sample = measure.copy(diskUsed = (46 * GIB).toLong()))) },
    Scene("5.19") {
        Server(view(VpsDetail(hostname = "learn-linux", plan = "Free VPS", free = true, status = "stopped", billing = "suspended", os = "Debian 12", diskGb = 3, trafficTb = .003, suspendedAt = "2026-12-20T05:00:00Z", deleteAt = "2027-01-19T05:00:00Z", lastUsedAt = "2026-11-20T10:00:00Z"), null))
    },
    Scene("5.20") { Server(view(kvm, null)) },
    Scene("5.40") {
        VpsHistoryScreen(
            VpsHistoryView(
                VpsHistory.of(
                    listOf(
                        event("9", "Instance restart completed", "2026-12-29T08:12:00Z"), event("8", "Root password changed from customer portal", "2026-12-29T08:05:00Z"),
                        event("7", "Snapshot created", "2026-12-27T17:40:00Z"), event("6", "Instance stop failed", "2026-12-27T17:31:10Z"),
                        event("5", "Studio Mballa (team member): server stop", "2026-12-27T17:31:00Z", "Studio Mballa"), event("4", "Server renewed from account credit", "2026-12-11T05:00:00Z"),
                    ),
                ),
            ),
        )
    },
    Scene("5.41") { VpsBillingScreen(view(), documents = 3) },
    Scene("5.42") { Server(view(rights = VpsRights(false, false, false, false, false, false))) },
    Scene("5.43") { Server(view(offline = true)) },
    // Not on the boards: what turning the renewal off means, a long language, and right to left.
    Scene("5.41-off") { VpsBillingScreen(view()) { VpsRenewalConfirm(douala, false, {}) {} } },
    Scene("5.1-de", "de", fontScale = 1.5f) { Server(view(douala.copy(billing = "cancellation_scheduled", cancelAt = "2027-01-11T05:00:00Z"))) },
    Scene("5.1-ar", "ar") { Server() },
)
