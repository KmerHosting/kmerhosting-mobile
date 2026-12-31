package com.kmerhosting.shared.vps

import kotlin.time.Instant

/** What a line of the history is about: gives its icon. */
enum class ActivityKind { Start, Restart, Freeze, Stop, Password, Snapshot, Reinstall, Terminal, Access, Domain, Renewal, Suspended, Cancellation, Traffic, Other }

/** Who acted. The words belong to the screen. */
sealed interface ActivityAuthor {
    /** The person who holds the account: "You" for them, "Owner" for a team member. */
    data object Owner : ActivityAuthor
    data class Member(val email: String) : ActivityAuthor
    data object Billing : ActivityAuthor
    data object Platform : ActivityAuthor
}

/** [title] is an English sentence of the app, or the server's own one when it is unknown ([known] is false). */
data class VpsActivity(
    val id: String,
    val at: String?,
    val kind: ActivityKind,
    val title: String,
    val author: ActivityAuthor,
    val failed: Boolean = false,
    /** Name of a snapshot, of a domain or of a system. */
    val subject: String? = null,
    /** Still running (KVM). */
    val pending: Boolean = false,
    val known: Boolean = true,
)

/** Turns the server's history into the lines of the app. Newest first, as received. */
object VpsHistory {
    fun of(events: List<VpsEvent>): List<VpsActivity> {
        val lines = mutableListOf<VpsActivity>()
        events.forEachIndexed { index, event ->
            if (hidden(event, events, index)) return@forEachIndexed
            val line = line(event)
            // A member's request is written just before its result: one line, with the member's name.
            val asked = if (event.memberEmail == null) request(event, line, events, index) else null
            lines += if (asked != null) line.copy(author = ActivityAuthor.Member(asked)) else line
        }
        return lines
    }

    private fun hidden(event: VpsEvent, events: List<VpsEvent>, index: Int): Boolean = when {
        event.message.startsWith("Web terminal ticket issued") -> true
        // The end of a restore or of a reinstall says enough.
        event.message.startsWith("Snapshot restore started") -> events.take(index).any { it.message == "Snapshot restored" || it.message == "Snapshot restore failed" }
        event.message.startsWith("Operating system reinstall started") -> events.take(index).any { it.message.startsWith("Operating system reinstalled") || it.message == "Operating system reinstall failed" }
        // The result of this request is on the line above it.
        event.memberEmail != null -> {
            val asked = asked(event)
            asked != null && events.take(index).asReversed().take(MERGE_LINES).any { it.memberEmail == null && asked == requestOf(it.message) && near(event, it) }
        }
        else -> false
    }

    /** E-mail of the member whose request gave [event]. */
    private fun request(event: VpsEvent, line: VpsActivity, events: List<VpsEvent>, index: Int): String? {
        if (line.author != ActivityAuthor.Owner) return null
        val action = requestOf(event.message) ?: return null
        return events.drop(index + 1).take(MERGE_LINES).firstOrNull { it.memberEmail != null && asked(it) == action && near(it, event) }?.memberEmail
    }

    private fun asked(event: VpsEvent) = event.message.substringAfter("(team member): ", "").takeIf { it.isNotEmpty() }

    /** Words the server uses for a member's request that ends with [message]. */
    private fun requestOf(message: String): String? = when {
        message.startsWith("Instance ") -> "server " + message.removePrefix("Instance ").substringBefore(' ')
        message == "Snapshot created" -> "snapshot creation"
        message == "Snapshot deleted" -> "snapshot deletion"
        message == "Snapshot restored" || message.startsWith("Snapshot restore") -> "snapshot restore"
        message.startsWith("Operating system rein") -> "server reinstall"
        message.startsWith("Root password changed") -> "root password change"
        message.startsWith("Web terminal opened") -> "terminal"
        message == "SSH key added" -> "SSH key addition"
        message == "SSH key removed" -> "SSH key removal"
        message == "Linux user created" -> "Linux user creation"
        message.startsWith("Cancellation scheduled") -> "server cancellation"
        message == "Scheduled cancellation removed" -> "server cancellation withdrawn"
        else -> null
    }

