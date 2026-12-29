package com.kmerhosting.shared.format

/** Dates, money and sizes in the language of the app. The platform knows the languages. */
interface Formats {
    /** ISO 8601 of the server to milliseconds; null when absent or unreadable. */
    fun millis(iso: String?): Long?

    /** "Jan 4", or "Jan 4, 2028" when the year is not the current one. */
    fun day(millis: Long): String

    /** "Jan 4, 2027". */
    fun fullDay(millis: Long): String

    /** "January 4", or "January 4, 2025" in another year: heading of a day. */
    fun longDay(millis: Long): String

    /** "9:58 AM" or "09:58", as the phone is set. */
    fun time(millis: Long): String

    /** Same local day as now. */
    fun isToday(millis: Long): Boolean

    /** "$18.40", "18,40 $". One dollar is 1 000 000 micros. */
    fun money(micros: Long, signed: Boolean = false): String

    /** "1.2 GB". */
    fun size(bytes: Long): String

    /** "12.5", without useless zeros. */
    fun number(value: Double, decimals: Int = 1): String
}

fun usdToMicros(usd: Double): Long = kotlin.math.round(usd * 1_000_000).toLong()
