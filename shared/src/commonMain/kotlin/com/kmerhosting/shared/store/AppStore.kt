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
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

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

    private fun cacheName(account: TeamAccount?) = "account-${account?.id ?: "own"}"

    /** Shows at once what this phone already knows. */
    fun restore() {
        val saved = cache.read(cacheName(_state.value.open)) ?: return
        val data = runCatching { json.decodeFromString(AccountData.serializer(), saved) }.getOrNull() ?: return
        _state.update { it.copy(data = data) }
    }

    /** Reads everything again. Two refreshes at the same time make one. */
    suspend fun refresh() {
        if (!refreshing.tryLock()) return
        try {
            _state.update { it.copy(loading = true) }
            val account = _state.value.open
            val data = coroutineScope {
                val summary = async { api.summary() }
                // The home stays useful without these two.
                val live = async { runCatching { api.liveServers() }.getOrNull() }
                val renewals = async { runCatching { api.renewals() }.getOrNull() }
                val before = _state.value.data
                AccountData(summary.await(), live.await() ?: before?.live.orEmpty(), renewals.await() ?: before?.renewals.orEmpty(), clock.now())
            }
            if (_state.value.open?.id != account?.id) return
            cache.write(cacheName(account), json.encodeToString(AccountData.serializer(), data))
            val permissions = data.summary.member?.permissions
            _state.update { state ->
                state.copy(data = data, error = null, open = if (permissions != null) state.open?.copy(permissions = permissions, role = data.summary.member.role) else state.open)
            }
        } catch (error: ApiError) {
            if (error.code == "member_access_ended") {
                val name = _state.value.open?.let { it.name.ifBlank { it.email } }
                openAccount(null)
                _state.update { it.copy(lostAccess = name) }
            } else {
                _state.update { it.copy(error = error) }
            }
        } catch (_: SerializationException) {
            _state.update { it.copy(error = ApiError("unreadable_answer", status = 200)) }
        } finally {
            _state.update { it.copy(loading = false) }
            refreshing.unlock()
        }
    }

    suspend fun loadAccounts() {
        val accounts = runCatching { api.accounts() }.getOrNull() ?: return
        _state.update { it.copy(accounts = accounts) }
    }

    /** Opens somebody else's account, or one's own with null. Call [refresh] next. */
    fun openAccount(account: TeamAccount?) {
        backend.memberAccount = account?.id
        _state.update { AccountState(accounts = it.accounts, open = account) }
        restore()
    }

    fun forgetLostAccess() = _state.update { it.copy(lostAccess = null) }

    /** Local change, before the next refresh confirms it. */
    fun change(block: (AccountData) -> AccountData) = _state.update { state -> state.copy(data = state.data?.let(block)) }

    /** Sign-out: nothing of the customer stays on the phone. */
    fun clear() {
        backend.memberAccount = null
        cache.clear()
        _state.value = AccountState()
    }
}
