package scenes

import NOW
import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Toast
import com.kmerhosting.app.ui.home.AccountsSheet
import com.kmerhosting.app.ui.home.HomeScreen
import com.kmerhosting.app.ui.home.HomeView
import com.kmerhosting.app.ui.home.Me
import com.kmerhosting.app.ui.home.MemberAccount
import com.kmerhosting.app.ui.home.UpdateState
import com.kmerhosting.app.ui.home.updateMessage
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.shared.account.LiveServer
import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Summary
import com.kmerhosting.shared.account.TeamAccount
import com.kmerhosting.shared.home.homeOf
import com.kmerhosting.shared.store.AccountData

/** The account of the approved screens, as the server sends it. */
internal fun service(id: String, name: String, category: String, renews: String? = null, auto: Boolean = true, status: String = "active", plan: String? = null, kept: String? = null, mailboxes: Int? = null) =
    Service("service:$id", name, plan, status, category, renews?.let { "${it}T06:00:00+00:00" }, auto, dataKeptUntil = kept?.let { "${it}T06:00:00+00:00" }, mailboxes = mailboxes)

private val vps = service("vps", "LXC VPS · vps-douala-01", "LXC VPS", "2027-01-11", plan = "Tiny 4G")
private val site = service("site", "agence-nguemo.com", "cPanel Shared Hosting", "2027-03-02")
private val shop = service("shop", "boutique-nguemo.cm", "Domain", "2027-01-04", auto = false)
private val mail = service("mail", "agence-nguemo.com", "Email Hosting", "2027-03-02", mailboxes = 6)
private fun running(vararg ids: String) = ids.map { LiveServer("service:$it", status = "running") }
private fun price(service: Service, usd: Double) = Renewal(serviceId = service.uuid, renewsAt = service.renewsAt, autoRenew = service.autoRenew, renewalPriceUsd = usd, billingMonths = 12)

@Composable
private fun home(services: List<Service>, renewals: List<Renewal> = emptyList(), billing: Boolean = true) =
    homeOf(AccountData(Summary(credit = Summary.Credit(18_400_000), services = services), running("vps", "api", "web").filter { live -> services.any { it.id == live.serviceId && it.status == "active" } }, renewals), billing, NOW, formats::millis)

@Composable
private fun view(services: List<Service> = listOf(vps, site, shop, mail), unread: Boolean = true) = HomeView(t("Hello, {0}", "Aïcha"), "AN", unread = unread, home = home(services))

@Composable
private fun Usual(over: @Composable BoxScope.() -> Unit) = HomeScreen(view(), over = over)

fun homeScenes() = listOf(
    Scene("3.1") { HomeScreen(HomeView(initials = "AN")) },
    Scene("3.2") { HomeScreen(view()) },
    Scene("3.3", "fr") { HomeScreen(view()) },
    Scene("3.4", "ar") { HomeScreen(view().copy(title = "مرحبًا عائشة", initials = "عن")) },
    Scene("3.5") { HomeScreen(view(listOf(vps, site, shop.copy(autoRenew = true, renewsAt = "2027-03-04T06:00:00Z"), mail), unread = false)) },
    Scene("3.6") {
        val stopped = vps.copy(status = "suspended", dataKeptUntil = "2027-01-16T06:00:00Z")
        val ending = site.copy(autoRenew = false, renewsAt = "2027-01-20T06:00:00Z")
        val domain = shop.copy(autoRenew = true)
        val inbox = mail.copy(renewsAt = "2027-01-22T06:00:00Z")
        val services = listOf(stopped, ending, domain, inbox)
        HomeScreen(HomeView(t("Hello, {0}", "Aïcha"), "AN", unread = true, home = home(services, listOf(price(stopped, 5.99), price(ending, 29.0), price(domain, 9.99), price(inbox, 5.50)))))
    },
    Scene("3.7") { HomeScreen(view(emptyList(), unread = false)) },
    Scene("3.8") { HomeScreen(HomeView(initials = "AN", failed = true)) },
    Scene("3.9") { HomeScreen(view().copy(offlineSince = NOW - 26 * 60_000)) },
    Scene("3.10") { Usual { Toast(updateMessage(UpdateState.Available)!!, 102.dp) } },
    Scene("3.11") { Usual { Toast(updateMessage(UpdateState.Ready)!!, 102.dp) } },
    Scene("3.12") {
        val accounts = listOf(TeamAccount("a", "Studio Mballa", role = "technical"), TeamAccount("b", "Clinique Kamga", role = "viewer"))
        Usual { AccountsSheet(Me("AN", "aicha@agence.example"), accounts, null, {}) {} }
    },
    Scene("3.13") {
        val services = listOf(
            service("api", "LXC VPS · studio-api", "LXC VPS", plan = "Tiny 2G"), service("web", "LXC VPS · studio-web", "LXC VPS", plan = "Tiny 1G"),
            service("site", "studio-mballa.com", "cPanel Shared Hosting"),
        )
        HomeScreen(HomeView("Studio Mballa", "SM", bell = false, member = MemberAccount("Studio Mballa", t("Technical")), home = home(services, billing = false)))
    },
    Scene("3.14", fontScale = 1.3f) {
        val home = home(listOf(vps, site, shop, mail))
        HomeScreen(view().copy(home = home.copy(creditMicros = null, nextRenewal = null, services = home.services)))
    },
)
