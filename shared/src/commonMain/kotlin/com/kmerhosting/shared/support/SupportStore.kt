package com.kmerhosting.shared.support

import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.Cache
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** A reply that did not leave, kept so that one touch sends it again. */
class UnsentReply(val text: String, val files: List<Upload>, internal val known: Set<String>, internal val doubtful: Boolean, internal val key: String)

data class SupportState(
    /** Null until this phone knows the list. */
    val tickets: List<Ticket>? = null,
    /** When the server last gave the list. */
    val savedAt: Long = 0,
    val loading: Boolean = false,
    val error: ApiError? = null,
    /** Conversations read since the start, by request id. */
    val threads: Map<String, TicketThread> = emptyMap(),
    /** Failure of the last reading of a conversation, by request id. */
    val threadErrors: Map<String, ApiError> = emptyMap(),
    val unsent: Map<String, UnsentReply> = emptyMap(),
    /** Requests with a reply that was not read on this phone. */
    val unread: Set<String> = emptySet(),
)

/**
 * Support requests of the account that is open, shared by the list and the conversations.
 * Sending ends even when the customer leaves the screen. After a lost connection, the server is asked
 * whether the message arrived before anything is sent again.
 */
class SupportStore(private val api: SupportApi, private val cache: Cache, private val prefs: Prefs, private val clock: Clock) {
    @Serializable
    private data class Saved(val tickets: List<Ticket>, val savedAt: Long)

    private class Attempt(val subject: String, val message: String, val known: Set<String>?)

    /** What makes a new request the same one at the next try. */
    private data class Draft(val department: Department, val subject: String, val message: String, val serviceId: String?, val priority: Priority, val files: List<Pair<String, Int>>)

    private val _state = MutableStateFlow(SupportState())
    val state: StateFlow<SupportState> = _state.asStateFlow()
    private var owner: String? = null
    private var seen = SeenReplies(prefs, "")
    private var doubtful: Attempt? = null

    /** Last request that did not leave, and its key. */
    private var unsent: Pair<Draft, String>? = null

    /** Conversation on the screen, read again when something new arrives. */
    var opened: String? = null

    /** Account whose requests are shown. Another one than before empties everything of the first. */
    fun follow(account: String) {
        if (account == owner) return
        owner = account
        opened = null
        doubtful = null
        unsent = null
        seen = SeenReplies(prefs, account)
        val saved = cache.read("support-$account")?.let { runCatching { json.decodeFromString(Saved.serializer(), it) }.getOrNull() }
        _state.value = SupportState(tickets = saved?.tickets, savedAt = saved?.savedAt ?: 0, unread = unreadIn(saved?.tickets.orEmpty()))
    }

    suspend fun refresh() {
        val account = owner
        _state.update { it.copy(loading = true) }
        try {
            val tickets = api.list()
            if (account == owner) listed(tickets)
        } catch (error: ApiError) {
            if (account == owner) _state.update { it.copy(error = error) }
        } finally {
            if (account == owner) _state.update { it.copy(loading = false) }
        }
    }

    private fun listed(tickets: List<Ticket>) {
        val now = clock.now()
        seen.listed(tickets)
        _state.update { it.copy(tickets = tickets, savedAt = now, error = null, unread = unreadIn(tickets)) }
        save()
    }

    private fun save() {
        val state = _state.value
        cache.write("support-$owner", json.encodeToString(Saved.serializer(), Saved(state.tickets ?: return, state.savedAt)))
    }

    private fun unreadIn(tickets: List<Ticket>) = tickets.filter(seen::unread).map { it.id }.toSet()

    /** Shows what this phone knows of a conversation, then reads it. */
    suspend fun open(id: String) {
        val account = owner
        if (id !in _state.value.threads) {
            cache.read("ticket-$id")?.let { runCatching { json.decodeFromString(TicketThread.serializer(), it) }.getOrNull() }
                ?.let { saved -> _state.update { it.copy(threads = it.threads + (id to saved)) } }
        }
        try {
            val thread = api.view(id)
            keep(thread, account)
        } catch (error: ApiError) {
            if (account == owner) _state.update { it.copy(threadErrors = it.threadErrors + (id to error)) }
        }
    }

