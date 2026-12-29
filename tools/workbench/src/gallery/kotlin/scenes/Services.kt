package scenes

import NOW
import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TabTitle
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.services.FilterSheet
import com.kmerhosting.app.ui.services.ServiceList
import com.kmerhosting.app.ui.services.ServicesScreen
import com.kmerhosting.app.ui.services.ServicesView
import com.kmerhosting.app.ui.services.TypeChips
import com.kmerhosting.shared.account.LiveServer
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Summary
import com.kmerhosting.shared.services.ServiceFilter
import com.kmerhosting.shared.services.ServiceLine
import com.kmerhosting.shared.services.ServiceType
import com.kmerhosting.shared.services.select
import com.kmerhosting.shared.services.serviceLines
import com.kmerhosting.shared.store.AccountData

private fun lines(services: List<Service>, vararg live: Pair<String, String>): List<ServiceLine> =
    serviceLines(AccountData(Summary(services = services), live.map { (id, status) -> LiveServer("service:$id", status = status) }), NOW, formats::millis)

/** In the order of the approved screen; the app puts the next date first. */
private fun usual() = lines(
    listOf(
        service("1", "LXC VPS · vps-douala-01", "LXC VPS", "2027-01-11"), service("2", "LXC VPS · api-staging", "LXC VPS", "2027-01-20"),
        service("3", "agence-nguemo.com", "cPanel Shared Hosting", "2027-03-02"), service("4", "boutique-nguemo.cm", "Domain", "2027-01-04", auto = false),
        service("5", "agence-nguemo.com", "Domain", "2027-03-02"), service("6", "agence-nguemo.com", "Email Hosting", "2027-03-02"),
    ),
    "1" to "running", "2" to "stopped",
)

@Composable
private fun Usual(filter: ServiceFilter = ServiceFilter(), focused: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) {
    val left = usual().select(filter)
    ServicesScreen(ServicesView.Found(usual().filter { it in left }), filter, focused = focused, over = over)
}

fun servicesScenes() = listOf(
    Scene("4.1") { Usual() },
    Scene("4.2") { ServicesScreen(ServicesView.Loading) },
    Scene("4.3", keyboard = 229) { Usual(ServiceFilter(query = "agence"), focused = true) },
    Scene("4.4") { Usual(ServiceFilter(query = "ndokoti")) },
    Scene("4.5") { Usual(ServiceFilter(ServiceType.Domains)) },
    Scene("4.6") { Usual { FilterSheet(ServiceFilter(), { usual().select(it).size }, {}) {} } },
    Scene("4.7") {
        val all = lines(
            listOf(
                service("1", "shop-prod", "LXC VPS"), service("2", "cron-runner", "LXC VPS"), service("3", "kamga-sante.com", "cPanel Shared Hosting", status = "pending"),
                service("4", "kamga-sante.com", "Email Hosting", status = "past_due"), service("5", "old-blog", "LXC VPS", status = "suspended"),
                service("6", "nguemo-photo.com", "Domain", status = "expired"), service("7", "test-node", "LXC VPS"),
                service("8", "projet-2024.com", "cPanel Shared Hosting", status = "cancelled"), service("9", "demo-app", "LXC VPS", status = "terminated"),
            ),
            "1" to "deploying", "2" to "frozen", "7" to "failed",
        )
        Page({ TabTitle(t("Services")) { IconButton(Carbon.Filter, "") {} } }, Tab.Services) {
            TypeChips(ServiceType.All) {}
            ServiceList(all) {}
        }
    },
    Scene("4.8") {
        ServicesScreen(
            ServicesView.Found(
                lines(
                    listOf(
                        service("1", "association-des-commercants-de-new-bell.org", "Domain", "2027-01-04", auto = false),
                        service("2", "LXC VPS · production-api-gateway-europe-west-01", "LXC VPS", "2027-01-11"),
                        service("3", "cabinet-medical-saint-joseph-bafoussam.com", "cPanel Shared Hosting", "2027-03-02"),
                    ),
                    "2" to "running",
                ),
            ),
        )
    },
    Scene("4.9") { ServicesScreen(ServicesView.None) },
    Scene("4.10") { ServicesScreen(ServicesView.Failed) },
)
