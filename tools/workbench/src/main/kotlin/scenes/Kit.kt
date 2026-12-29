package scenes

import Scene
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.*
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.*

/** Shared parts of the design system, checked on a few approved screens. */
@Composable private fun svc() = Rows(
    { Item("vps-douala-01", "LXC VPS, renews Jan 11", Carbon.VirtualMachine) { Status("Running", kh.ok) } },
    { Item("api-staging", "LXC VPS, renews Jan 20", Carbon.VirtualMachine) { Status("Stopped", kh.off) } },
    { Item("agence-nguemo.com", "Shared hosting, renews Mar 2", Carbon.Application) { Status("Active", kh.ok) } },
    { Item("boutique-nguemo.cm", "Domain, expires Jan 4", Carbon.Earth) { Status("Expires soon", kh.warn) } },
    { Item("agence-nguemo.com", "Domain, renews Mar 2", Carbon.Earth) { Status("Active", kh.ok) } },
    { Item("agence-nguemo.com", "Email, renews Mar 2", Carbon.Email) { Status("Active", kh.ok) } },
)
@Composable private fun Services(over: @Composable BoxScope.() -> Unit = {}) = Page({ TabTitle("Services") { IconButton(Carbon.Filter, "Filter") {} } }, Tab.Services, over = over) {
    SearchField("", "Search a service") {}
    Chips(listOf("All", "VPS", "Hosting", "Domains", "Email"), 0) {}
    svc()
}
@Composable private fun Home(over: @Composable BoxScope.() -> Unit = {}) = Page({
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(33.dp); Spacer(Modifier.weight(1f)); IconButton(Carbon.Notification, "", badge = true) {}; Spacer(Modifier.width(10.dp)); Avatar("AN")
    }
}, Tab.Home, over = over) {
    Column { H1("Hello, Aïcha"); Sub("4 services, 1 to watch") }
    Note(Mood.Warn, "boutique-nguemo.cm expires on Jan 4", "Automatic renewal is off.", "View domain")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf("Account credit" to "$18.40", "Next renewal" to "Jan 11").forEach { (a, b) -> Panel(Modifier.weight(1f)) { Label(a); Spacer(Modifier.height(4.dp)); Txt(b, size = 20, line = 28, weight = 600) } } }
    Column { SectionTitle("Your services", "View all"); Rows(
        { Item("vps-douala-01", "LXC VPS, Tiny 4G", Carbon.VirtualMachine) { Status("Running", kh.ok) } },
        { Item("agence-nguemo.com", "Shared hosting", Carbon.Application) { Status("Active", kh.ok) } },
        { Item("boutique-nguemo.cm", "Domain name", Carbon.Earth) { Status("Expires soon", kh.warn) } },
        { Item("agence-nguemo.com", "Email, 6 mailboxes", Carbon.Email) { Status("Active", kh.ok) } },
    ) }
}
fun kitScenes() = listOf(
    Scene("4.1") { Services() },
    Scene("4.6") { Services { Sheet("Sort and filter", {}) {
        Small("Sort by", Modifier.padding(top = 4.dp, bottom = 2.dp))
        SheetRows(listOf("Next date", "Name", "Type")) { Item(it, titleWeight = 400, inset = 0.dp, minHeight = 56.dp) { RadioMark(it == "Next date") } }
        Small("Status", Modifier.padding(top = 16.dp, bottom = 2.dp))
        SheetRows(listOf("Active or running", "Needs attention", "Stopped", "Ended")) { Item(it, titleWeight = 400, inset = 0.dp, minHeight = 56.dp) { CheckMark(it != "Ended") } }
        ButtonPair(Modifier.padding(top = 16.dp)) { KhButton("Reset", Modifier.weight(1f), Kind.Outline) {}; KhButton("Show 6 services", Modifier.weight(1f)) {} }
    } } },
    Scene("3.2") { Home() },
    Scene("3.11") { Home { Toast(ToastMessage(Mood.Ok, "Update ready to install.", "Restart"), 102.dp) } },
    Scene("12.19") { Services { Modal("Sign out?", listOf(ModalButton("Cancel", Kind.Outline) {}, ModalButton("Sign out") {}), {}) { ModalText("The data saved on this phone will be erased. Your services are not affected.") } } },
    Scene("3.7") { Page(tab = Tab.Home, top = { TabTitle("") }) { Column { H1("Hello, Aïcha"); Sub("No services yet") }; Empty(Carbon.Application, "Your services will appear here", "Servers, hosting, domains and email linked to your account show up automatically.", Modifier.weight(1f), "Refresh") } },
)
