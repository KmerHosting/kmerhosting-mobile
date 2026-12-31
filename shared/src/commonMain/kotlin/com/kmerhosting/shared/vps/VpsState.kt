package com.kmerhosting.shared.vps

import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.account.Tone

/** What the page of a server shows. The first rule that matches wins: billing decides before power. */
enum class VpsState(val shown: ServiceState) {
    Deploying(ServiceState("Deploying", Tone.Info, StatusGroup.Active)),
    CreationFailed(ServiceState("Failed", Tone.Error, StatusGroup.Attention)),
    /** Free VPS stopped because nobody used it for 7 days. Its owner can start it again. */
    Inactive(ServiceState("Stopped", Tone.Off, StatusGroup.Stopped)),
    Suspended(ServiceState("Suspended", Tone.Error, StatusGroup.Attention)),
    Cancelled(ServiceState("Cancelled", Tone.Off, StatusGroup.Ended)),
    /** A restore, a reinstall or a change of plan is running on an existing server. */
    Changing(ServiceState("Deploying", Tone.Info, StatusGroup.Active)),
    Running(ServiceState("Running", Tone.Ok, StatusGroup.Active)),
    Stopped(ServiceState("Stopped", Tone.Off, StatusGroup.Stopped)),
    Frozen(ServiceState("Frozen", Tone.Info, StatusGroup.Stopped)),
    Failed(ServiceState("Failed", Tone.Error, StatusGroup.Attention)),
    /** A word the app does not know yet: shown neutral, the server decides what is possible. */
    Other(ServiceState("Pending", Tone.Info, StatusGroup.Active));

    companion object {
        fun of(vps: VpsDetail): VpsState = when {
            vps.order == "paid" || vps.order == "provisioning" -> Deploying
            vps.status == "failed" && (vps.order == "failed" || vps.order == "refunded") -> CreationFailed
            vps.free && vps.billing == "suspended" -> Inactive
            vps.billing == "suspended" -> Suspended
            vps.billing == "cancelled" || vps.billing == "expired" -> Cancelled
            vps.status == "deploying" -> Changing
            vps.status == "running" -> Running
            vps.status == "stopped" -> Stopped
            vps.status == "frozen" -> Frozen
            vps.status == "suspended" -> Suspended
            vps.status == "failed" -> Failed
            else -> Other
        }
    }
}

/** Sentences above the actions, on top of the state. */
enum class VpsNotice { Overdue, Cancelling, TrafficReached, DiskFull }

/** The disk is worth a warning from here on, in percent. */
const val DISK_WARNING = 80

fun VpsDetail.state(): VpsState = VpsState.of(this)

/** Used part of the disk, 0 to 100, or null when it is unknown. */
fun VpsDetail.diskPercent(sample: VpsSample?): Int? {
    val used = sample?.diskUsed ?: return null
    val limit = diskGb?.takeIf { it > 0 }?.let { it * GIB } ?: sample.diskTotal?.takeIf { it > 0 } ?: return null
    return (used * 100.0 / limit).toInt().coerceIn(0, 100)
}

fun VpsDetail.notices(sample: VpsSample?): List<VpsNotice> {
    if (state() in setOf(VpsState.Deploying, VpsState.CreationFailed, VpsState.Inactive, VpsState.Suspended, VpsState.Cancelled)) return emptyList()
    return buildList {
        if (billing == "past_due") add(VpsNotice.Overdue)
        if (billing == "cancellation_scheduled") add(VpsNotice.Cancelling)
        if (trafficBlocked) add(VpsNotice.TrafficReached)
        if ((diskPercent(sample) ?: 0) >= DISK_WARNING) add(VpsNotice.DiskFull)
    }
}

/** What the server accepts in its present state. */
fun VpsDetail.can(action: PowerAction): Boolean {
    accepted?.let { return action in it }
    return when (state()) {
        VpsState.Running -> action != PowerAction.Start
        VpsState.Stopped -> action == PowerAction.Start
        VpsState.Frozen -> action == PowerAction.Start || action == PowerAction.Stop
        else -> false
    }
}

/** Terminal, password and new snapshots need a server that runs or may run. */
val VpsDetail.usable: Boolean get() = state() in setOf(VpsState.Running, VpsState.Stopped, VpsState.Frozen, VpsState.Failed, VpsState.Other)

const val GIB = 1_073_741_824L
