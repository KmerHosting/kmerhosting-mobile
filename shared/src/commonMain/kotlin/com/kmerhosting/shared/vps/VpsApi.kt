package com.kmerhosting.shared.vps

import com.kmerhosting.shared.net.long
import com.kmerhosting.shared.net.num
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.str
import kotlinx.serialization.json.JsonObject

/** One server, whatever its kind. Every function throws `ApiError`. */
interface VpsApi {
    val kind: VpsKind

    suspend fun detail(): VpsDetail

    /** Oldest first. Always empty on KVM, which has no measures. */
    suspend fun metrics(range: UsageRange): List<VpsSample>

    /**
     * Returns the new status when the server already knows it (LXC works on it while the call is open), or null
     * when the request was only accepted (KVM). Never cancel this call because a page closes.
     */
    suspend fun power(action: PowerAction): String?

    suspend fun changePassword(password: String)

    suspend fun snapshots(): VpsSnapshots

    /** Returns when the snapshot exists on LXC, when it is accepted on KVM. */
    suspend fun createSnapshot(name: String)

    /** Accepted only: the server then restores for a while, [VpsDetail.status] is "deploying" on LXC. */
    suspend fun restoreSnapshot(snapshot: VpsSnapshot)
    suspend fun deleteSnapshot(snapshot: VpsSnapshot)

    /** Newest first. [before]: [VpsEvents.next] of the page above. */
    suspend fun history(before: String? = null): VpsEvents

    suspend fun setAutoRenew(enabled: Boolean)

    /** Takes back a cancellation that is only scheduled. LXC only. */
    suspend fun keep()

    /** Wakes a Free VPS that fell asleep. LXC only. */
    suspend fun reactivate()

    /** Opens one terminal connection, within a minute. LXC only. */
    suspend fun terminalTicket(user: String = "root"): String
}

internal fun sampleOf(row: JsonObject): VpsSample? = VpsSample(
    at = row.str("sampledAt") ?: return null,
    cpu = row.num("cpuPercent"),
    memoryUsed = row.long("memoryUsedBytes"),
    memoryTotal = row.long("memoryTotalBytes"),
    diskUsed = row.long("diskUsedBytes"),
    diskTotal = row.long("diskTotalBytes"),
    download = row.num("networkRxBps"),
    upload = row.num("networkTxBps"),
    processes = row.int("processes"),
    uptimeSeconds = row.long("uptimeSeconds"),
)
