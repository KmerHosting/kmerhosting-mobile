package com.kmerhosting.shared.vps

import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.Cache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** The one thing a server is busy with. The server refuses a second action meanwhile, so the app does not offer it. */
sealed interface VpsWork {
    data class Power(val action: PowerAction) : VpsWork
    data class CreateSnapshot(val name: String) : VpsWork
    data class RestoreSnapshot(val name: String) : VpsWork
    data class DeleteSnapshot(val name: String) : VpsWork
    data object Password : VpsWork
    data class Renewal(val enabled: Boolean) : VpsWork
    data object Keep : VpsWork
    data object Reactivate : VpsWork
}

sealed interface VpsOutcome {
    data object Done : VpsOutcome

    /** The server refused or failed. [VpsStore.state] is already up to date. */
    data class Failed(val error: ApiError) : VpsOutcome

    /** The answer was lost and nothing tells how it ended: say nothing, show the real state. */
    data object Unconfirmed : VpsOutcome
}

data class VpsStoreState(
    val detail: VpsDetail? = null,
    /** Last measure of the last hour, null when there is none. */
    val sample: VpsSample? = null,
    /** Moment of the answer that is shown, in milliseconds; 0 before the first one. */
    val savedAt: Long = 0,
    /** True once the server answered since the app opened; false for what the phone had kept. */
    val fresh: Boolean = false,
    /** Failure of the last reading, or null. */
    val error: ApiError? = null,
    val work: VpsWork? = null,
) {
    val offline: Boolean get() = error?.offline == true
}

/**
 * State of one server, shared by its screens. Actions belong to the app and not to the page: they go on when
 * the customer leaves it, and their result is given to the function passed with them.
 */
