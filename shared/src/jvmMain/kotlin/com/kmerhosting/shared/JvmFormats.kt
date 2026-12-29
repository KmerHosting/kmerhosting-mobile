package com.kmerhosting.shared

import com.kmerhosting.shared.format.Formats
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

/** [pattern] turns a skeleton ("MMMd") into the pattern of the locale; Android knows them all. */
class JvmFormats(
    private val locale: Locale,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val use24Hours: Boolean = false,
    private val now: () -> Long = System::currentTimeMillis,
    private val pattern: (Locale, String) -> String,
) : Formats {
    // Same digits as the dates and the addresses, in every language. From right to left, amounts are written "$18.40".
    private val numbers: Locale = if (locale.language in setOf("ar", "fa", "ur")) Locale.ENGLISH
    else Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build()

    private fun local(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone)
    private fun show(millis: Long, skeleton: String) = DateTimeFormatter.ofPattern(pattern(locale, skeleton), locale).format(local(millis))

    override fun millis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(iso.replace(' ', 'T')).toInstant().toEpochMilli() }
            .recoverCatching { LocalDate.parse(iso.take(10)).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli() }
            .getOrNull()
    }

    override fun day(millis: Long) = show(millis, if (local(millis).year == local(now()).year) "MMMd" else nearYear(millis))

    // A renewal in January is close to a December reader: the year is only useful from six months away.
    private fun nearYear(millis: Long) = if (kotlin.math.abs(millis - now()) < 183L * 86_400_000) "MMMd" else "yMMMd"
    override fun fullDay(millis: Long) = show(millis, "yMMMd")
    override fun longDay(millis: Long) = show(millis, if (local(millis).year == local(now()).year) "MMMMd" else "yMMMMd")
    override fun time(millis: Long) = show(millis, if (use24Hours) "Hm" else "hm")
    override fun isToday(millis: Long) = local(millis).toLocalDate() == local(now()).toLocalDate()

    override fun money(micros: Long, signed: Boolean): String {
        val format = NumberFormat.getCurrencyInstance(numbers) as DecimalFormat
        format.currency = Currency.getInstance("USD")
        val symbols = format.decimalFormatSymbols
        symbols.currencySymbol = "$"
        format.decimalFormatSymbols = symbols
        format.minimumFractionDigits = 2
        format.maximumFractionDigits = 2
        val text = format.format(BigDecimal.valueOf(kotlin.math.abs(micros), 6))
        return when {
            micros < 0 -> "-$text"
            signed -> "+$text"
            else -> text
        }
    }

    override fun size(bytes: Long): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return "${number(value, if (value < 10 && unit > 0) 1 else 0)} ${units[unit]}"
    }

    override fun number(value: Double, decimals: Int): String =
        NumberFormat.getNumberInstance(numbers).apply { maximumFractionDigits = decimals; minimumFractionDigits = 0 }.format(value)
}
