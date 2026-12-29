package com.kmerhosting.shared.vps

import kotlinx.serialization.Serializable

@Serializable
enum class VpsKind { Lxc, Kvm }

/** Everything known about one server, LXC or KVM. A null value is unknown, never zero. Times are ISO 8601. */
@Serializable
data class VpsDetail(
    val kind: VpsKind = VpsKind.Lxc,
    val hostname: String = "",
    val plan: String = "",
    val free: Boolean = false,
    /** running, stopped, frozen, deploying, failed, suspended; other words on KVM. */
    val status: String = "",
    /** active, past_due, suspended, cancellation_scheduled, cancelled. */
    val billing: String = "active",
    /** pending_payment, paid, provisioning, active, failed, refunded, cancelled. */
    val order: String = "active",
    /** The creation failed and its charge went back to the account credit. */
    val refunded: Boolean = false,
    val trafficBlocked: Boolean = false,

    val vcpu: Int? = null,
    val ramMb: Long? = null,
    /** With the storage add-ons. */
    val diskGb: Long? = null,
    val trafficTb: Double? = null,
    val os: String? = null,
    /** Two letters: "FR". */
    val country: String? = null,
    /** Two letters: "EU". */
    val continent: String? = null,
    /** Name of the place when the country is unknown. */
    val region: String? = null,

    /** LXC: public IPv4 shared by several servers, reached through [sshPort]. */
    val sshHost: String? = null,
    val sshPort: Int? = null,
    val extraPorts: VpsPorts? = null,
    /** KVM: addresses of this server alone. */
    val ipv4: String? = null,
    val ipv6: String? = null,
    val user: String = "root",

    /** Newest first. Null when the list could not be read. */
    val snapshots: List<VpsSnapshot>? = null,
    /** How many the plan allows; null on KVM. */
    val snapshotLimit: Int? = null,

    val autoRenew: Boolean = false,
    /** Automatic renewal can be changed. */
    val canChangeRenewal: Boolean = true,
    val months: Int = 1,
    val renewsAt: String? = null,
    val createdAt: String? = null,
    val lastUsedAt: String? = null,
    val graceEndsAt: String? = null,
    val suspendedAt: String? = null,
    val cancelAt: String? = null,
    val deleteAt: String? = null,

    val traffic: VpsTraffic? = null,
    /** First page of the history, newest first. */
    val events: List<VpsEvent> = emptyList(),
    val eventsNext: String? = null,
    /** KVM: what the server accepts now. Null on LXC, where [status] decides. */
    val accepted: Set<PowerAction>? = null,
    val acceptsPassword: Boolean = true,
)

@Serializable
data class VpsPorts(val start: Int, val end: Int, val count: Int)

/** Monthly traffic, in decimal units (1 TB = 10¹² bytes). */
@Serializable
data class VpsTraffic(val usedBytes: Long, val quotaBytes: Long, val periodEnd: String? = null)

@Serializable
data class VpsSnapshot(
    val name: String,
    val createdAt: String? = null,
    /** KVM only; LXC snapshots are known by their name. */
    val id: String? = null,
    val description: String? = null,
    /** Date the snapshot is deleted by itself, when it has one. */
    val expiresAt: String? = null,
) {
    val key: String get() = id ?: name
}

data class VpsSnapshots(val items: List<VpsSnapshot>, val limit: Int?)

/** One line of the server's own history, kept as sent. [VpsHistory] turns it into words. */
@Serializable
data class VpsEvent(
    val id: String,
    val message: String,
    val createdAt: String? = null,
    val level: String = "info",
    val snapshot: String? = null,
    val domain: String? = null,
    val from: String? = null,
    val to: String? = null,
    /** Set when a team member asked for the action. */
    val memberEmail: String? = null,
    /** KVM: "user" or the name of an automatic process. */
    val source: String? = null,
    /** KVM: queued, running, succeeded, failed. */
    val outcome: String? = null,
)

data class VpsEvents(val items: List<VpsEvent>, val next: String?)

/** A measure of the server, one every five minutes. */
@Serializable
data class VpsSample(
    val at: String,
    /** 0 to 100, of all the vCPU together. */
    val cpu: Double? = null,
    val memoryUsed: Long? = null,
    val memoryTotal: Long? = null,
    val diskUsed: Long? = null,
    val diskTotal: Long? = null,
    /** Bytes per second. */
    val download: Double? = null,
    val upload: Double? = null,
    val processes: Int? = null,
    val uptimeSeconds: Long? = null,
) {
    /** 0 to 100. */
    val memory: Double? get() = if (memoryUsed != null && memoryTotal != null && memoryTotal > 0) memoryUsed * 100.0 / memoryTotal else null
}

enum class UsageRange(val key: String) { Hour("1h"), SixHours("6h"), Day("24h") }

/** [key] is the word of the LXC portal. Unfreeze is [Start] of a frozen server. */
@Serializable
enum class PowerAction(val key: String) { Start("start"), Restart("restart"), Stop("stop"), Freeze("freeze") }
