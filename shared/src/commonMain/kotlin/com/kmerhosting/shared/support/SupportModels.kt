package com.kmerhosting.shared.support

import com.kmerhosting.shared.account.Tone
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.net.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** A support request, as listed. */
@Serializable
data class Ticket(
    val id: String,
    /** "KH-7F21A9C4". */
    val reference: String = "",
    /** Address of the team that answers: "support@kmerhosting.com". */
    val department: String = "",
    val subject: String = "",
    val status: String = "open",
    val createdAt: String = "",
    val updatedAt: String = "",
    val lastReplyAt: String? = null,
    /** "customer" or "staff". */
    val lastReplyBy: String? = null,
    /** "up" or "down", null when not rated. */
    val rating: String? = null,
    val ratingComment: String? = null,
    /** Service it is about, without "service:", when the server says it. */
    val serviceId: String? = null,
    /** "low", "medium" or "high"; null when the server does not say it. */
    @SerialName("priority") val priorityCode: String? = null,
) {
    val priority: Priority? get() = priorityCode?.let { code -> Priority.entries.firstOrNull { it.code == code } ?: Priority.Medium }

    val closed: Boolean get() = status == "closed"

    /** Date shown in the list. */
    val date: String get() = lastReplyAt ?: updatedAt

    /** English key of the word shown, and color of its dot. */
    val state: Pair<String, Tone> get() = when (status) {
        "open" -> "Open" to Tone.Info
        "answered" -> "Answered" to Tone.Ok
        "customer_reply" -> "Awaiting reply" to Tone.Warn
        "in_progress" -> "In progress" to Tone.Info
        "on_hold" -> "On hold" to Tone.Off
        "closed" -> "Closed" to Tone.Off
        else -> status.replace('_', ' ').replaceFirstChar { it.uppercase() } to Tone.Off
    }
}

@Serializable
data class Message(
    val id: String,
    /** "customer" or "staff". */
    val author: String = "staff",
    val authorName: String? = null,
    /** Plain text; its line breaks count. */
    val body: String = "",
    val createdAt: String = "",
    val attachments: List<Attachment> = emptyList(),
) {
    val mine: Boolean get() = author == "customer"
}

@Serializable
data class Attachment(val id: String, val name: String = "", val contentType: String = "", val size: Long = 0)

/** A request with its messages, oldest first. */
@Serializable
data class TicketThread(val ticket: Ticket, val messages: List<Message> = emptyList())

/** What the confirmation shows. */
data class CreatedTicket(val id: String, val reference: String)

/** A file chosen on the phone, ready to leave. */
class Upload(val name: String, val type: String, val bytes: ByteArray)

/** Same limits as the server, checked before anything is sent. */
object SupportLimits {
    val subject = 3..200
    val message = 10..10_000
    const val REPLY = 10_000
    const val COMMENT = 1_000
    const val FILES = 3
    const val FILE_BYTES = 10 * 1024 * 1024
    val types = listOf("image/png", "image/jpeg", "image/webp", "application/pdf", "text/plain")
}

/** Teams a request can be sent to, in the order of the list. [label] is an English key. */
enum class Department(val label: String) {
    Support("Support"), Billing("Billing"), Sales("Sales"), Migrations("Migrations"), Hello("Hello");

    val email: String get() = "${label.lowercase()}@kmerhosting.com"
}

/** How urgent a request is for the customer. [label] is an English key. */
enum class Priority(val label: String) {
    Low("Low"), Medium("Medium"), High("High");

    val code: String get() = name.lowercase()
}

/** Chips above the list. */
enum class TicketFilter(val label: String) {
    All("All"), Active("Active"), Closed("Closed");

    fun accepts(ticket: Ticket): Boolean = when (this) {
        All -> true
        Active -> !ticket.closed
        Closed -> ticket.closed
    }
}

fun List<Ticket>.matching(filter: TicketFilter, search: String): List<Ticket> {
    val wanted = search.trim().lowercase()
    return filter { filter.accepts(it) && (wanted.isEmpty() || wanted in "${it.subject} ${it.reference} ${it.department}".lowercase()) }
}

/**
 * Replies already read on this phone, for the blue dot of the list. The server does not keep this.
 * At the very first list everything counts as read: a new phone does not start with dots everywhere.
 */
class SeenReplies(private val prefs: Prefs, owner: String) {
    private val key = "support.seen.$owner"
    private val format = MapSerializer(String.serializer(), String.serializer())
    private var seen: Map<String, String>? = prefs.get(key)?.let { runCatching { json.decodeFromString(format, it) }.getOrNull() }

    fun listed(tickets: List<Ticket>) {
        val known = seen
        save(tickets.mapNotNull { ticket -> (if (known == null) ticket.lastReplyAt else known[ticket.id])?.let { ticket.id to it } }.toMap())
    }

    fun opened(ticket: Ticket) {
        ticket.lastReplyAt?.let { save(seen.orEmpty() + (ticket.id to it)) }
    }

    fun unread(ticket: Ticket): Boolean = ticket.lastReplyBy == "staff" && ticket.lastReplyAt != null && seen?.get(ticket.id) != ticket.lastReplyAt

    private fun save(now: Map<String, String>) {
        if (now == seen) return
        seen = now
        prefs.set(key, json.encodeToString(format, now))
    }
}
