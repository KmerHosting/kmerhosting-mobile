package com.kmerhosting.shared.billing

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.AccountState
import com.kmerhosting.shared.store.AppStore
import com.kmerhosting.shared.store.Cache
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

data class BillingState(
    /** Null until something is known, from this phone or from the server. */
    val history: List<CreditEntry>? = null,
    val historyTotal: Int = 0,
    /** Pages of the history already read. */
    val historyPages: Int = 1,
    val documents: List<BillingDocument>? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    /** Failure of the last refresh, or null. */
    val error: ApiError? = null,
    /** The next page of the history did not come. */
    val moreError: ApiError? = null,
) {
    val hasMore: Boolean get() = history != null && historyPages * BillingApi.PAGE < historyTotal
}

/** Credit history and documents of the account that is open, shared by the billing screens. */
class BillingStore(private val api: BillingApi, private val cache: Cache, private val app: AppStore) {
    @Serializable
    private class Saved(val history: CreditPage, val documents: List<BillingDocument>)

    private val _state = MutableStateFlow(BillingState())
    val state: StateFlow<BillingState> = _state.asStateFlow()
    private var owner: String? = null
    private val pdfs = LinkedHashMap<String, ByteArray>()

    /** Another person or another account must never see what the previous one left in memory. */
    fun enter() {
        val now = ownerOf(app.state.value)
        if (now == owner) return
        owner = now
        pdfs.clear()
        val saved = cache.read(cacheName())?.let { runCatching { json.decodeFromString(Saved.serializer(), it) }.getOrNull() }
        _state.value = BillingState(saved?.history?.entries, saved?.history?.total ?: 0, documents = saved?.documents)
    }

    private fun cacheName() = "billing-${app.state.value.open?.id ?: "own"}"

    /** Two refreshes at the same time make one. */
    suspend fun refresh() {
        enter()
        if (_state.value.loading) return
        val asked = owner
        try {
            _state.update { it.copy(loading = true) }
            val (page, documents) = coroutineScope {
                val history = async { api.history(0) }
                val documents = async { api.documents() }
                history.await() to documents.await()
            }
            if (asked != ownerOf(app.state.value)) return
            cache.write(cacheName(), json.encodeToString(Saved.serializer(), Saved(page, documents)))
            _state.update {
                // The older pages stay when they still follow the new first one.
                val follows = it.history.orEmpty().any { known -> page.entries.any { entry -> entry.id == known.id } }
                it.copy(
                    history = if (follows) (page.entries + it.history.orEmpty()).distinctBy(CreditEntry::id) else page.entries,
                    historyPages = if (follows) it.historyPages else 1,
                    historyTotal = page.total, documents = documents, error = null, moreError = null,
                )
            }
        } catch (error: ApiError) {
            if (asked == owner) _state.update { it.copy(error = error) }
        } finally {
            if (asked == owner) _state.update { it.copy(loading = false) }
        }
    }

    /** Older movements. A new movement moves the pages: what is already known is not added twice. */
    suspend fun loadMore() {
        val before = _state.value
        if (!before.hasMore || before.loadingMore) return
        val asked = owner
        _state.update { it.copy(loadingMore = true, moreError = null) }
        try {
            val page = api.history(before.historyPages)
            if (asked != owner) return
            _state.update { it.copy(history = (it.history.orEmpty() + page.entries).distinctBy(CreditEntry::id), historyPages = before.historyPages + 1, historyTotal = page.total) }
        } catch (error: ApiError) {
            if (asked == owner) _state.update { it.copy(moreError = error) }
        } finally {
            if (asked == owner) _state.update { it.copy(loadingMore = false) }
        }
    }

    /** PDF already prepared, or null. A document that changes status gets a new file. */
    fun savedPdf(document: BillingDocument): ByteArray? = pdfs[key(document)]

    suspend fun pdf(document: BillingDocument): ByteArray {
        savedPdf(document)?.let { return it }
        val asked = owner
        val bytes = api.pdf(document.id)
        if (asked == owner) {
            pdfs[key(document)] = bytes
            if (pdfs.size > PDFS) pdfs.remove(pdfs.keys.first())
        }
        return bytes
    }

    private fun key(document: BillingDocument) = "${document.id}/${document.status}"

    companion object {
        private const val PDFS = 5

        /** Changes with the person and with the account that is open. */
        fun ownerOf(state: AccountState): String = "${state.data?.summary?.user?.id.orEmpty()}/${state.open?.id.orEmpty()}"
    }
}
