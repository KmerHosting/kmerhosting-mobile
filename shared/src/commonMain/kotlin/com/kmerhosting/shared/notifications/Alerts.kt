package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.ApiError
import kotlin.time.Instant

/** One notification of the phone. */
data class Alert(
    val id: String,
    val category: AlertCategory,
    val title: String,
    val text: String,
    val target: AlertTarget,
    /** ISO date of the event. */
    val at: String? = null,
) {
    companion object {
        /** Null when the event is only for the list. */
        fun of(event: Event, words: EventWords): Alert? {
            val category = AlertCategory.of(event) ?: return null
            val said = words.phone(event)
            return Alert(event.id, category, said.title, said.text, event.target ?: AlertTarget.Notifications, event.occurredAt)
        }
    }
}

/** What this phone may show. */
interface AlertChoices {
    fun allows(category: AlertCategory): Boolean
}

/** Choices of the account page: "alerts.<user>.<category>" is "off" when the customer turned it off. */
class SavedAlertChoices(private val prefs: Prefs, private val userId: String) : AlertChoices {
    override fun allows(category: AlertCategory) = category == AlertCategory.Security || prefs.get("alerts.$userId.${category.key}") != "off"
}

/** Events this phone already showed, in the app or as a notification. Shared by both, so nothing comes twice. */
class AlertLog(private val prefs: Prefs, userId: String) {
    private val key = "alerts.$userId.shown"

    fun has(id: String): Boolean = id in read()

    fun add(ids: Collection<String>) {
        val before = read()
        val fresh = ids.filterNot { it in before }.distinct()
        if (fresh.isNotEmpty()) prefs.set(key, (before + fresh).takeLast(KEPT).joinToString(" "))
    }

    private fun read(): List<String> = prefs.get(key)?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()

    private companion object {
        const val KEPT = 300
    }
}

/** Looks for new events while the app is closed. One light reading each time, and nothing at the very first one. */
class AlertCheck(
    private val api: NotificationsApi,
    private val prefs: Prefs,
    private val userId: String,
    private val choices: AlertChoices = SavedAlertChoices(prefs, userId),
) {
    private val log = AlertLog(prefs, userId)
    private fun key(name: String) = "alerts.$userId.$name"

    /**
     * To call at the sign-in: what happens from this moment on is announced, even before the first check in the
     * background. Does nothing later. Throws `ApiError` when the server cannot be read.
     */
    suspend fun start() {
        if (prefs.get(key("since")) != null) return
        prefs.set(key("since"), api.newest() ?: BEGINNING)
        others()
    }

    /** Alert of an event that was announced while the app is open. Null: already shown, or not wanted. */
    fun announced(event: Event, texts: Translator, formats: Formats, services: List<Service>): Alert? {
        if (log.has(event.id)) return null
        log.add(listOf(event.id))
        return Alert.of(event, EventWords(texts, formats, services))?.takeIf { choices.allows(it.category) }
    }

    /** Alerts to show now, oldest first. Throws `ApiError` when the server cannot be read. */
    suspend fun run(texts: Translator, formats: Formats, services: List<Service>): List<Alert> {
        val since = prefs.get(key("since"))
        if (since == null) {
            start()
            return emptyList()
        }
        val events = everything(since) ?: api.since(since).let { found ->
            found.lastOrNull()?.createdAt?.let { prefs.set(key("since"), it) }
            found + if (turn()) others() else emptyList()
        }
        val fresh = events.filter { waits(it) && !log.has(it.id) }.distinctBy { it.id }
        log.add(fresh.map { it.id })
        val words = EventWords(texts, formats, services)
        return fresh.mapNotNull { Alert.of(it, words) }.filter { choices.allows(it.category) }
    }

    /** Not read elsewhere yet. The security of the account is said on every phone: whoever just signed in could have read it. */
    private fun waits(event: Event) = event.unread || AlertCategory.of(event) == AlertCategory.Security

    /** Every event written after [since], once the server is known to give them all in one reading. Null otherwise. */
    private suspend fun everything(since: String): List<Event>? {
        if (prefs.get(key("complete")) == null) return null
        val events = api.listSince(since).events
        if (events.any { it.createdAt == null }) {
            prefs.set(key("complete"), null)
            return null
        }
        prefs.set(key("since"), newest(events, since))
        // A server that rounds the date gives the last event again.
        return events.filter { instant(it.createdAt) > instant(since) }.reversed()
    }

    private fun instant(date: String?): Instant = date?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.DISTANT_PAST

    /** The latest of [since] and of the dates of [events]. */
    private fun newest(events: List<Event>, since: String): String = (events.mapNotNull { it.createdAt } + since).maxBy(::instant)

    /** Otherwise, every sixth check also reads the full list: domains and email keep their own events there. */
    private fun turn(): Boolean {
        val count = (prefs.get(key("checks"))?.toIntOrNull() ?: 0) + 1
        prefs.set(key("checks"), (count % EVERY).toString())
        return count % EVERY == 0
    }

    private suspend fun others(): List<Event> {
        val first = prefs.get(key("others")) == null
        val listed = try {
            api.list(20).events
        } catch (_: ApiError) {
            return emptyList()
        }
        prefs.set(key("others"), "read")
        val since = prefs.get(key("since")) ?: BEGINNING
        // Dated events: from the next check on, one reading after the latest date is enough.
        if (listed.any { it.createdAt != null }) {
            prefs.set(key("complete"), "yes")
            prefs.set(key("since"), newest(listed, since))
        }
        // The account's own events were just read, except one written between the two readings.
        val events = listed.filter { !it.id.startsWith("central:") || instant(it.createdAt) > instant(since) }
        // The first time, everything there is old news.
        if (first) log.add(events.map { it.id })
        return if (first) emptyList() else events.reversed()
    }

    private companion object {
        const val EVERY = 6
        const val BEGINNING = "1970-01-01T00:00:00Z"
    }
}
