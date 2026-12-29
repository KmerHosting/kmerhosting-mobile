package com.kmerhosting.app.platform

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.kmerhosting.app.MainActivity
import com.kmerhosting.app.R
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.shared.JvmFormats
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.format.Language
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.notifications.Alert
import com.kmerhosting.shared.notifications.AlertCategory
import com.kmerhosting.shared.notifications.AlertCheck
import com.kmerhosting.shared.notifications.NotificationsApi
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Notifications of the phone. The app finds the news itself: no push service receives anything. */
object Alerts {
    private const val BLUE = 0xFF1A73E8.toInt()

    /** Follows the session for as long as the app lives: checks in the background when signed in, nothing left after a sign-out. */
    suspend fun follow(context: Context, kmer: Kmer): Unit = kmer.sessions.state.collectLatest { state ->
        when (state) {
            is SessionManager.State.SignedIn -> {
                AlertWorker.schedule(context)
                try {
                    AlertCheck(NotificationsApi(kmer.backend), kmer.prefs, state.session.userId).start()
                } catch (_: ApiError) {
                    // The first check in the background starts instead.
                }
            }
            SessionManager.State.SignedOut -> {
                AlertWorker.cancel(context)
                NotificationManagerCompat.from(context).cancelAll()
                documents(context).deleteRecursively()
            }
            // The next check says that the session ended, then stops by itself.
            is SessionManager.State.Ended, is SessionManager.State.CodeNeeded -> Unit
        }
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, alerts: List<Alert>, wording: Wording) {
        val manager = NotificationManagerCompat.from(context)
        if (alerts.isEmpty() || !manager.areNotificationsEnabled()) return
        channels(context, wording.texts)
        alerts.forEach { alert ->
            val open = Intent(Intent.ACTION_VIEW, alert.target.link.toUri(), context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val notification = NotificationCompat.Builder(context, alert.category.key)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(BLUE)
                .setContentTitle(alert.title)
                .setContentIntent(PendingIntent.getActivity(context, alert.id.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .setShowWhen(true)
            if (alert.text.isNotEmpty()) notification.setContentText(alert.text).setStyle(NotificationCompat.BigTextStyle().bigText(alert.text))
            wording.formats.millis(alert.at)?.let(notification::setWhen)
            // The id of the event as a tag: the same event replaces itself.
            manager.notify(alert.id, 1, notification.build())
        }
    }

    /** One channel per switch of the account page, named in the language of the app. */
    private fun channels(context: Context, texts: Translator) {
        val names = mapOf(
            AlertCategory.Expirations to "Expirations and renewals",
            AlertCategory.Suspensions to "Suspended services",
            AlertCategory.Replies to "Support replies",
            AlertCategory.Orders to "Orders and credit",
            AlertCategory.Security to "Security",
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            names.map { (category, name) ->
                val importance = if (category == AlertCategory.Security) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
                NotificationChannel(category.key, texts.text(name), importance)
            },
        )
    }
}

/** Language of the app, also when no screen is open. */
class Wording(val texts: Translator, val formats: Formats) {
    companion object {
        fun of(context: Context, prefs: Prefs): Wording {
            I18n.formats?.let { return Wording(I18n.translator, it) }
            val locales = context.resources.configuration.locales
            val code = Language.of(prefs.get("language"))?.code
                ?: (0 until locales.size()).firstNotNullOfOrNull { Language.match(locales[it].toLanguageTag()) }?.code
                ?: "en"
            val texts = if (code == "en") emptyMap() else runCatching {
                context.assets.open("i18n/$code.json").bufferedReader().use { json.parseToJsonElement(it.readText()).jsonObject.mapValues { (_, value) -> value.jsonPrimitive.content } }
            }.getOrDefault(emptyMap())
            return Wording(
                Translator(code, texts),
                JvmFormats(Locale.forLanguageTag(code), use24Hours = DateFormat.is24HourFormat(context), pattern = DateFormat::getBestDateTimePattern),
            )
        }
    }
}
