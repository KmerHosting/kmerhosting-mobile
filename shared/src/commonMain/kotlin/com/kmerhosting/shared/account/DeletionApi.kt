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
    /** The deletion was asked before the account was old enough, and happens then. */
    val scheduledFor: String? = null,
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

sealed interface DeletionResult {
    /** The account is gone. [emailSent]: a confirmation left. */
    data class Done(val emailSent: Boolean) : DeletionResult

    /** The account is younger than the rule: it goes on the day the status gives. */
    data object Waiting : DeletionResult
}

class DeletionApi(private val backend: Backend) {

    suspend fun status(): DeletionStatus =
        json.read(DeletionStatus.serializer(), backend.call(CORE, "/account/deletion/status", repeat = Repeat.Read, personal = true))

    /**
     * Deletes the account of the signed-in person, or keeps the request until the account is old enough.
     * Never sent twice: without an answer, the status says whether it is done.
     */
    suspend fun delete(): DeletionResult = try {
        val answer = backend.call(CORE, "/account/delete", body("confirmation" to WORD, "schedule" to true), Repeat.Never, personal = true, timeoutMillis = 60_000)
        if (answer.bool("scheduled")) DeletionResult.Waiting else DeletionResult.Done(answer.bool("emailSent"))
    } catch (error: ApiError) {
        if (!error.offline) throw error
        after() ?: throw error
    }

    /** The account stays. Safe to send again. */
    suspend fun cancel() {
        backend.call(CORE, "/account/deletion/cancel", repeat = Repeat.Write, personal = true)
    }

    private suspend fun after(): DeletionResult? = try {
        val now = status()
        if (!now.exists) DeletionResult.Done(false) else if (now.scheduledFor != null) DeletionResult.Waiting else null
    } catch (error: ApiError) {
        if (error.sessionEnded || error.code == "account_unavailable") DeletionResult.Done(false) else null
    }

    companion object {
        /** Typed by the customer, the same in every language. */
        const val WORD = "DELETE"
        private const val CORE = "dashboard-auth-v2"
    }
}
