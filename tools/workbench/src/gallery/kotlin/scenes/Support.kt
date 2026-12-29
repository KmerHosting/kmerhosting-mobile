package scenes

import Scene
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.app.ui.support.About
import com.kmerhosting.app.ui.support.NewTicketScreen
import com.kmerhosting.app.ui.support.NewTicketSheet
import com.kmerhosting.app.ui.support.NewTicketView
import com.kmerhosting.app.ui.support.RatingView
import com.kmerhosting.app.ui.support.SubmittedScreen
import com.kmerhosting.app.ui.support.TicketScreen
import com.kmerhosting.app.ui.support.TicketView
import com.kmerhosting.app.ui.support.TicketWindow
import com.kmerhosting.app.ui.support.TicketsScreen
import com.kmerhosting.app.ui.support.TicketsView
import com.kmerhosting.shared.support.Attachment
import com.kmerhosting.shared.support.Message
import com.kmerhosting.shared.support.Ticket

private fun ticket(id: String, reference: String, subject: String, status: String, at: String, priority: String = "medium") =
    Ticket(id, reference, "support@kmerhosting.com", subject, status, at, at, at, "staff", priorityCode = priority)
private val restore = ticket("1", "KH-7F21A9C4", "Restore my site from yesterday", "answered", "2026-12-29T08:20:00Z", "high")
private val tickets = listOf(
    restore,
    ticket("2", "KH-3B90D1E8", "Move my domain to KmerHosting", "in_progress", "2026-12-27T08:20:00Z"),
    ticket("3", "KH-A2C4417B", "Invoice with my company name", "customer_reply", "2026-12-22T08:20:00Z"),
    ticket("4", "KH-91E0B6F2", "Slow site in the evening", "closed", "2026-12-03T08:20:00Z", "low"),
)

private val form = NewTicketView(
    services = listOf(About("1", "vps-douala-01")), about = "1", subject = "Restore my site from yesterday",
    message = "Hello, my site has shown an error since this morning. Can you restore yesterday’s version?",
)
private val picture = PickedFile("error-page.png", "image/png", ByteArray(420 * 1024))
private val files = listOf(picture, PickedFile("access.log.pdf", "application/pdf", ByteArray(1_258_291)), PickedFile("video.pdf", "application/pdf", ByteArray(0)))

private val first = Message("1", "customer", null, "Hello, my site has shown an error since this morning. Can you restore yesterday’s version?", "2026-12-29T07:41:00Z", listOf(Attachment("f", "error-page.png")))
private val answer = Message("2", "staff", null, "Hello Aïcha, yesterday’s version is back online. Can you check your home page?", "2026-12-29T08:20:00Z")
private val thanks = Message("3", "customer", null, "Thank you, everything works.", "2026-12-29T08:34:00Z")
private val open = TicketView(restore, listOf(first, answer))
private val closed = TicketView(restore.copy(status = "closed"), listOf(answer, thanks))

private fun tickets(number: String, view: TicketsView) = Scene(number) { TicketsScreen(view) }
private fun new(number: String, view: NewTicketView) = Scene(number) { NewTicketScreen(view) }
private fun thread(number: String, view: TicketView) = Scene(number) { TicketScreen(view) }

fun supportScenes() = listOf(
    tickets("10.1", TicketsView(tickets, unread = setOf("1"))),
    tickets("10.2", TicketsView()),
    tickets("10.3", TicketsView(emptyList())),
    tickets("10.4", TicketsView(tickets, search = "refund")),
    tickets("10.5", TicketsView(failed = true)),
    new("10.6", form),
    new("10.7", form.copy(sheet = NewTicketSheet.Department)),
    new("10.8", form.copy(subject = "Hi", message = "Help", subjectError = "Subject must be at least 3 characters.", messageError = "Message must be at least 10 characters.")),
    new("10.9", form.copy(files = files)),
    new("10.10", form.copy(files = listOf(picture), sending = true)),
    Scene("10.11") { SubmittedScreen("KH-7F21A9C4") },
    thread("10.12", open),
    Scene("10.13", keyboard = 229) { TicketScreen(TicketView(restore, listOf(answer), reply = "Thank you, everything works. One last question: how can I avoid this next time?"), focused = true) },
    thread("10.14", open.copy(unsent = "Thank you, everything works.")),
    thread("10.15", open.copy(window = TicketWindow.Menu)),
    thread("10.16", open.copy(window = TicketWindow.Close)),
    thread("10.17", closed.copy(rating = RatingView())),
    thread("10.18", closed.copy(messages = listOf(thanks), rating = RatingView(true, "Quick and clear answer."))),
    thread("10.19", closed.copy(rating = RatingView(true, done = true))),
    new("10.90", form.copy(sheet = NewTicketSheet.Priority)),
    Scene("10.91", "de") { TicketsScreen(TicketsView(tickets)) },
    Scene("10.92", "ta") { TicketScreen(open) },
    Scene("10.93", "ar") { TicketsScreen(TicketsView(tickets)) },
    // The French page of the store.
    tickets("10.1f", TicketsView(tickets.zip(listOf("Restaurer mon site d’hier", "Transférer mon domaine", "Facture au nom de ma société", "Site lent le soir")) { one, words -> one.copy(subject = words) }, unread = setOf("1"))),
)
