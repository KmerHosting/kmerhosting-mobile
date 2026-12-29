package scenes

import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Toast
import com.kmerhosting.app.ui.components.ToastMessage
import com.kmerhosting.app.ui.domains.*
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.account.Tone
import com.kmerhosting.shared.domains.DnsDraft
import com.kmerhosting.shared.domains.DnsProblem
import com.kmerhosting.shared.domains.DnsProblems
import com.kmerhosting.shared.domains.DnsRecord
import com.kmerhosting.shared.domains.DnsType

private fun date(day: String) = formats.millis("${day}T12:00:00Z")

private fun domain(name: String, word: String, tone: Tone, expires: String, records: Int? = null, on: Boolean = true, soon: Boolean = false, phase: DomainPhase = DomainPhase.Live) =
    DomainView(name, ServiceState(word, tone, StatusGroup.Active), phase, date("2024-03-02"), date(expires), true, true, autoRenew = on, renewsSoon = soon, records = records, managed = true)

private fun active() = domain("agence-nguemo.com", "Active", Tone.Ok, "2027-03-02", 8)
private fun expiring() = domain("boutique-nguemo.cm", "Expires soon", Tone.Warn, "2027-01-04", 5, on = false, soon = true)

private val records = listOf(
    DnsRecord("A", "@", "203.0.113.60", 1800),
    DnsRecord("CNAME", "www", "agence-nguemo.com", 1800),
    DnsRecord("A", "app", "203.0.113.24", 1800),
    DnsRecord("MX", "@", "mail.agence-nguemo.com", 1800, 10, locked = true, email = true),
    DnsRecord("TXT", "@", "v=spf1 include:_spf.example ~all", 1800, locked = true, email = true),
    DnsRecord("TXT", "_dmarc", "v=DMARC1; p=quarantine", 1800),
    DnsRecord("AAAA", "@", "2001:db8:41::60", 1800),
    DnsRecord("CNAME", "shop", "stores.example.net", 1800),
)
private val app = records[2]
private val draft = DnsDraft(DnsType.A, "app")
private val filled = DnsDraft.of(app)

@Composable
private fun Edit(over: @Composable BoxScope.() -> Unit = {}) = RecordFormScreen(RecordFormView(filled, editing = true), over = over)

fun domainScenes() = listOf(
    Scene("7.1") { DomainOverviewScreen(active()) },
    Scene("7.2") { DomainOverviewScreen(expiring()) },
    Scene("7.3") { DomainOverviewScreen(expiring()) { TurnOnRenewal("boutique-nguemo.cm") } },
    Scene("7.4") {
        DomainOverviewScreen(domain("boutique-nguemo.cm", "Active", Tone.Ok, "2027-01-04", 5, soon = true)) { Toast(ToastMessage(Mood.Ok, t("Automatic renewal is on.")), 102.dp) }
    },
    Scene("7.5") { DomainOverviewScreen(domain("nguemo-photo.com", "Expired", Tone.Error, "2026-12-12", phase = DomainPhase.Expired)) },
    Scene("7.6") { DomainOverviewScreen(domain("kamga-sante.com", "Pending", Tone.Info, "2027-03-02", phase = DomainPhase.Transfer)) },
    Scene("7.7") { DnsScreen(DnsView(records)) },
    Scene("7.8") { DnsScreen(DnsView()) },
    Scene("7.9") { DnsScreen(DnsView(emptyList())) },
    Scene("7.10") { DnsScreen(DnsView(failed = true)) },
    Scene("7.11") { RecordFormScreen(RecordFormView(draft)) },
    Scene("7.12") { RecordFormScreen(RecordFormView(draft)) { TypeSheet(DnsType.entries, DnsType.A) } },
    Scene("7.13", keyboard = 229) { RecordFormScreen(RecordFormView(DnsDraft(DnsType.MX, "@", "mail.agence")), typing = true) },
    Scene("7.14") { RecordFormScreen(RecordFormView(draft.copy(value = "203.0.113"), problems = DnsProblems(value = DnsProblem.Ipv4))) },
    Scene("7.15") { RecordFormScreen(RecordFormView(filled, saving = true)) },
    Scene("7.16") { DnsScreen(DnsView(records)) { Toast(ToastMessage(Mood.Ok, savedSentence(1800)), 102.dp) } },
    Scene("7.17") { Edit() },
    Scene("7.18") { Edit { DeleteRecord(app) } },
    Scene("7.19") { DnsScreen(DnsView(records)) { RecordSheet(records[3]) } },
    Scene("7.20") { DnsScreen(DnsView(records, managed = false)) },
    Scene("7.21") { DnsScreen(DnsView(records, editable = false)) },
    Scene("7.22") { NameserversScreen("agence-nguemo.com", listOf("ns1.kmerhosting.com", "ns2.kmerhosting.com")) },
    // Same screens in other conditions: no approved picture, only looked at.
    Scene("7.1-ar", "ar") { DomainOverviewScreen(active()) },
    Scene("7.7-ar", "ar") { DnsScreen(DnsView(records)) },
    Scene("7.14-ar", "ar") { RecordFormScreen(RecordFormView(draft.copy(value = "203.0.113"), problems = DnsProblems(value = DnsProblem.Ipv4))) },
    Scene("7.19-ar", "ar") { DnsScreen(DnsView(records)) { RecordSheet(records[3]) } },
    Scene("7.2-de", "de", fontScale = 1.5f) { DomainOverviewScreen(expiring()) },
    Scene("7.7-de", "de", fontScale = 1.5f) { DnsScreen(DnsView(records, managed = false)) },
    Scene("7.17-de", "de", fontScale = 1.5f) { Edit { DeleteRecord(app) } },
    Scene("7.0-sk") { DomainSkeletonScreen() },
    Scene("7.11-ar", "ar") { RecordFormScreen(RecordFormView(draft)) },
)
