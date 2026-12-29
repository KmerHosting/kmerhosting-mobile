package com.kmerhosting.app.platform

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kmerhosting.app.KmerApplication
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.notifications.Alert
import com.kmerhosting.shared.notifications.AlertCategory
import com.kmerhosting.shared.notifications.AlertCheck
import com.kmerhosting.shared.notifications.AlertTarget
import com.kmerhosting.shared.notifications.NotificationsApi
import java.util.concurrent.TimeUnit

/** Looks for news about every 15 minutes while the app is closed. Android chooses the exact moment, to save the battery. */
class AlertWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val kmer = (applicationContext as KmerApplication).kmer
        val session = (kmer.sessions.state.value as? SessionManager.State.SignedIn)?.session
        if (session == null) {
            cancel(applicationContext)
            return Result.success()
        }
        val wording = Wording.of(applicationContext, kmer.prefs)
        // Names of the services, from what this phone already knows.
        if (kmer.store.state.value.data == null) kmer.store.restore()
        val services = kmer.store.state.value.data?.summary?.services.orEmpty()
        try {
            val alerts = AlertCheck(NotificationsApi(kmer.backend), kmer.prefs, session.userId).run(wording.texts, wording.formats, services)
            Alerts.show(applicationContext, alerts, wording)
        } catch (error: ApiError) {
            // Without an answer, the next check reads from the same date: nothing is lost.
            if (error.sessionEnded && kmer.sessions.state.value is SessionManager.State.Ended) {
                val ended = Alert("session", AlertCategory.Security, wording.texts.text("Your session has ended"), wording.texts.text("Sign in again to continue."), AlertTarget.Notifications)
                Alerts.show(applicationContext, listOf(ended), wording)
            }
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "alerts"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
