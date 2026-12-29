package scenes

import NOW
import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Toast
import com.kmerhosting.app.ui.components.ToastMessage
import com.kmerhosting.app.ui.email.EmailScreen
import com.kmerhosting.app.ui.email.EmailView
import com.kmerhosting.app.ui.email.MailboxPasswordSheet
import com.kmerhosting.app.ui.email.MailboxScreen
import com.kmerhosting.app.ui.hosting.HostingScreen
import com.kmerhosting.app.ui.hosting.HostingView
import com.kmerhosting.app.ui.hosting.PanelSignInScreen
import com.kmerhosting.app.ui.hosting.PanelSignInView
import com.kmerhosting.app.ui.hosting.UsageState
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.email.Mailbox
import com.kmerhosting.shared.hosting.HostingUsage
import com.kmerhosting.shared.hosting.InvoiceCount
import com.kmerhosting.shared.hosting.PanelSignIn
import com.kmerhosting.shared.hosting.Quota
import com.kmerhosting.shared.hosting.ServiceDetails
import com.kmerhosting.shared.hosting.ServiceRecord

private const val GB = 1024.0 * 1024 * 1024

private fun service(status: String = "active", name: String = "agence-nguemo.com", category: String = "cPanel Shared Hosting", renews: String = "2027-03-02T09:00:00Z") = ServiceDetails(
    Service("service:1", "$category · $name", "Business", status, category, renews, autoRenew = true),
    ServiceRecord("1", "m1", status, "Business", "2026-03-02T09:00:00Z", null, renews, true, "2027-01-16T09:00:00Z", ServiceRecord.Details("cpanel")),
)

private fun usage(disk: Double = 3.2) = UsageState.Known(
    HostingUsage(Quota(disk * GB, 10 * GB), Quota(18 * GB, 100 * GB), Quota(6.0, 25.0), Quota(2.0, 10.0), NOW - 5 * 60_000),
)

private val hosting = HostingView(service(), usage(), NOW)
private val signIn = PanelSignIn("https://cpanel.agence-nguemo.com", "agencengu", true)

private fun email(status: String = "active", renews: String = "2027-03-02T09:00:00Z") = service(status, category = "Email Hosting", renews = renews)
private fun mailbox(name: String, used: Double?) = Mailbox(name, "m1", "$name@agence-nguemo.com", Quota(used?.times(GB), 10 * GB), imap = true, pop3 = false)
private val mailboxes = listOf(mailbox("contact", 9.3), mailbox("aicha", 4.1), mailbox("facturation", 1.2), mailbox("support", 2.8), mailbox("jean", .6), mailbox("stage", .1))
private val aicha = mailboxes[1]

@Composable
private fun BoxScope.Message(mood: Mood, text: String, action: String? = null) = Toast(ToastMessage(mood, text, action), 102.dp)

fun hostingScenes() = listOf(
    Scene("6.1") { HostingScreen(hosting) },
    Scene("6.2") { HostingScreen(HostingView()) },
    Scene("6.3") { HostingScreen(hosting.copy(opening = true)) },
    Scene("6.4") { HostingScreen(hosting) { Message(Mood.Error, t("Unable to open cPanel."), t("Try again")) } },
    Scene("6.5") { PanelSignInScreen(PanelSignInView(signIn)) },
    Scene("6.6") { PanelSignInScreen(PanelSignInView(signIn, password = "tG7#mPq2vLx9")) },
    Scene("6.7") { HostingScreen(hosting.copy(usage = usage(9.4))) },
    Scene("6.8") { HostingScreen(HostingView(service("pending", "kamga-sante.com"), now = NOW)) },
    Scene("6.9") { HostingScreen(HostingView(service("suspended", renews = "2026-12-20T09:00:00Z"), now = NOW)) },
    Scene("6.10") { HostingScreen(hosting.copy(usage = UsageState.Failed)) },
    Scene("6.11") { HostingScreen(HostingView(service("cancelled", "projet-2024.com"), now = NOW, invoices = InvoiceCount(4, false))) },
)

fun emailScenes() = listOf(
    Scene("8.1") { EmailScreen(EmailView(email(), mailboxes, 10, now = NOW)) },
    Scene("8.2") { EmailScreen(EmailView()) },
    Scene("8.3") { EmailScreen(EmailView(email(), emptyList(), 10, now = NOW)) },
    Scene("8.4") { EmailScreen(EmailView(email(), failed = true, now = NOW)) },
    Scene("8.5") { MailboxScreen(aicha) },
    Scene("8.6") { MailboxScreen(mailboxes[0]) },
    Scene("8.7", keyboard = 229) { MailboxScreen(aicha) { MailboxPasswordSheet(aicha.email, "", {}, focused = true) } },
    Scene("8.8") { MailboxScreen(aicha) { MailboxPasswordSheet(aicha.email, "123456", {}, t("Use at least 10 characters.")) } },
    Scene("8.9") { MailboxScreen(aicha) { Message(Mood.Ok, t("Mailbox password changed.")) } },
    Scene("8.10") { EmailScreen(EmailView(email("suspended", "2026-12-20T09:00:00Z"), mailboxes, 10, now = NOW)) },
)
