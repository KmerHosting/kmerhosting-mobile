package scenes

import Scene
import com.kmerhosting.app.ui.notifications.NotificationsScreen
import com.kmerhosting.app.ui.notifications.NotificationsView
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.notifications.Event
import com.kmerhosting.shared.notifications.EventFilter

private const val TICKET = "7f21a9c4-0000-4000-8000-000000000001"
private val services = listOf(
    Service("service:d", "boutique-nguemo.cm", category = "Domain"),
    Service("service:v", "LXC VPS · vps-douala-01", category = "LXC VPS"),
)
private val events = listOf(
    Event(
        "1", "domain", occurredAt = "2026-12-29T09:24:00Z", type = "service_renewal_reminder",
        metadata = body("serviceId" to "d", "renewsAt" to "2027-01-04T06:00:00Z", "daysRemaining" to 6, "autoRenew" to false),
    ),
    Event("2", "dashboard", message = "Restore my site from yesterday", occurredAt = "2026-12-29T08:20:00Z", type = "support_reply", actionUrl = "/?view=support-requests&ticket=$TICKET"),
    Event(
        "3", "dashboard", "New sign-in", occurredAt = "2026-12-29T06:12:00Z", type = "new_sign_in",
        metadata = body("browser" to "Chrome", "device" to "Windows", "ip" to "203.0.113.7"),
    ),
    Event("4", "lxc", occurredAt = "2026-12-11T06:20:00Z", readAt = "read", type = "service_renewal_succeeded", metadata = body("serviceId" to "v", "chargeMicros" to 4_990_000)),
    Event("5", "billing", occurredAt = "2026-12-09T08:20:00Z", readAt = "read", type = "camerpay_topup_completed", metadata = body("amountMicros" to 20_000_000)),
)
private val list = NotificationsView(events, services = services)

private fun scene(number: String, view: NotificationsView) = Scene(number) { NotificationsScreen(view) }

/** 11.1 is drawn by Android itself. */
fun notificationsScenes() = listOf(
    scene("11.2", list),
    // The French page of the store.
    scene("11.2f", list.copy(events = events.map { if (it.id == "2") it.copy(message = "Restaurer mon site d’hier") else it })),
    scene("11.3", NotificationsView()),
    scene("11.4", NotificationsView(emptyList())),
    scene("11.5", NotificationsView(emptyList(), EventFilter.Unread)),
    scene("11.6", list.copy(selected = setOf("2", "3", "4"))),
    scene("11.7", list.copy(selected = setOf("2", "3", "4"), confirming = true)),
    scene("11.8", NotificationsView(failed = true)),
)
