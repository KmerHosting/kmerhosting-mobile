package scenes

import NOW
import Scene
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.billing.DocumentChoice
import com.kmerhosting.app.ui.billing.DocumentScreen
import com.kmerhosting.app.ui.billing.DocumentView
import com.kmerhosting.app.ui.billing.DocumentsScreen
import com.kmerhosting.app.ui.billing.OverviewScreen
import com.kmerhosting.app.ui.billing.OverviewSkeleton
import com.kmerhosting.app.ui.billing.OverviewView
import com.kmerhosting.app.ui.billing.PrivateBillingScreen
import com.kmerhosting.app.ui.billing.RenewalsScreen
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Toast
import com.kmerhosting.app.ui.components.ToastMessage
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.billing.BillingDocument
import com.kmerhosting.shared.billing.CreditEntry
import com.kmerhosting.shared.billing.DocumentFilter
import com.kmerhosting.shared.billing.RenewalPlan

private fun plan() = RenewalPlan.of(
    listOf(
        Renewal(name = "boutique-nguemo.cm", serviceType = "domain", renewsAt = "2027-01-04T06:00:00Z", autoRenew = true, renewalPriceUsd = 11.50),
        Renewal(name = "LXC VPS · vps-douala-01", serviceType = "lxc_vps", renewsAt = "2027-01-11T06:00:00Z", autoRenew = true, renewalPriceUsd = 4.99),
        Renewal(name = "LXC VPS · api-staging", serviceType = "lxc_vps", renewsAt = "2027-01-20T06:00:00Z", autoRenew = true, renewalPriceUsd = 4.99),
    ), NOW, formats::millis,
)

private val history = listOf(
    CreditEntry("1", "service_debit", -4_990_000, description = "Automatic renewal for vps-douala-01", createdAt = "2026-12-11T06:00:00Z"),
    CreditEntry("2", "manual_credit", 20_000_000, createdAt = "2026-12-09T06:00:00Z"),
    CreditEntry("3", "service_debit", -12_900_000, description = "Automatic renewal for agence-nguemo.com", createdAt = "2026-12-02T06:00:00Z"),
    CreditEntry("4", "service_refund", 1_990_000, description = "Refund: test-node", createdAt = "2026-11-28T06:00:00Z"),
)

// 9.1 is drawn without the alert although the same figures call for it in 9.3: its credit is raised here, not on the screen.
private fun overview(credit: Long = 18_400_000, debt: Long = 0, plan: RenewalPlan = plan()) = OverviewView(credit, debt, 12, plan, history)
private fun enough() = RenewalPlan(plan().due.map { it.copy(priceMicros = 1) }, plan().until)

private fun document(kind: String, number: String, day: String, amount: Long) = BillingDocument(number, kind, number, "lxc", "paid", amount, "", "2026-${day}T06:00:00Z")
private val documents = listOf(
    document("invoice", "INV-2026-004812", "12-11", 4_990_000), document("receipt", "RCP-2026-003977", "12-09", 20_000_000),
    document("invoice", "INV-2026-004590", "12-02", 12_900_000), document("credit_note", "CN-2026-000121", "11-28", 1_990_000),
    document("invoice", "INV-2026-004377", "11-11", 4_990_000), document("receipt", "RCP-2026-003512", "11-09", 10_000_000),
)
private val year = DocumentFilter(year = "2026")

private fun invoice() = DocumentView(
    "INV-2026-004812", t("Invoice"), "$4.99",
    listOf(t("Date") to "Dec 11, 2026", t("Status") to t("Paid"), t("Product") to t("LXC VPS"), t("Period") to t("1 month")), t("Renewal of {0}, {1}", "vps-douala-01", "Tiny 4G"),
)

fun billingScenes() = listOf(
    Scene("9.1") { OverviewScreen(overview(plan = enough())) },
    Scene("9.2") { OverviewSkeleton() },
    Scene("9.3") { OverviewScreen(overview()) },
    Scene("9.4") { OverviewScreen(overview(0, 4_990_000, RenewalPlan(plan().due.map { it.copy(priceMicros = null) }, plan().until))) },
    Scene("9.5") { RenewalsScreen(plan(), 18_400_000) },
    Scene("9.6") { DocumentsScreen(documents, year) },
    Scene("9.7") { DocumentsScreen(documents, year, DocumentChoice.Kind) },
    Scene("9.8") { DocumentsScreen(emptyList(), DocumentFilter()) },
    Scene("9.9") { DocumentsScreen(documents, year.copy(text = "hosting 2024")) },
    Scene("9.10") { DocumentScreen(invoice()) },
    Scene("9.11") { DocumentScreen(invoice(), preparing = true) },
    Scene("9.12") { DocumentScreen(invoice(), over = { Toast(ToastMessage(Mood.Error, t("Unable to open this document."), t("Try again")), 102.dp) }) },
    Scene("9.13") { PrivateBillingScreen("Studio Mballa") },
)
