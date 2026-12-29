package com.kmerhosting.shared.auth

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps the customer's session: encrypted on the phone, one refresh at a time. */
class SessionManager(
    private val auth: AuthApi,
    private val secrets: SecretStore,
    private val clock: Clock,
) {
    sealed interface State {
        data object SignedOut : State

        /** The session ended without the customer asking for it: "Your session has ended". */
        data class Ended(val email: String) : State

        /** Two-factor is on and its code is still missing. */
        data class CodeNeeded(val session: Session) : State
        data class SignedIn(val session: Session) : State
    }

    private val lock = Mutex()
    private var current: Session? = secrets.read(KEY)?.let { runCatching { json.decodeFromString<Session>(it) }.getOrNull() }
    private val _state = MutableStateFlow(stateOf(current))
    val state: StateFlow<State> = _state.asStateFlow()
    val session: Session? get() = current

    private fun stateOf(session: Session?): State = when {
        session == null -> State.SignedOut
        session.needsCode -> State.CodeNeeded(session)
        else -> State.SignedIn(session)
    }

    /** Call after a sign-in, a confirmed code or a password change. */
    fun save(session: Session) {
        current = session
        secrets.write(KEY, json.encodeToString(Session.serializer(), session))
        _state.value = stateOf(session)
    }

    suspend fun accessToken(): String {
        val session = current ?: throw ApiError("session_required", status = 401)
        if (session.expiresAt - clock.now() / 1000 > 30) return session.accessToken
        return refresh(session.accessToken)
    }

    /** The server refused [refused]: gets a new token unless another call already did. */
    suspend fun refreshAfterRefusal(refused: String): String = refresh(refused)

    private suspend fun refresh(old: String): String = lock.withLock {
        val session = current ?: throw ApiError("session_required", status = 401)
        if (session.accessToken != old) return session.accessToken
        val fresh = try {
            auth.refresh(session)
        } catch (error: ApiError) {
            // Without an answer the session is kept: a lost network is not a sign-out.
            if (error.status in 400..403) end()
            throw if (error.offline || error.status >= 500 || error.tooMany) error else ApiError("session_expired", status = 401)
        }
        save(fresh)
        fresh.accessToken
    }

    /** The server closed the session. */
    fun end() {
        val email = current?.email ?: return
        forget()
        _state.value = State.Ended(email)
    }

    /** The customer signs out: the phone forgets even when the server cannot be told. */
    suspend fun signOut() {
        val session = current
        forget()
        _state.value = State.SignedOut
        if (session != null) runCatching { auth.signOut(session.accessToken, "local") }
    }

    private fun forget() {
        current = null
        secrets.write(KEY, null)
    }

    private companion object {
        const val KEY = "session"
    }
}
