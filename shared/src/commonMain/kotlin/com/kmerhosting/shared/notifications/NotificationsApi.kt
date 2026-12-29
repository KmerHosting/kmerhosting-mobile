package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import com.kmerhosting.shared.net.words
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

data class EventPage(val events: List<Event>, val hasMore: Boolean)

/** Notifications of the signed-in person, whatever account is open. */
class NotificationsApi(private val backend: Backend) {

    /**
     * Newest first. [before]: date of the last event already shown. The list does not say what kind of event each
     * one is, so the same period is read in the event table at the same time; without it, the server's words are shown.
     */
    suspend fun list(limit: Int, before: String? = null, unreadOnly: Boolean = false): EventPage = coroutineScope {
        val answer = async { call("list", "limit" to limit, "before" to before, "unreadOnly" to unreadOnly.takeIf { it }, repeat = Repeat.Read) }
        val kinds = async {
            val period = (before?.let { "&occurred_at=lt.${escape(it)}" }.orEmpty()) + if (unreadOnly) "&read_at=is.null" else ""
            try {
                table("order=occurred_at.desc&limit=$limit$period").map(::event).associateBy { it.id }
            } catch (_: ApiError) {
                emptyMap()
            }
        }
        val page = answer.await()
        val events = json.decodeFromJsonElement(ListSerializer(Event.serializer()), page["events"] ?: JsonArray(emptyList()))
        val known = kinds.await()
        EventPage(events.map { event -> known[event.id]?.let { event.copy(type = it.type, metadata = it.metadata) } ?: event }, page.bool("hasMore"))
    }

    /** Events of the account written after [since], oldest first: the lightest reading there is. */
    suspend fun since(since: String): List<Pair<String, Event>> = table("created_at=gt.${escape(since)}&order=created_at.asc&limit=50").map { it.str("created_at").orEmpty() to event(it) }

    /** Date of the newest event, null when there is none. */
    suspend fun newest(): String? = table("order=created_at.desc&limit=1").firstOrNull()?.str("created_at")

    suspend fun markRead(id: String) {
        call("mark-read", "id" to id, repeat = Repeat.Write)
    }

    suspend fun markAllRead() {
        call("mark-all-read", repeat = Repeat.Write)
    }

    /** Ids that are gone. The server takes 100 at most. */
    suspend fun delete(ids: List<String>): Set<String> = ids.chunked(100).flatMap { part ->
        try {
            call("delete-many", "ids" to part, repeat = Repeat.Write).words("deletedIds")
        } catch (error: ApiError) {
            // Deleted meanwhile on another device.
            if (error.code == "notification_not_found") part else throw error
        }
    }.toSet()

    private suspend fun table(query: String): List<JsonObject> {
        val answer = backend.rows("dashboard_product_events?select=id,product,event_type,title,message,severity,action_url,occurred_at,created_at,read_at,metadata&$query")
        return (json.parseToJsonElement(answer) as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
    }

    private suspend fun call(path: String, vararg fields: Pair<String, Any?>, repeat: Repeat): JsonObject =
        backend.call("dashboard-auth-v2", "/account/notifications/$path", body(*fields), repeat, personal = true)

    companion object {
        /** A row of the event table, as the table and the live updates give it. */
        fun event(row: JsonObject) = Event(
            id = "central:${row.str("id")}",
            product = row.str("product").orEmpty(),
            title = row.str("title").orEmpty(),
            message = row.str("message").orEmpty(),
            occurredAt = row.str("occurred_at") ?: row.str("created_at").orEmpty(),
            readAt = row.str("read_at"),
            severity = row.str("severity") ?: "info",
            actionUrl = row.str("action_url"),
            type = row.str("event_type"),
            metadata = row.obj("metadata"),
        )

        // Dates carry "+00:00", and a plus sign is a space in an address.
        private fun escape(date: String) = date.replace("+", "%2B").replace(":", "%3A").replace(" ", "T")
    }
}
