package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.AppStore
import com.kmerhosting.shared.store.Cache
import kotlin.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

/** One list and what is known of its end. */
data class Feed(
    /** Null until this phone knows the list. */
    val events: List<Event>? = null,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    /** Failure of the last reading. */
    val error: ApiError? = null,
)

/** One list for each chip that has its own: what it looks for may be far down the full list. */
data class NotificationsState(val feeds: Map<EventFilter, Feed> = emptyMap()) {
    val all: Feed get() = of(EventFilter.All)
    val unread: Feed get() = of(EventFilter.Unread)

    fun of(filter: EventFilter): Feed = feeds[filter] ?: Feed()

    /** List to read for a chip. A server that does not date its events cannot choose by product either: the full list is used. */
    fun source(filter: EventFilter): EventFilter =
        if (filter.products == null || all.events.orEmpty().any { it.createdAt != null }) filter else EventFilter.All

    /** Everything known for a chip, newest first; null when nothing is. The lines of the full list count for the products too. */
    fun lines(filter: EventFilter): List<Event>? {
        val own = of(filter).events
        if (filter.products == null || own == null) return if (filter.products == null) own else all.events
        return (all.events.orEmpty() + own).distinctBy { it.id }.sortedByDescending { it.time }
    }
}

private val Event.time: Instant get() = runCatching { Instant.parse(occurredAt) }.getOrDefault(Instant.DISTANT_PAST)

/** Notifications of the signed-in person: the list, its pages, what is read and what is deleted. */
class NotificationsStore(
    private val api: NotificationsApi,
    private val account: AppStore,
    private val cache: Cache,
    private val prefs: Prefs,
    private val clock: Clock,
) {
    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()
    private var user: String? = null

    fun follow(userId: String) {
        if (userId == user) return
        user = userId
        val saved = cache.read(name(userId))?.let { runCatching { json.decodeFromString(ListSerializer(Event.serializer()), it) }.getOrNull() }
        _state.value = NotificationsState(mapOf(EventFilter.All to Feed(saved)))
    }

    private fun name(userId: String) = "notifications-$userId"

    private fun change(filter: EventFilter, block: (Feed) -> Feed) = _state.update { NotificationsState(it.feeds + (filter to block(it.of(filter)))) }

    private fun changeAll(block: (Feed) -> Feed) = _state.update { state -> NotificationsState(state.feeds.mapValues { block(it.value) }) }

    /** Every event known, once. */
    private fun known(): List<Event> = _state.value.feeds.values.flatMap { it.events.orEmpty() }.distinctBy { it.id }

    private suspend fun ask(filter: EventFilter, before: String? = null) =
        api.list(PAGE, before, unreadOnly = filter == EventFilter.Unread, products = filter.products)

    /** Reads the first page again. [keepOlder]: pages already loaded stay, for a refresh the customer did not ask for. */
    suspend fun refresh(filter: EventFilter = EventFilter.All, keepOlder: Boolean = false) = load(filter) {
        val page = ask(filter)
        val last = page.events.lastOrNull()?.time
        val older = if (keepOlder && last != null) _state.value.of(filter).events.orEmpty().filter { event -> event.time < last && page.events.none { it.id == event.id } } else emptyList()
        change(filter) { it.copy(events = page.events + older, hasMore = if (older.isEmpty()) page.hasMore else it.hasMore, error = null) }
        if (filter == EventFilter.All) user?.let { cache.write(name(it), json.encodeToString(ListSerializer(Event.serializer()), page.events)) }
        page.events
    }

    /** Next page, after the last event shown. */
    suspend fun more(filter: EventFilter = EventFilter.All) {
        val before = _state.value.of(filter).takeIf { it.hasMore }?.events?.lastOrNull() ?: return
        load(filter) {
            val page = ask(filter, before.occurredAt)
            change(filter) { feed ->
                val known = feed.events.orEmpty()
                feed.copy(events = known + page.events.filter { event -> known.none { it.id == event.id } }, hasMore = page.hasMore && page.events.isNotEmpty(), error = null)
            }
            page.events
        }
    }

    private suspend fun load(filter: EventFilter, block: suspend () -> List<Event>) {
        if (_state.value.of(filter).loading) return
        val reader = user ?: return
        change(filter) { it.copy(loading = true) }
        try {
            // Seen in the app: the phone will not announce them again.
            AlertLog(prefs, reader).add(block().map { it.id })
        } catch (error: ApiError) {
            change(filter) { it.copy(error = error) }
        } finally {
            change(filter) { it.copy(loading = false) }
        }
    }

    /** Shown as read at once; the server is told behind. */
    suspend fun markRead(ids: Collection<String>) = withContext(NonCancellable) {
        val fresh = known().filter { it.unread && it.id in ids }.map { it.id }.toSet()
        if (fresh.isEmpty()) return@withContext
        read { it.id in fresh }
        badge { it - fresh.size }
        try {
            fresh.forEach { api.markRead(it) }
        } catch (error: ApiError) {
            // The next reading of the list tells the truth again.
            if (error.sessionEnded) throw error
        }
    }

    suspend fun markAllRead() = withContext(NonCancellable) {
        api.markAllRead()
        read { true }
        badge { 0 }
    }

    /** The reply was read in the conversation itself. */
    suspend fun ticketRead(ticketId: String) {
        markRead(known().filter { (it.target as? AlertTarget.Ticket)?.id == ticketId }.map { it.id })
    }

    suspend fun delete(ids: Set<String>) = withContext(NonCancellable) {
        val gone = api.delete(ids.toList())
        val unread = known().count { it.unread && it.id in gone }
        changeAll { feed -> feed.copy(events = feed.events?.filterNot { it.id in gone }) }
        badge { it - unread }
    }

    private fun read(which: (Event) -> Boolean) {
        val now = Instant.fromEpochMilliseconds(clock.now()).toString()
        changeAll { feed -> feed.copy(events = feed.events?.map { if (it.unread && which(it)) it.copy(readAt = now) else it }) }
    }

    /** Red dot of the home. */
    private fun badge(count: (Int) -> Int) {
        if (account.state.value.open != null) return
        account.change { it.copy(summary = it.summary.copy(unreadNotificationCount = count(it.summary.unreadNotificationCount).coerceAtLeast(0))) }
    }

    private companion object {
        const val PAGE = 25
    }
}

private var held: Pair<Kmer, NotificationsStore>? = null

/** One store for the whole app: the list and the live updates share it. */
val Kmer.notifications: NotificationsStore
    get() {
        held?.let { (kmer, store) -> if (kmer === this) return store }
        return NotificationsStore(NotificationsApi(backend), store, cache, prefs, clock).also { held = this to it }
    }
