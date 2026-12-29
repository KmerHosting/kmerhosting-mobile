package com.kmerhosting.shared.vps

import com.kmerhosting.shared.net.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonObject

class VpsRulesTest {
    private val running = VpsDetail(status = "running", diskGb = 50)

    @Test
    fun theFirstStateThatMatchesWins() {
        assertEquals(VpsState.Deploying, running.copy(order = "provisioning", billing = "suspended").state())
        assertEquals(VpsState.CreationFailed, running.copy(status = "failed", order = "refunded").state())
        assertEquals(VpsState.Failed, running.copy(status = "failed").state())
        assertEquals(VpsState.Inactive, running.copy(free = true, billing = "suspended").state())
        assertEquals(VpsState.Suspended, running.copy(billing = "suspended").state())
        assertEquals(VpsState.Cancelled, running.copy(billing = "cancelled").state())
        assertEquals(VpsState.Changing, running.copy(status = "deploying").state())
        assertEquals(VpsState.Running, running.copy(billing = "past_due").state())
        assertEquals(VpsState.Other, running.copy(status = "installing").state())
    }

    @Test
    fun noticesAddUpAndDisappearWithTheActions() {
        val sample = VpsSample("2026-12-29T09:00:00Z", diskUsed = 40 * GIB)
        val late = running.copy(billing = "past_due", trafficBlocked = true)
        assertEquals(listOf(VpsNotice.Overdue, VpsNotice.TrafficReached, VpsNotice.DiskFull), late.notices(sample))
        assertEquals(emptyList(), running.notices(sample.copy(diskUsed = 39 * GIB)))
        assertEquals(emptyList(), late.copy(billing = "suspended").notices(sample))
        assertNull(running.diskPercent(null))
    }

    @Test
    fun actionsFollowTheStateOnLxcAndTheServerOnKvm() {
        assertFalse(running.can(PowerAction.Start))
        assertTrue(running.can(PowerAction.Freeze))
        assertTrue(running.copy(status = "frozen").can(PowerAction.Stop))
        assertFalse(running.copy(status = "stopped").can(PowerAction.Restart))
        assertFalse(running.copy(billing = "suspended").can(PowerAction.Stop))
        val kvm = running.copy(kind = VpsKind.Kvm, accepted = setOf(PowerAction.Stop))
        assertTrue(kvm.can(PowerAction.Stop))
        assertFalse(kvm.can(PowerAction.Restart))
    }

    @Test
    fun numbersArriveAsTextOrAsNumbers() {
        val answer = """{"instance":{"hostname":"web","planCode":"t4g","planName":"Tiny 4G","status":"running","billingStatus":"active","vcpu":2,"ramMb":"4096","diskGb":50,
            "storageAddonBlocks":2,"snapshots":3,"sshHost":"203.0.113.24","sshPort":22041,"extraPorts":{"start":30120,"end":30134,"count":15},"autoRenew":true,"billingMonths":1,"compensatedAt":null},
            "snapshots":[{"name":"clean","createdAt":"2026-10-11T13:05:00.123456789Z","expiresAt":null}],
            "events":[{"id":"123","level":"error","message":"Instance stop failed","metadata":{"action":"stop","error":"inside"},"createdAt":"2026-12-27T17:31:00Z"}],
            "eventsHasMore":true,"eventsNextBefore":"104","traffic":{"rxBytes":"400000000000","txBytes":0,"quotaBytes":"5000000000000","periodEnd":"2027-01-11T05:00:00Z"}}"""
        val vps = LxcApi.parseDetail(json.parseToJsonElement(answer).jsonObject)
        assertEquals(4096, vps.ramMb)
        assertEquals(110, vps.diskGb)
        assertEquals(400_000_000_000, vps.traffic?.usedBytes)
        assertEquals(15, vps.extraPorts?.count)
        assertEquals("104", vps.eventsNext)
        assertEquals(1, vps.snapshots?.size)
        assertFalse(vps.refunded)
    }

    @Test
    fun aKvmServerThatIsNotConnectedStillHasAPage() {
        val answer = """{"service":{"id":"service:1","name":"KVM VPS · kvm-paris-02","status":"active","autoRenew":true,"cancellationScheduled":true,"cancelAt":"2027-01-22T05:00:00Z"},
            "instance":{"connected":false,"status":null,"hostname":null,"cpuCores":null},"actions":{"start":false,"shutdown":true,"restart":true}}"""
        val vps = KvmApi.parseDetail(json.parseToJsonElement(answer).jsonObject)
        assertEquals("kvm-paris-02", vps.hostname)
        assertEquals("cancellation_scheduled", vps.billing)
        assertNull(vps.vcpu)
        assertEquals(setOf(PowerAction.Restart, PowerAction.Stop), vps.accepted)
    }
}
