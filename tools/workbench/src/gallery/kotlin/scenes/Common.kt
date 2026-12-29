package scenes

import NOW
import Scene
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.common.AccessRemovedModal
import com.kmerhosting.app.ui.common.ErrorPage
import com.kmerhosting.app.ui.common.ForbiddenPage
import com.kmerhosting.app.ui.common.NotFoundPage
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.common.OfflineModal
import com.kmerhosting.app.ui.common.TooManyAttemptsPage
import com.kmerhosting.app.ui.components.*
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.*

/** The home behind the shared windows: only a background here, its real code is in its own area. */
@Composable private fun Behind(german: Boolean = false, short: Boolean = false, bell: Boolean = true, over: @Composable BoxScope.() -> Unit = {}) = Page({
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(33.dp); Spacer(Modifier.weight(1f)); IconButton(Carbon.Notification, "", badge = bell) {}; Spacer(Modifier.width(10.dp)); Avatar("AN")
    }
}, Tab.Home, over = over) {
    fun s(en: String, de: String) = if (german) de else en
    Column { H1(s("Hello, Aïcha", "Hallo, Aïcha")); Sub(s("4 services, 1 to watch", "4 Dienste, 1 benötigt Ihre Aufmerksamkeit")) }
    if (!short) Note(Mood.Warn, s("boutique-nguemo.cm expires on Jan 4", "boutique-nguemo.cm läuft am 4. Januar ab"), s("Automatic renewal is off.", "Die automatische Verlängerung ist deaktiviert."), s("View domain", "Domain anzeigen"))
    if (german) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("Kontoguthaben" to "18,40 $", "Nächste Verlängerung" to "11. Jan.").forEach { (a, b) -> Panel(Modifier.weight(1f)) { Label(a); Spacer(Modifier.height(4.dp)); Txt(b, size = 20, line = 28, weight = 600) } }
    }
    Rows(listOfNotNull(
        listOf("vps-douala-01", s("LXC VPS, Tiny 4G", "LXC-VPS, Tiny 4G"), s("Running", "In Betrieb")),
        listOf("agence-nguemo.com", s("Shared hosting", "Shared Hosting"), s("Active", "Aktiv")),
        listOf("boutique-nguemo.cm", s("Domain name", "Domainname"), s("Expires soon", "Läuft bald ab")).takeIf { !short },
        listOf("agence-nguemo.com", s("Email, 6 mailboxes", "E-Mail, 6 Postfächer"), s("Active", "Aktiv")).takeIf { !short },
    ).withIndex().toList()) { (i, row) ->
        Item(row[0], row[1], listOf(Carbon.VirtualMachine, Carbon.Application, Carbon.Earth, Carbon.Email)[i]) { Status(row[2], if (i == 2) kh.warn else kh.ok) }
    }
}

fun commonScenes() = listOf(
    Scene("13.1") { NotFoundPage() },
    Scene("13.2") { ForbiddenPage() },
    Scene("13.3") { ErrorPage(Tab.Services) {} },
    Scene("13.4") {
        Page({ TopBar() }, Tab.Services, PaddingValues(horizontal = 16.dp), over = { OfflineModal({}) {} }) {
            Row(Modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(kh.l1, RoundedCornerShape(16.dp)), Alignment.Center) { Icon(Carbon.VirtualMachine, 28.dp, kh.t2) }
                Column { Txt("vps-douala-01", size = 18, line = 24, weight = 600); Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(12.dp)) { Status("Running", kh.ok); Small("Tiny 4G") } }
            }
            OfflineLine(NOW - 26 * 60_000)
        }
    },
    Scene("13.5") { Behind { Toast(ToastMessage(Mood.Ok, t("You are back online.")), 102.dp) } },
    Scene("13.6") { TooManyAttemptsPage(4) {} },
    Scene("13.7") { Behind(short = true, bell = false) { AccessRemovedModal("Studio Mballa") {} } },
    Scene("13.8", "de") { Behind(german = true) },
)
