package com.kmerhosting.shared.crash

import com.kmerhosting.shared.net.json
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** The version of the app and the model of the phone: nothing about the customer. */
class CrashPlace(val platform: String, val versionName: String, val versionCode: Int, val osVersion: String, val device: String)

/** Why the app stopped. No address, no identifier, no text typed or received. */
@Serializable
class CrashReport private constructor(
    private val platform: String,
    private val versionName: String,
    private val versionCode: Int,
    private val osVersion: String,
    private val device: String,
    private val message: String,
    private val stack: String,
    private val occurredAt: String,
) {
    companion object {
        private const val MESSAGE = 500
        private const val STACK = 16_000
        private const val NAME = 80

        /** Text of the report. [trace] is the stack trace as the system writes it. */
        fun text(place: CrashPlace, trace: String, now: Long): String {
            val report = CrashReport(
                place.platform, place.versionName.take(NAME), place.versionCode, place.osVersion.take(NAME), place.device.take(NAME),
                message(trace), stack(trace), Instant.fromEpochMilliseconds(now).toString(),
            )
            return json.encodeToString(serializer(), report)
        }

        /** Kind of error and what it says, without anything that could be a value: only ordinary words and small numbers stay. */
        internal fun message(trace: String): String {
            val line = trace.lineSequence().first().trim()
            val said = line.substringAfter(": ", "").substringBefore("input:").replace(QUOTED, HIDDEN)
            val words = said.split(' ').filter { it.isNotEmpty() }.map { if (WORD.matches(it)) it else HIDDEN }
            val clean = words.filterIndexed { index, word -> word != HIDDEN || words.getOrNull(index - 1) != HIDDEN }
            return (listOf(kind(line) + if (clean.isEmpty()) "" else ":") + clean).joinToString(" ").take(MESSAGE)
        }

        /** Only the places in the code and the kinds of errors: the messages in between are left out. */
        internal fun stack(trace: String): String {
            val lines = trace.lineSequence().withIndex().mapNotNull { (index, line) ->
                when {
                    index == 0 -> kind(line)
                    FRAME.matches(line) || MORE.matches(line) -> line
                    CAUSE.containsMatchIn(line) -> line.substringBefore(": ") + ": " + kind(line.substringAfter(": "))
                    else -> null
                }
            }
            val text = StringBuilder()
            for (line in lines) {
                if (text.length + line.length + 1 > STACK) break
                text.append(line).append('\n')
            }
            return text.toString().trimEnd()
        }

        private fun kind(line: String): String = line.trim().substringBefore(':').substringBefore(' ')

        private const val HIDDEN = "…"
        private val QUOTED = Regex("'[^']*'|\"[^\"]*\"|`[^`]*`|«[^»]*»|“[^”]*”|‘[^’]*’")
        private val WORD = Regex("[(\\[<]*([A-Za-z_$-]{1,32}|\\d{1,4}|(com\\.kmerhosting|androidx?|javax?|kotlinx?|io\\.ktor|okhttp3)\\.[\\w.$]{1,120})?[)\\]>,.;:!?=]*")
        private val FRAME = Regex("\\s*at [^\\s()]+\\([^()]*\\)")
        private val MORE = Regex("\\s*\\.\\.\\. \\d+ more")
        private val CAUSE = Regex("^\\s*(Caused by|Suppressed): ")
    }
}
