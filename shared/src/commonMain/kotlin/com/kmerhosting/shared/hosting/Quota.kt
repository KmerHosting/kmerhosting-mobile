package com.kmerhosting.shared.hosting

import kotlin.math.floor
import kotlinx.serialization.Serializable

/** Warnings start at 80 % (color) and 90 % (sentence). */
enum class Level { Normal, High, Full }

/** Used part of a limit. Null [used]: not measured, never zero. Null [limit]: no limit, or an unknown one. */
@Serializable
data class Quota(val used: Double? = null, val limit: Double? = null) {
    /** 0 to 1, or null when there is nothing to compare. */
    val part: Double? get() = if (used == null || limit == null || limit <= 0) null else (used / limit).coerceIn(0.0, 1.0)

    /** Rounded down: 100 is only said when it is really full. */
    val percent: Int? get() = part?.let { floor(it * 100 + 1e-9).toInt() }

    val level: Level get() = when {
        (percent ?: 0) >= 90 -> Level.Full
        (percent ?: 0) >= 80 -> Level.High
        else -> Level.Normal
    }
}
