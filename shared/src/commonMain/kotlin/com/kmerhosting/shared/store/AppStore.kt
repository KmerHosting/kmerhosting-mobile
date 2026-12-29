package com.kmerhosting.shared.store

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.account.LiveServer
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Summary
import com.kmerhosting.shared.account.TeamAccount
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable

/** Private files of the app, erased at sign-out. */
interface Cache {
    fun read(name: String): String?
    fun write(name: String, value: String?)
    fun clear()
}

/** What the customer's screens share: the account that is open, its services and their live state. */
@Serializable
data class AccountData(
    val summary: Summary,
    val live: List<LiveServer> = emptyList(),
    val renewals: List<Renewal> = emptyList(),
    val savedAt: Long = 0,
) {
    fun liveOf(service: Service): LiveServer? = live.firstOrNull { it.serviceId == service.id }
    fun renewalOf(service: Service): Renewal? = renewals.firstOrNull { it.serviceId == service.uuid }
    fun service(id: String): Service? = summary.services.firstOrNull { it.id == id || it.uuid == id }
}

data class AccountState(
    /** Last known data, from this phone or from the server. Null at the very first launch. */
    val data: AccountData? = null,
    val loading: Boolean = false,
    /** Failure of the last refresh, or null. */
    val error: ApiError? = null,
    val accounts: List<TeamAccount> = emptyList(),
    /** Somebody else's account that is open, or null. */
    val open: TeamAccount? = null,
    /** Set when the owner removed the person from the account that was open: its name, said once. */
    val lostAccess: String? = null,
) {
    val offline: Boolean get() = error?.offline == true
    fun may(permission: Permission): Boolean = open == null || permission.key in open.permissions
}

class AppStore(private val api: AccountApi, private val backend: Backend, private val cache: Cache, private val clock: Clock) {
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state.asStateFlow()
    private val refreshing = Mutex()

    /** Changes with the account: an answer that arrives after a change is thrown away. */
    private var turn = 0
    private var again = false
    private var finished = 0

    private fun cacheName(account: TeamAccount?) = "account-${account?.id ?: "own"}"

    /** Shows at once what this phone already knows. */
    fun restore() {
        val saved = cache.read(cacheName(_state.value.open)) ?: return
        val data = runCatching { json.decodeFromString(AccountData.serializer(), saved) }.getOrNull() ?: return
        _state.update { it.copy(data = data) }
    }

    /**
     * Reads everything again. Two refreshes at the same time make one, unless another account was opened meanwhile
     * or the first one was given up with its screen.
     */
    suspend fun refresh() {
        val seen = finished
        refreshing.withLock {
            if (finished != seen && !again) return
            try {
                do {
                    again = false
                    _state.update { it.copy(loading = true) }
                    val started = turn
                    try {
                        val data = read()
                        if (turn == started) accept(data)
                    } catch (error: ApiError) {
                        if (turn == started) refuse(error)
                    } catch (_: SerializationException) {
                        if (turn == started) refuse(ApiError("unreadable_answer", status = 200))
                    }
                } while (again)
                finished++
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun read(): AccountData = coroutineScope {
        val before = _state.value.data
        val summary = async { api.summary() }
        // The home stays useful without these two.
        val live = async { runCatching { api.liveServers() }.getOrNull() }
        val renewals = async { runCatching { api.renewals() }.getOrNull() }
        AccountData(withDates(summary.await()), live.await() ?: before?.live.orEmpty(), renewals.await() ?: before?.renewals.orEmpty(), clock.now())
    }

    /** "Its data is kept until Jan 16": one more call, only when the summary does not say it. */
    private suspend fun withDates(summary: Summary): Summary {
        val kinds = setOf(Service.Kind.Kvm, Service.Kind.Hosting, Service.Kind.Reseller, Service.Kind.Email)
        fun Service.needsDate() = status == "suspended" && kind in kinds && dataKeptUntil == null && suspensionSource == null
        if (summary.services.none { it.needsDate() }) return summary
        val dates = runCatching { api.dataKeptUntil() }.getOrNull() ?: return summary
        return summary.copy(services = summary.services.map { if (it.needsDate()) it.copy(dataKeptUntil = dates[it.uuid]) else it })
    }

    private fun accept(data: AccountData) {
        cache.write(cacheName(_state.value.open), json.encodeToString(AccountData.serializer(), data))
        val member = data.summary.member
        _state.update { it.copy(data = data, error = null, open = if (member != null) it.open?.copy(permissions = member.permissions, role = member.role) else it.open) }
    }

    private fun refuse(error: ApiError) {
        if (error.code != "member_access_ended") return _state.update { it.copy(error = error) }
        val name = _state.value.open?.let { it.name.ifBlank { it.email } }
        openAccount(null)
        _state.update { it.copy(lostAccess = name) }
    }

    suspend fun loadAccounts() {
        val accounts = runCatching { api.accounts() }.getOrNull() ?: return
        _state.update { it.copy(accounts = accounts) }
    }

    /** Opens somebody else's account, or one's own with null. Call [refresh] next. */
    fun openAccount(account: TeamAccount?) {
        turn++
        again = true
        backend.memberAccount = account?.id
        _state.update { AccountState(accounts = it.accounts, open = account) }
        restore()
    }

    fun forgetLostAccess() = _state.update { it.copy(lostAccess = null) }

    /** Local change, before the next refresh confirms it. */
    fun change(block: (AccountData) -> AccountData) = _state.update { state -> state.copy(data = state.data?.let(block)) }

    /** Sign-out: nothing of the customer stays on the phone. */
    fun clear() {
        turn++
        again = false
        backend.memberAccount = null
        cache.clear()
        _state.value = AccountState()
    }
}
