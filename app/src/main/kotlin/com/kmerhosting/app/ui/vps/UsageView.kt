package com.kmerhosting.app.ui.vps

import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.shared.vps.UsageRange
import com.kmerhosting.shared.vps.VpsSample

/** Point of a chart: both from 0 to 1, from the start of the period and from the bottom. */
class Point(val x: Float, val y: Float)

/** Lines of a chart. A line is cut in parts where the server was stopped. */
class UsageView(
    val cpu: List<List<Point>>, val memory: List<List<Point>>, val download: List<List<Point>>, val upload: List<List<Point>>,
    val cpuNow: String, val memoryNow: String, val downloadNow: String, val uploadNow: String,
    val uptime: String, val processes: String,
    /** Five moments under each chart. */
    val moments: List<String>,
)

private const val UNKNOWN = "-"
private const val MINUTE = 60_000L

/** Null when there is nothing to draw yet. */
fun usageView(samples: List<VpsSample>, range: UsageRange, now: Long): UsageView? {
    val length = when (range) { UsageRange.Hour -> 60; UsageRange.SixHours -> 360; UsageRange.Day -> 1_440 } * MINUTE
    val timed = samples.mapNotNull { sample -> formats.millis(sample.at)?.let { it to sample } }.filter { it.first > now - length }
    val last = timed.lastOrNull()?.second ?: return null
    fun line(top: Double, value: (VpsSample) -> Double?): List<List<Point>> {
        val parts = mutableListOf<MutableList<Point>>()
        var before = Long.MIN_VALUE
        for ((at, sample) in timed) {
            val y = value(sample) ?: continue
            if (parts.isEmpty() || at - before > 10 * MINUTE) parts += mutableListOf<Point>()
            parts.last() += Point(((at - now + length).toFloat() / length).coerceIn(0f, 1f), (y / top).toFloat().coerceIn(0f, 1f))
            before = at
        }
        return parts
    }
    // The highest speed of the period stays under the first line of the chart.
    val fastest = timed.maxOf { (_, s) -> maxOf(s.download ?: 0.0, s.upload ?: 0.0) }.coerceAtLeast(1_024.0) * 1.25
    return UsageView(
        line(100.0) { it.cpu }, line(100.0) { it.memory }, line(fastest) { it.download }, line(fastest) { it.upload },
        percent(last.cpu), percent(last.memory), speed(last.download), speed(last.upload),
        last.uptimeSeconds?.let(::uptime) ?: UNKNOWN, last.processes?.let { formats.number(it.toDouble(), 0) } ?: UNKNOWN,
        List(5) { if (it == 4) t("Now") else moment(now - length + length * it / 4, range) },
    )
}

/** "10 AM" over a day, "9:39 AM" over less. */
private fun moment(at: Long, range: UsageRange): String {
    if (range != UsageRange.Day) return formats.time(at)
    val hour = formats.time((at + 30 * MINUTE) / (60 * MINUTE) * (60 * MINUTE))
    // Only where the hour alone still reads as a time.
    return if (hour.any { it.isLetter() }) hour.replace(":00", "") else hour
}

private fun percent(value: Double?): String = value?.let { t("{0}%", formats.number(it, 0)) } ?: UNKNOWN

private fun speed(bytes: Double?): String = when {
    bytes == null -> UNKNOWN
    bytes >= 1_000 * 1_024 -> t("{0} MB/s", formats.number(bytes / 1_048_576))
    else -> t("{0} KB/s", formats.number(bytes / 1_024, if (bytes < 10 * 1_024) 1 else 0))
}