class VpsStore(
    val serviceId: String,
    private val api: VpsApi,
    private val cache: Cache,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val onDetail: (VpsDetail) -> Unit = {},
) {
    @Serializable
    private data class Saved(val detail: VpsDetail, val sample: VpsSample? = null, val savedAt: Long = 0)

    val kind: VpsKind get() = api.kind
    private val cacheName = "vps-" + serviceId.substringAfter(':')
    private val reading = Mutex()
    private var nextMeasure = 0L

    private val _state = MutableStateFlow(
        cache.read(cacheName)?.let { runCatching { json.decodeFromString(Saved.serializer(), it) }.getOrNull() }
            ?.let { VpsStoreState(it.detail, it.sample, it.savedAt) } ?: VpsStoreState(),
    )
    val state: StateFlow<VpsStoreState> = _state.asStateFlow()

    /** Reads the server again. A failure keeps what is shown and fills [VpsStoreState.error]. */
    suspend fun refresh(): Boolean = reading.withLock {
        try {
            val detail = api.detail()
            val sample = measure() ?: _state.value.sample
            val now = clock.now()
            _state.update { it.copy(detail = detail, sample = sample, savedAt = now, fresh = true, error = null) }
            cache.write(cacheName, json.encodeToString(Saved.serializer(), Saved(detail, sample, now)))
            onDetail(detail)
            true
        } catch (error: ApiError) {
            _state.update { it.copy(error = error) }
            false
        }
    }

    /** A new measure exists every five minutes: asking more often would bring nothing. */
    private suspend fun measure(): VpsSample? {
        if (api.kind == VpsKind.Kvm || clock.now() < nextMeasure) return null
        val last = try { api.metrics(UsageRange.Hour).lastOrNull() } catch (_: ApiError) { return null }
        nextMeasure = clock.now() + MEASURE_EVERY
        return last
    }

    /** Keeps the page up to date while it is on the screen: call it from an effect that stops with the page. */
    suspend fun watch() {
        while (true) {
            refresh()
            val changing = _state.value.detail?.state().let { it == VpsState.Deploying || it == VpsState.Changing }
            delay(if (changing) 4_000 else 10_000)
        }
    }

    suspend fun metrics(range: UsageRange): List<VpsSample> = api.metrics(range)
    suspend fun history(before: String? = null): VpsEvents = api.history(before)
    suspend fun terminalTicket(user: String = "root"): String = api.terminalTicket(user)

    /** Reads the snapshots alone: unlike the page, this says it when they cannot be read. */
    suspend fun refreshSnapshots(): VpsSnapshots {
        val list = api.snapshots()
        _state.update { state -> state.copy(detail = state.detail?.copy(snapshots = list.items, snapshotLimit = list.limit ?: state.detail.snapshotLimit)) }
        return list
    }

    // Every action answers false, and does nothing, while another one is running.

    fun power(action: PowerAction, done: (VpsOutcome) -> Unit = {}) = run(VpsWork.Power(action), done) {
        val known = lastEvent()
        val before = _state.value.detail?.status
        nextMeasure = 0
        try {
            if (api.power(action) != null) VpsOutcome.Done else accepted(action, before)
        } catch (error: ApiError) {
            if (error.offline) lostPower(action, known) else throw error
        }
    }

    fun createSnapshot(name: String, done: (VpsOutcome) -> Unit = {}) = run(VpsWork.CreateSnapshot(name), done) {
        val before = _state.value.detail?.snapshots.orEmpty().map { it.key }
        val told = answered { api.createSnapshot(name) }
        if (told && api.kind == VpsKind.Lxc) VpsOutcome.Done
        else snapshotsUntil(180_000) { list -> list.any { it.name == name && it.key !in before } }
    }

    fun deleteSnapshot(snapshot: VpsSnapshot, done: (VpsOutcome) -> Unit = {}) = run(VpsWork.DeleteSnapshot(snapshot.name), done) {
        val told = answered { api.deleteSnapshot(snapshot) }
        if (told && api.kind == VpsKind.Lxc) VpsOutcome.Done
        else snapshotsUntil(90_000) { list -> list.none { it.key == snapshot.key } }
    }

    fun restoreSnapshot(snapshot: VpsSnapshot, done: (VpsOutcome) -> Unit = {}) = run(VpsWork.RestoreSnapshot(snapshot.name), done) {
        val known = lastEvent()
        answered { api.restoreSnapshot(snapshot) }
        if (api.kind == VpsKind.Kvm) VpsOutcome.Done
        else eventUntil(600_000, known, ok = "Snapshot restored", bad = "Snapshot restore failed")
    }

    fun changePassword(password: String, done: (VpsOutcome) -> Unit = {}) = run(VpsWork.Password, done) { api.changePassword(password); VpsOutcome.Done }
    fun setAutoRenew(enabled: Boolean, done: (VpsOutcome) -> Unit = {}) = run(VpsWork.Renewal(enabled), done) { api.setAutoRenew(enabled); VpsOutcome.Done }
    fun keep(done: (VpsOutcome) -> Unit = {}) = run(VpsWork.Keep, done) { api.keep(); VpsOutcome.Done }
    fun reactivate(done: (VpsOutcome) -> Unit = {}) = run(VpsWork.Reactivate, done) { api.reactivate(); VpsOutcome.Done }

    private fun run(work: VpsWork, done: (VpsOutcome) -> Unit, block: suspend () -> VpsOutcome): Boolean {
        while (true) {
            val state = _state.value
            if (state.work != null) return false
            if (_state.compareAndSet(state, state.copy(work = work))) break
        }
        scope.launch {
            try {
                val outcome = try { block() } catch (error: ApiError) { VpsOutcome.Failed(error) }
                // The real state is on the screen before the message that speaks of it.
                refresh()
                _state.update { it.copy(work = null) }
                done(outcome)
            } catch (stopped: CancellationException) {
                // Signed out meanwhile: whoever waits for the end is told.
                done(VpsOutcome.Unconfirmed)
                throw stopped
            } finally {
                _state.update { if (it.work === work) it.copy(work = null) else it }
            }
        }
        return true
    }

    /** False when the answer was lost: the server may still be working on it. */
    private suspend fun answered(call: suspend () -> Unit): Boolean = try {
        call()
        true
    } catch (error: ApiError) {
        if (!error.offline) throw error
        false
    }

    private fun lastEvent(): String? = _state.value.detail?.events?.firstOrNull()?.id

    /** KVM: the request is accepted, the state follows. A restart may never look different from the outside. */
    private suspend fun accepted(action: PowerAction, before: String?): VpsOutcome {
        if (action == PowerAction.Restart) return VpsOutcome.Done
        val target = target(action)
        repeat(18) {
            delay(5_000)
            val now = if (refresh()) _state.value.detail?.status else null
            if (now == target || (now != null && now != before && target == null)) return VpsOutcome.Done
        }
        return VpsOutcome.Unconfirmed
    }

    private suspend fun lostPower(action: PowerAction, known: String?): VpsOutcome {
        if (api.kind == VpsKind.Kvm) return VpsOutcome.Unconfirmed
        val told = eventUntil(120_000, known, ok = "Instance ${action.key} completed", bad = "Instance ${action.key} failed")
        val reached = _state.value.error == null && action != PowerAction.Restart && _state.value.detail?.status == target(action)
        return if (told == VpsOutcome.Unconfirmed && reached) VpsOutcome.Done else told
    }

    private fun target(action: PowerAction) = when (action) {
        PowerAction.Start, PowerAction.Restart -> "running"
        PowerAction.Stop -> "stopped"
        PowerAction.Freeze -> "frozen"
    }

    /** Reads the server until its history, after the line [known], tells how the action ended. */
    private suspend fun eventUntil(millis: Long, known: String?, ok: String, bad: String): VpsOutcome {
        repeat((millis / 4_000).toInt()) {
            delay(4_000)
            if (refresh()) {
                val end = _state.value.detail?.events.orEmpty().takeWhile { it.id != known }.firstOrNull { it.message == ok || it.message == bad }
                if (end != null) return if (end.message == ok) VpsOutcome.Done else VpsOutcome.Failed(ApiError("vps_action_failed", status = 502))
            }
        }
        return VpsOutcome.Unconfirmed
    }

    private suspend fun snapshotsUntil(millis: Long, found: (List<VpsSnapshot>) -> Boolean): VpsOutcome {
        repeat((millis / 4_000).toInt()) {
            delay(4_000)
            val list = try { refreshSnapshots().items } catch (_: ApiError) { null }
            if (list != null && found(list)) return VpsOutcome.Done
        }
        return VpsOutcome.Unconfirmed
    }

    private companion object {
        const val MEASURE_EVERY = 60_000L
    }
}
