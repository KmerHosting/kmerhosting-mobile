package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.ApiError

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

    /** Alerts to show now, oldest first. Throws `ApiError` when the server cannot be read. */
    suspend fun run(texts: Translator, formats: Formats, services: List<Service>): List<Alert> {
        val since = prefs.get(key("since"))
        if (since == null) {
            val newest = api.newest() ?: BEGINNING
            others()
            prefs.set(key("since"), newest)
            return emptyList()
        }
        val found = api.since(since)
        val events = found.map { it.second } + if (turn()) others() else emptyList()
        found.lastOrNull()?.let { prefs.set(key("since"), it.first) }
        val fresh = events.filter { it.unread && !log.has(it.id) }
        log.add(fresh.map { it.id })
        val words = EventWords(texts, formats, services)
        return fresh.mapNotNull { Alert.of(it, words) }.filter { choices.allows(it.category) }
    }

    /** Every sixth check also reads the full list: domains and email keep their own events there. */
    private fun turn(): Boolean {
        val count = (prefs.get(key("checks"))?.toIntOrNull() ?: 0) + 1
        prefs.set(key("checks"), (count % EVERY).toString())
        return count % EVERY == 0
    }

    private suspend fun others(): List<Event> {
        val first = prefs.get(key("others")) == null
        val events = try {
            api.list(20).events.filterNot { it.id.startsWith("central:") }
        } catch (_: ApiError) {
            return emptyList()
        }
        prefs.set(key("others"), "read")
        // The first time, everything there is old news.
        if (first) log.add(events.map { it.id })
        return if (first) emptyList() else events.reversed()
    }

    private companion object {
        const val EVERY = 6
        const val BEGINNING = "1970-01-01T00:00:00Z"
    }
}
