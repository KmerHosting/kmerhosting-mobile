package com.kmerhosting.app.platform

import android.content.Context
import android.os.Build
import com.kmerhosting.app.BuildConfig
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.crash.CrashFile
import com.kmerhosting.shared.crash.CrashPlace
import com.kmerhosting.shared.crash.CrashReport
import com.kmerhosting.shared.crash.CrashReports
import java.io.File

/** Keeps why the app stopped, and sends it at the next start. */
class Crashes(context: Context) {
    private val file = object : CrashFile {
        private val path = File(context.noBackupFilesDir, "crash.json")
        override fun read(): String? = runCatching { path.takeIf { it.exists() }?.readText() }.getOrNull()
        override fun write(text: String?) {
            if (text == null) path.delete() else path.writeText(text)
        }
    }

    /** Called first of all. Android still closes the app as usual after the report is written. */
    fun watch() {
        val usual = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val place = CrashPlace("android", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, Build.VERSION.RELEASE, Build.MODEL)
                file.write(CrashReport.text(place, error.stackTraceToString(), System.currentTimeMillis()))
            } catch (_: Throwable) {
                // No memory or no space left: the crash itself must still end as usual.
            } finally {
                usual?.uncaughtException(thread, error)
            }
        }
    }

    suspend fun send(kmer: Kmer) = CrashReports(kmer.http, file, kmer.prefs, kmer.clock, kmer.userAgent).send()
}
