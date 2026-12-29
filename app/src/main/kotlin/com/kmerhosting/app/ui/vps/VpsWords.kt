package com.kmerhosting.app.ui.vps

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.common.tooManyText
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.GIB
import com.kmerhosting.shared.vps.PowerAction
import com.kmerhosting.shared.vps.VpsDetail
import com.kmerhosting.shared.vps.VpsState
import com.kmerhosting.shared.vps.state

// Sizes. Memory and disk count by 1024, monthly traffic by 1000.

private const val MIB = 1_048_576L
private const val MB = 1_000_000L
private const val GB = 1_000_000_000L
private const val TB = 1_000_000_000_000L

private fun short(value: Double) = formats.number(value, if (value < 10) 1 else 0)

/** "4 GB", or "512 MB" for the smallest servers. */
internal fun memory(mb: Long): String = if (mb >= 1024) t("{0} GB", formats.number(mb / 1024.0)) else t("{0} MB", mb)

/** "2.2 of 4 GB". */
internal fun memoryUse(used: Long?, limitMb: Long): String = when {
    used == null -> memory(limitMb)
    limitMb >= 1024 -> t("{0} of {1}", short(used.toDouble() / GIB), memory(limitMb))
    else -> t("{0} of {1}", formats.number(used.toDouble() / MIB, 0), memory(limitMb))
}

internal fun diskUse(used: Long?, limitGb: Long): String =
    if (used == null) t("{0} GB", limitGb) else t("{0} of {1}", short(used.toDouble() / GIB), t("{0} GB", limitGb))

/** "430 GB of 5 TB", "5 of 5 TB". */
internal fun trafficUse(used: Long, quota: Long): String {
    fun unit(bytes: Long) = if (bytes >= TB) TB else if (bytes >= GB || bytes == 0L) GB else MB
    fun shown(bytes: Long, unit: Long): String {
        val number = short(bytes.toDouble() / unit)
        return when (unit) { TB -> t("{0} TB", number); GB -> t("{0} GB", number); else -> t("{0} MB", number) }
    }
    val limit = unit(quota)
    if (used == 0L || unit(used) == limit) return t("{0} of {1}", short(used.toDouble() / limit), shown(quota, limit))
    return t("{0} of {1}", shown(used, unit(used)), shown(quota, limit))
}

internal fun trafficLimit(tb: Double): String = if (tb >= 1) t("{0} TB", formats.number(tb)) else t("{0} GB", formats.number(tb * 1000))

/** "21 days 4 h". */
internal fun uptime(seconds: Long): String {
    val days = (seconds / 86_400).toInt()
    val hours = (seconds % 86_400 / 3_600).toInt()
    return when {
        days == 1 -> t("1 day {0} h", hours)
        days > 1 -> t("{0} days {1} h", days, hours)
        hours > 0 -> tn(hours, "1 hour", "{0} hours")
        else -> t("{0} min", seconds / 60)
    }
}

private val continents = mapOf("AF" to "Africa", "AS" to "Asia", "EU" to "Europe", "NA" to "North America", "SA" to "South America", "OC" to "Oceania")

/** "France, Europe". */
@Composable
internal fun place(vps: VpsDetail): String? {
    val country = vps.country?.takeIf { it.length == 2 }?.uppercase() ?: return vps.region?.takeIf { it.isNotBlank() }?.let { t(it) }
    val continent = continents[vps.continent?.uppercase()]
    if (country == "FR") return t(if (continent != null) "France, Europe" else "France")
    val name = LocalPlatform.current.countryName(country)
    return if (continent == null) name else t("{0}, {1}", name, t(continent))
}

// Dates.

internal fun day(iso: String?): String? = formats.millis(iso)?.let(formats::day)
internal fun fullDay(iso: String?): String? = formats.millis(iso)?.let(formats::fullDay)

/** "Offline. Last updated today at 9:58 AM." */
internal fun offlineSince(savedAt: Long): String =
    if (formats.isToday(savedAt)) t("Offline. Last updated today at {0}.", formats.time(savedAt))
    else t("Offline. Last updated on {0}.", t("{0}, {1}", formats.day(savedAt), formats.time(savedAt)))

/** Second line of "Activity". */
internal fun lastEvent(vps: VpsDetail): String? {
    val at = formats.millis(vps.events.firstOrNull()?.createdAt) ?: return null
    if (!formats.isToday(at)) return t("{0}, {1}", formats.day(at), formats.time(at))
    val sentence = when (vps.state()) {
        VpsState.CreationFailed -> "Failed today at {0}"
        VpsState.Suspended -> "Suspended today at {0}"
        else -> "Last action today at {0}"
    }
    return t(sentence, formats.time(at))
}

internal fun billingLine(vps: VpsDetail): String? {
    val renews = day(vps.renewsAt)
    return when {
        vps.billing == "cancellation_scheduled" -> (day(vps.cancelAt) ?: renews)?.let { t("Ends on {0}", it) }
        vps.billing == "past_due" || vps.billing == "suspended" -> renews?.let { t("Was due on {0}", it) }
        renews == null -> null
        vps.autoRenew -> t("Renews automatically on {0}", renews)
        else -> t("Ends on {0}", renews)
    }
}

internal fun snapshotsLine(vps: VpsDetail): String? {
    val list = vps.snapshots ?: return null
    val last = day(list.firstOrNull()?.createdAt)
    val limit = vps.snapshotLimit ?: return if (last == null) list.size.toString() else t("{0}, created on {1}", list.size, last)
    val kept = day(vps.deleteAt).takeIf { vps.state() == VpsState.Suspended || vps.state() == VpsState.Cancelled }
    return when {
        kept != null -> t("{0} of {1}, kept until {2}", list.size, limit, kept)
        last != null -> t("{0} of {1}, last on {2}", list.size, limit, last)
        else -> t("{0} of {1}", list.size, limit)
    }
}

// Actions on the power.

/** Starting a frozen server is another word for the customer. */
internal enum class PowerWords(val doing: String, val doingNamed: String, val done: String, val failed: String) {
    Start("Starting…", "Starting {0}…", "{0} started.", "The server could not start."),
    Restart("Restarting…", "Restarting {0}…", "{0} restarted.", "The server could not restart."),
    Stop("Stopping…", "Stopping {0}…", "{0} stopped.", "The server could not stop."),
    Freeze("Freezing…", "Freezing {0}…", "{0} frozen.", "The server could not freeze."),
    Unfreeze("Unfreezing…", "Unfreezing {0}…", "{0} unfrozen.", "The server could not unfreeze.");

    companion object {
        fun of(action: PowerAction, state: VpsState?) = when (action) {
            PowerAction.Start -> if (state == VpsState.Frozen) Unfreeze else Start
            PowerAction.Restart -> Restart
            PowerAction.Stop -> Stop
            PowerAction.Freeze -> Freeze
        }
    }
}

/** One sentence for a refusal. The real state is already on the page. */
internal fun refusal(error: ApiError): String = when {
    error.offline -> t("You are offline")
    error.tooMany -> tooManyText(error)
    error.forbidden || error.status == 403 -> t("Access denied")
    error.code == "renewal_deadline_passed" -> t("The renewal of this period can no longer be changed.")
    else -> t("Something went wrong")
}
