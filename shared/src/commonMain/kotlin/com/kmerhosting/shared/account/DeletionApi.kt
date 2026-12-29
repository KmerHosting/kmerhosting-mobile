package com.kmerhosting.shared.account

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.read
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What stands between the customer and the deletion of the account. */
@Serializable
data class DeletionStatus(
    val exists: Boolean = true,
    val eligible: Boolean = false,
    /** An account younger than this many days cannot be deleted yet. Zero: no such rule. */
    val minimumAgeDays: Int = 0,
    val accountAgeDays: Int = 0,
    val createdAt: String? = null,
    /** When the account is old enough. */
    val eligibleAt: String? = null,
    val creditMicros: Long = 0,
    val blockers: List<Blocker> = emptyList(),
) {
    @Serializable
    data class Blocker(val id: String = "", val name: String = "", @SerialName("service_type") val type: String = "") {
        private val service get() = Service(id = id, name = name, category = type)
        val kind: Service.Kind get() = service.kind
        val title: String get() = service.title
    }

    val tooNew: Boolean get() = !eligible && accountAgeDays < minimumAgeDays

    /** The same server can be listed by two systems: one row for each real service. */
    val services: List<Blocker> get() = blockers.distinctBy { it.kind to it.title.lowercase() }
}

class DeletionApi(private val backend: Backend) {

    suspend fun status(): DeletionStatus =
        json.read(DeletionStatus.serializer(), backend.call(CORE, "/account/deletion/status", repeat = Repeat.Read, personal = true))

    /**
     * Deletes the account of the signed-in person. True when the confirmation email left.
     * Never sent twice: without an answer, the status says whether it is done.
     */
    suspend fun delete(): Boolean = try {
        backend.call(CORE, "/account/delete", body("confirmation" to WORD), Repeat.Never, personal = true, timeoutMillis = 60_000).bool("emailSent")
    } catch (error: ApiError) {
        if (!error.offline || !gone()) throw error
        false
    }

    private suspend fun gone(): Boolean = try {
        !status().exists
    } catch (error: ApiError) {
        error.sessionEnded || error.code == "account_unavailable"
    }

    companion object {
        /** Typed by the customer, the same in every language. */
        const val WORD = "DELETE"
        private const val CORE = "dashboard-auth-v2"
    }
}
