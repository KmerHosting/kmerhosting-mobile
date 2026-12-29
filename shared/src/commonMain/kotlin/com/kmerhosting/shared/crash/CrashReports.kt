package com.kmerhosting.shared.crash

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.NoAnswer

/** The one report kept on the phone. A new crash replaces it. */
interface CrashFile {
    fun read(): String?

    /** Null removes it. */
    fun write(text: String?)
}

/** Sends the last crash at the next start, without a session: the report says nothing about whose phone it is. */
class CrashReports(private val http: HttpEngine, private val file: CrashFile, private val prefs: Prefs, private val clock: Clock, private val userAgent: String) {

    /** Nothing is ever said on the screen. Without a network the report waits for the next start. */
    suspend fun send() {
        val report = file.read() ?: return
        val today = clock.now() / DAY
        val sent = prefs.get(SENT)?.split(':')?.takeIf { it.first() == "$today" }?.last()?.toIntOrNull() ?: 0
        if (sent >= MOST) return
        val headers = mapOf("Content-Type" to "application/json", "apikey" to Config.SUPABASE_KEY, "User-Agent" to userAgent)
        val answer = try {
            http.send(HttpRequest("POST", "${Config.SUPABASE_URL}/functions/v1/mobile-reports/crash", headers, report))
        } catch (_: NoAnswer) {
            return
        }
        prefs.set(SENT, "$today:${sent + 1}")
        // Busy or broken for a moment: again at the next start. Any other refusal would be the same every time.
        val later = answer.status == 429 || answer.status >= 500
        if (!later && file.read() == report) file.write(null)
    }

    private companion object {
        const val SENT = "crash.sent"
        const val MOST = 5
        const val DAY = 86_400_000L
    }
}
