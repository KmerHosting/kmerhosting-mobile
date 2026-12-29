package com.kmerhosting.app.ui.hosting

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.hosting.Level
import com.kmerhosting.shared.hosting.Quota
import kotlin.math.roundToInt

private val units = listOf("{0} KB", "{0} MB", "{0} GB", "{0} TB")

private fun digits(value: Double) = formats.number(value, if (value < 10) 1 else 0)

/** Largest unit in which the size is at least one. */
private fun unitOf(bytes: Double): Int {
    var unit = 0
    while (unit < units.lastIndex && bytes / scale(unit) >= 1024) unit++
    return unit
}

private fun scale(unit: Int): Double {
    var value = 1024.0
    repeat(unit) { value *= 1024 }
    return value
}

private fun size(bytes: Double): String = unitOf(bytes).let { t(units[it], digits(bytes / scale(it))) }

/** "3.2 of 10 GB". Without a limit "3.2 GB", without a measure "10 GB", without both null. */
fun sizeText(quota: Quota): String? {
    val used = quota.used
    val limit = quota.limit
    if (used == null) return limit?.let(::size)
    if (limit == null) return size(used)
    val unit = unitOf(limit)
    val inUnit = used / scale(unit)
    // A small use keeps its own unit: "5 MB of 10 GB" and not "0 of 10 GB".
    val short = used == 0.0 || inUnit >= .1
    return t("{0} of {1}", if (short) digits(inUnit) else size(used), size(limit))
}

/** "6 of 25", or "6" without a limit. */
fun countText(quota: Quota): String? {
    val used = quota.used?.roundToInt() ?: return null
    val limit = quota.limit?.roundToInt() ?: return used.toString()
    return t("{0} of {1}", used, limit)
}

/** Yellow from 80 %. */
@Composable
fun meterColor(quota: Quota): Color = if (quota.level == Level.Normal) kh.link else kh.warn

/** "5 min ago", then the hour, then the day. */
fun agoText(at: Long, now: Long): String {
    val minutes = (now - at) / 60_000
    return when {
        minutes < 1 -> t("Now")
        minutes < 60 -> t("{0} min ago", minutes)
        formats.isToday(at) -> formats.time(at)
        else -> formats.day(at)
    }
}
