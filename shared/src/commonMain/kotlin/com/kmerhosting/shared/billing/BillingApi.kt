package com.kmerhosting.shared.billing

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray

private const val CORE = "dashboard-auth-v2"

/** Billing is only read here: the app never pays, never adds credit and never renews by hand. */
class BillingApi(private val backend: Backend) {
    /** [page] starts at zero, the newest movements first. */
    suspend fun history(page: Int): CreditPage =
        readable { json.decodeFromJsonElement(CreditPage.serializer(), backend.call(CORE, "/account/credit/history", body("page" to page, "limit" to PAGE), Repeat.Read)) }

    /** All documents, at most [MOST], the newest first. */
    suspend fun documents(): List<BillingDocument> =
        readable { json.decodeFromJsonElement(ListSerializer(BillingDocument.serializer()), backend.call(CORE, "/account/billing-documents", repeat = Repeat.Read)["documents"] ?: JsonArray(emptyList())) }

    suspend fun pdf(documentId: String): ByteArray {
        val answer = backend.file(CORE, "/account/billing-documents/download", body("documentId" to documentId))
        val pdf = answer.bytes.size > 4 && answer.bytes.copyOf(4).decodeToString() == "%PDF"
        return if (pdf) answer.bytes else throw ApiError("unreadable_answer", status = answer.status)
    }

    private inline fun <T> readable(read: () -> T): T = try {
        read()
    } catch (_: IllegalArgumentException) {
        throw ApiError("unreadable_answer", status = 200)
    }

    companion object {
        const val PAGE = 25
        const val MOST = 500
    }
}
