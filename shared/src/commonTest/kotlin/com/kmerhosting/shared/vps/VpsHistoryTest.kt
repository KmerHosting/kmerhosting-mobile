package com.kmerhosting.shared.vps

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VpsHistoryTest {
    private fun event(id: Int, message: String, at: String = "2026-12-27T17:31:00Z", member: String? = null) = VpsEvent("$id", message, at, memberEmail = member)

    @Test
    fun knownSentencesGetTheWordsOfTheApp() {
        val lines = VpsHistory.of(
            listOf(
                event(6, "Instance restart completed"), event(5, "Instance freeze failed"), event(4, "Root password changed through the public API"),
                event(3, "Server renewed from account credit"), event(2, "Monthly traffic quota reached; network limited"), event(1, "Something new"),
            ),
        )
        assertEquals(listOf("Restarted", "Freeze", "Root password changed", "Renewed", "Monthly traffic quota reached", "Something new"), lines.map { it.title })
        assertEquals(listOf(false, true, false, false, false, false), lines.map { it.failed })
        assertEquals(listOf(ActivityAuthor.Owner, ActivityAuthor.Billing, ActivityAuthor.Platform), lines.slice(2..4).map { it.author })
        assertFalse(lines.last().known)
    }

    @Test
    fun aFreeVpsStopsAndStartsAgain() {
        val lines = VpsHistory.of(listOf(event(2, "Free VPS reactivated"), event(1, "Free VPS inactive: not used for 30 days")))
        assertEquals(listOf("Started", "Stopped"), lines.map { it.title })
        assertEquals("Stopped", VpsHistory.of(listOf(event(1, "Free VPS stopped: not used for 7 days"))).single().title)
    }

    @Test
    fun aMemberRequestAndItsResultMakeOneLine() {
        val asked = event(1, "sam@example.com (team member): server stop", "2026-12-27T17:31:00Z", "sam@example.com")
        val lines = VpsHistory.of(listOf(event(2, "Instance stop failed", "2026-12-27T17:31:20Z"), asked))
        assertEquals(1, lines.size)
        assertEquals("Stop", lines.single().title)
        assertTrue(lines.single().failed)
        assertEquals(ActivityAuthor.Member("sam@example.com"), lines.single().author)

        // The owner did the same thing an hour later: two lines, two people.
        val later = VpsHistory.of(listOf(event(2, "Instance stop completed", "2026-12-27T18:31:20Z"), asked))
        assertEquals(listOf(ActivityAuthor.Owner, ActivityAuthor.Member("sam@example.com")), later.map { it.author })
    }

    @Test
    fun technicalLinesAndStartsThatEndedAreHidden() {
        val lines = VpsHistory.of(listOf(event(4, "Web terminal ticket issued"), event(3, "Snapshot restored"), event(2, "Snapshot restore started")))
        assertEquals(listOf("Snapshot restored"), lines.map { it.title })
        assertEquals(1, VpsHistory.of(listOf(event(2, "Snapshot restore started"))).size)
    }

    @Test
    fun kvmJobsReadTheSameWay() {
        val lines = VpsHistory.of(
            listOf(
                VpsEvent("2", "shutdown", source = "user", outcome = "succeeded"), VpsEvent("1", "restart", source = "user", outcome = "running"),
            ),
        )
        assertEquals(listOf("Stopped", "Restart"), lines.map { it.title })
        assertEquals(listOf(false, true), lines.map { it.pending })
    }
}