    private fun line(event: VpsEvent): VpsActivity {
        if (event.source != null) return job(event)
        val text = event.message
        val owner = event.memberEmail?.let(ActivityAuthor::Member) ?: ActivityAuthor.Owner
        fun row(kind: ActivityKind, title: String, failed: Boolean = false, author: ActivityAuthor = owner, subject: String? = null) =
            VpsActivity(event.id, event.createdAt, kind, title, author, failed, subject)

        val power = Regex("Instance (start|restart|freeze|stop) (completed|failed)").matchEntire(text)
        if (power != null) return power(event, power.groupValues[1], power.groupValues[2] == "failed", owner)
        return when {
            text.startsWith("Root password changed") -> row(ActivityKind.Password, "Root password changed")
            text == "Snapshot created" || text == "Snapshot deleted" || text == "Snapshot restored" -> row(ActivityKind.Snapshot, text, subject = event.snapshot)
            text == "Snapshot restore started" -> row(ActivityKind.Snapshot, "Snapshot restore started", subject = event.snapshot)
            text == "Snapshot restore failed" -> row(ActivityKind.Snapshot, "Snapshot restore", failed = true, subject = event.snapshot)
            text.startsWith("Operating system reinstall started") -> row(ActivityKind.Reinstall, "Operating system reinstall started", subject = event.to)
            text.startsWith("Operating system reinstalled") -> row(ActivityKind.Reinstall, "Operating system reinstalled", subject = event.to)
            text == "Operating system reinstall failed" -> row(ActivityKind.Reinstall, "Operating system reinstall", failed = true, subject = event.to)
            text.startsWith("Web terminal opened") -> row(ActivityKind.Terminal, "Terminal opened")
            text.startsWith("Web terminal closed") -> row(ActivityKind.Terminal, "Terminal closed")
            text == "SSH key added" || text == "SSH key removed" || text == "Linux user created" -> row(ActivityKind.Access, text)
            text.startsWith("Web domain ") && text.endsWith(" activated") -> row(ActivityKind.Domain, "Domain activated", subject = event.domain)
            text.startsWith("Web domain ") && text.endsWith(" removed") -> row(ActivityKind.Domain, "Domain removed", subject = event.domain)
            text.startsWith("Web domain ") && text.endsWith(" routing updated") -> row(ActivityKind.Domain, "Domain updated", subject = event.domain)
            text.startsWith("Web domain ") && text.endsWith(" setup failed") -> row(ActivityKind.Domain, "Domain setup", failed = true, subject = event.domain)
            text.startsWith("Server renewed") -> row(ActivityKind.Renewal, "Renewed", author = ActivityAuthor.Billing)
            text.startsWith("Renewal failed") -> row(ActivityKind.Renewal, "Renewal", failed = true, author = ActivityAuthor.Billing)
            text.startsWith("Server suspended") -> row(ActivityKind.Suspended, "Suspended", author = ActivityAuthor.Billing)
            text.startsWith("Server cancelled") -> row(ActivityKind.Cancellation, "Cancelled", author = ActivityAuthor.Billing)
            text.startsWith("Free VPS inactive") || text.startsWith("Free VPS stopped") -> row(ActivityKind.Suspended, "Stopped", author = ActivityAuthor.Billing)
            text == "Free VPS reactivated" || text == "Free VPS started again" -> row(ActivityKind.Start, "Started")
            text.startsWith("Cancellation scheduled") -> row(ActivityKind.Cancellation, "Cancellation scheduled")
            text == "Scheduled cancellation removed" -> row(ActivityKind.Cancellation, "Cancellation removed")
            text.startsWith("Next renewals changed to") -> row(ActivityKind.Renewal, "Renewal period changed")
            text.startsWith("Monthly traffic quota reached") -> row(ActivityKind.Traffic, "Monthly traffic quota reached", author = ActivityAuthor.Platform)
            text.startsWith("Monthly traffic quota reset") -> row(ActivityKind.Traffic, "Monthly traffic quota reset", author = ActivityAuthor.Platform)
            event.memberEmail != null -> request(event, owner)
            else -> VpsActivity(event.id, event.createdAt, ActivityKind.Other, text, owner, event.level == "error", known = false)
        }
    }

    /** A member's request whose result is not known: the action itself is named. */
    private fun request(event: VpsEvent, author: ActivityAuthor): VpsActivity {
        val (kind, title) = when (val action = asked(event)) {
            "server start" -> ActivityKind.Start to "Start"
            "server restart" -> ActivityKind.Restart to "Restart"
            "server freeze" -> ActivityKind.Freeze to "Freeze"
            "server stop" -> ActivityKind.Stop to "Stop"
            "terminal" -> ActivityKind.Terminal to "Terminal"
            "root password change" -> ActivityKind.Password to "Change root password"
            else -> return VpsActivity(event.id, event.createdAt, ActivityKind.Other, action.orEmpty().replaceFirstChar { it.uppercase() }, author, known = false)
        }
        return VpsActivity(event.id, event.createdAt, kind, title, author)
    }

    private fun power(event: VpsEvent, action: String, failed: Boolean, author: ActivityAuthor, pending: Boolean = false): VpsActivity {
        val done = !failed && !pending
        val (kind, title) = when (action) {
            "start" -> ActivityKind.Start to if (done) "Started" else "Start"
            "restart" -> ActivityKind.Restart to if (done) "Restarted" else "Restart"
            "freeze" -> ActivityKind.Freeze to if (done) "Frozen" else "Freeze"
            else -> ActivityKind.Stop to if (done) "Stopped" else "Stop"
        }
        return VpsActivity(event.id, event.createdAt, kind, title, author, failed, pending = pending)
    }

    /** KVM: a job names its action and its author with one word each. */
    private fun job(event: VpsEvent): VpsActivity {
        val author = when {
            event.source == "user" -> ActivityAuthor.Owner
            event.source.orEmpty().contains("bill") || event.source.orEmpty().contains("renew") -> ActivityAuthor.Billing
            else -> ActivityAuthor.Platform
        }
        val failed = event.outcome == "failed"
        val pending = event.outcome == "queued" || event.outcome == "running"
        return when (event.message) {
            "start", "restart" -> power(event, event.message, failed, author, pending)
            "stop", "shutdown" -> power(event, "stop", failed, author, pending)
            "cancel" -> VpsActivity(event.id, event.createdAt, ActivityKind.Cancellation, "Cancellation", author, failed, pending = pending)
            else -> VpsActivity(event.id, event.createdAt, ActivityKind.Other, event.message.replaceFirstChar { it.uppercase() }, author, failed, pending = pending, known = false)
        }
    }

    private fun near(request: VpsEvent, result: VpsEvent): Boolean {
        fun seconds(event: VpsEvent) = event.createdAt?.let { runCatching { Instant.parse(it).epochSeconds }.getOrNull() }
        val asked = seconds(request) ?: return false
        return (seconds(result) ?: return false) - asked in 0..MERGE_SECONDS
    }

    private const val MERGE_LINES = 3
    private const val MERGE_SECONDS = 300
}
