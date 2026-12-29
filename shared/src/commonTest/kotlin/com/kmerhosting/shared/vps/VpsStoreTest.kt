package com.kmerhosting.shared.vps

import com.kmerhosting.shared.net.ApiError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class VpsStoreTest {
    private class FakeApi(override val kind: VpsKind = VpsKind.Lxc) : VpsApi {
        var detail = VpsDetail(hostname = "web", status = "running", events = listOf(VpsEvent("1", "Instance start completed")))
        var onPower: suspend () -> String? = { "running" }
        var failure: ApiError? = null
        override suspend fun detail() = failure?.let { throw it } ?: detail
        override suspend fun metrics(range: UsageRange) = emptyList<VpsSample>()
        override suspend fun power(action: PowerAction) = onPower()
        override suspend fun changePassword(password: String) = Unit
        override suspend fun snapshots() = VpsSnapshots(emptyList(), 3)
        override suspend fun createSnapshot(name: String) = Unit
        override suspend fun restoreSnapshot(snapshot: VpsSnapshot) = Unit
        override suspend fun deleteSnapshot(snapshot: VpsSnapshot) = Unit
        override suspend fun history(before: String?) = VpsEvents(emptyList(), null)
        override suspend fun setAutoRenew(enabled: Boolean) = Unit
        override suspend fun keep() = Unit
        override suspend fun reactivate() = Unit
        override suspend fun terminalTicket(user: String) = "ticket"
    }

    private fun CoroutineScope.store(api: VpsApi, cache: Memory = Memory()) = VpsStore("service:1", api, cache, FixedClock, this)

    @Test
    fun aSecondActionWaitsForTheFirst() = runTest {
        val api = FakeApi().apply { onPower = { delay(5_000); "running" } }
        val store = store(api)
        var end: VpsOutcome? = null
        assertTrue(store.power(PowerAction.Restart) { end = it })
        runCurrent()
        assertFalse(store.power(PowerAction.Stop))
        assertEquals(VpsWork.Power(PowerAction.Restart), store.state.value.work)
        advanceUntilIdle()
        assertEquals(VpsOutcome.Done, end)
        assertNull(store.state.value.work)
    }

    @Test
    fun aLostAnswerIsDecidedByTheHistory() = runTest {
        val api = FakeApi().apply { onPower = { throw ApiError(ApiError.NO_ANSWER) } }
        val store = store(api)
        store.refresh()
        var end: VpsOutcome? = null
        store.power(PowerAction.Restart) { end = it }
        delay(9_000)
        assertNull(end)
        api.detail = api.detail.copy(events = listOf(VpsEvent("2", "Instance restart failed")) + api.detail.events)
        advanceUntilIdle()
        assertIs<VpsOutcome.Failed>(end)
    }

    @Test
    fun aKvmServerStopsWhenItsStateSaysSo() = runTest {
        val api = FakeApi(VpsKind.Kvm).apply { onPower = { null } }
        val store = store(api)
        store.refresh()
        var end: VpsOutcome? = null
        store.power(PowerAction.Stop) { end = it }
        delay(12_000)
        assertNull(end)
        api.detail = api.detail.copy(status = "stopped")
        advanceUntilIdle()
        assertEquals(VpsOutcome.Done, end)
    }

    @Test
    fun theLastAnswerStaysReadableOffline() = runTest {
        val cache = Memory()
        store(FakeApi(), cache).refresh()
        val store = store(FakeApi().apply { failure = ApiError(ApiError.NO_ANSWER) }, cache)
        assertEquals("web", store.state.value.detail?.hostname)
        store.refresh()
        assertTrue(store.state.value.offline)
        assertEquals(FixedClock.now(), store.state.value.savedAt)
        assertFalse(store.state.value.fresh)
    }
}