    /** [account]: the one the answer is about; another may have been opened since. */
    private fun keep(thread: TicketThread, account: String?) {
        if (account != owner) return
        val id = thread.ticket.id
        // Read only when its screen is open: an answer that arrives later keeps its dot.
        if (opened == id) seen.opened(thread.ticket)
        cache.write("ticket-$id", json.encodeToString(TicketThread.serializer(), thread))
        _state.update { state ->
            val tickets = state.tickets?.let { list -> (listOf(thread.ticket) + list.filter { it.id != id }).sortedByDescending { it.updatedAt } }
            state.copy(tickets = tickets, threads = state.threads + (id to thread), threadErrors = state.threadErrors - id, unread = unreadIn(tickets.orEmpty()))
        }
        save()
    }

    /** Something new was announced: the list, and the conversation on the screen, are read again. */
    suspend fun changed() {
        if (owner == null || _state.value.tickets == null && opened == null) return
        refresh()
        opened?.let { open(it) }
    }

    /** [serviceId]: the service it is about, without "service:". */
    suspend fun create(department: Department, subject: String, message: String, files: List<Upload>, serviceId: String? = null, priority: Priority = Priority.Medium): CreatedTicket = withContext(NonCancellable) {
        val title = subject.trim()
        val text = message.trim()
        // The first try lost its answer: it may have arrived.
        doubtful?.takeIf { it.subject == title && it.message == text }?.let { attempt -> find(attempt)?.let { found ->
            doubtful = null
            unsent = null
            return@withContext found
        } }
        val draft = Draft(department, title, text, serviceId, priority, files.map { it.name to it.bytes.size })
        val key = unsent?.takeIf { it.first == draft }?.second ?: newKey()
        unsent = draft to key
        val attempt = Attempt(title, text, _state.value.tickets?.map { it.id }?.toSet())
        val created = try {
            api.create(department, title, text, files, serviceId, priority, key)
        } catch (error: ApiError) {
            if (!error.offline) throw error
            doubtful = attempt
            runCatching { find(attempt) }.getOrNull() ?: throw error
        }
        doubtful = null
        unsent = null
        created
    }

    private suspend fun find(attempt: Attempt): CreatedTicket? {
        val tickets = api.list()
        val before = attempt.known
        listed(tickets)
        // Without an earlier list, only the newest request with these very words can be this one.
        val found = if (before != null) tickets.firstOrNull { it.id !in before && it.subject == attempt.subject }
        else tickets.maxByOrNull { it.createdAt }?.takeIf { it.subject == attempt.subject && api.view(it.id).messages.firstOrNull()?.body == attempt.message }
        return found?.let { CreatedTicket(it.id, it.reference) }
    }

    /** On a failure the text stays in [SupportState.unsent]. */
    suspend fun reply(id: String, message: String, files: List<Upload>) = withContext(NonCancellable) {
        send(id, UnsentReply(message.trim(), files, _state.value.threads[id]?.messages.orEmpty().map { it.id }.toSet(), doubtful = false, newKey()))
    }

    suspend fun retry(id: String) = withContext(NonCancellable) {
        _state.value.unsent[id]?.let { send(id, it) }
    }

    private suspend fun send(id: String, reply: UnsentReply) {
        val account = owner
        try {
            val thread = (if (reply.doubtful) delivered(id, reply) else null) ?: api.reply(id, reply.text, reply.files, reply.key)
            sent(id, thread, account)
        } catch (error: ApiError) {
            val late = if (error.offline) runCatching { delivered(id, reply) }.getOrNull() else null
            if (late != null) return sent(id, late, account)
            val doubt = error.offline || reply.doubtful
            if (account == owner) _state.update { it.copy(unsent = it.unsent + (id to UnsentReply(reply.text, reply.files, reply.known, doubt, reply.key))) }
            throw error
        }
    }

    private suspend fun delivered(id: String, reply: UnsentReply): TicketThread? =
        api.view(id).takeIf { thread -> thread.messages.any { it.mine && it.id !in reply.known && it.body.trim() == reply.text } }

    private fun sent(id: String, thread: TicketThread, account: String?) {
        if (account == owner) _state.update { it.copy(unsent = it.unsent - id) }
        keep(thread, account)
    }

    suspend fun close(id: String) = withContext(NonCancellable) {
        val account = owner
        keep(api.close(id), account)
    }

    suspend fun rate(id: String, up: Boolean, comment: String) = withContext(NonCancellable) {
        val account = owner
        keep(api.rate(id, if (up) "up" else "down", comment), account)
    }

    suspend fun download(attachment: Attachment): ByteArray = api.download(attachment)

    @OptIn(ExperimentalUuidApi::class)
    private fun newKey(): String = Uuid.random().toString()
}
