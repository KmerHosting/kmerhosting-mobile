package com.kmerhosting.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Avatar
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Logo
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SectionTitle
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.services.ServiceRow
import com.kmerhosting.app.ui.services.homeDetail
import com.kmerhosting.app.ui.services.serviceRoute
import com.kmerhosting.app.ui.theme.H1
import com.kmerhosting.app.ui.theme.Label
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.home.Alert
import com.kmerhosting.shared.home.Home

/** Somebody else's account that is open. [role] is null when it has no name of its own. */
data class MemberAccount(val name: String, val role: String?)

data class HomeView(
    /** "Hello, Aïcha", or the name of the account that is open. */
    val title: String = "",
    val initials: String = "",
    val photo: String? = null,
    /** Notifications belong to the owner of an account. */
    val bell: Boolean = true,
    val unread: Boolean = false,
    /** Time of the last answer, when the phone is offline. */
    val offlineSince: Long? = null,
    val member: MemberAccount? = null,
    /** Null while it loads, or when it [failed]. */
    val home: Home? = null,
    val failed: Boolean = false,
)

class HomeActions(
    val refresh: () -> Unit = {},
    val notifications: () -> Unit = {},
    val account: () -> Unit = {},
    val leave: () -> Unit = {},
    val services: () -> Unit = {},
    val renewals: () -> Unit = {},
    val open: (Service) -> Unit = {},
)

/** Rows on the home. The rest is one touch away, behind "View all". */
private const val ROWS = 5

@Composable
fun HomeScreen(view: HomeView, actions: HomeActions = HomeActions(), refreshing: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) =
    Page(top = { HomeBar(view, actions) }, tab = Tab.Home, padding = bodyPadding(view.home?.services?.isEmpty() ?: view.failed), onRefresh = actions.refresh, refreshing = refreshing, over = over) {
        if (view.offlineSince != null) OfflineNote(view.offlineSince)
        if (view.member != null) MemberBanner(view.member, actions.leave)
        val home = view.home
        when {
            home == null && view.failed -> Empty(
                Carbon.WarningAlt, t("Unable to load your services"), t("The service did not answer. Your servers are not affected."),
                Modifier.weight(1f), t("Try again"), Kind.Primary, actions.refresh,
            )
            home == null -> HomeSkeleton()
            home.services.isEmpty() -> {
                Greeting(view.title, t("No services yet"))
                NoServices(Modifier.weight(1f), actions.refresh)
            }
            else -> {
                Greeting(view.title, count(home))
                Alerts(home.alerts) { alert -> alert.service?.let(actions.open) ?: actions.renewals() }
                Tiles(home)
                Services(home, actions)
            }
        }
    }

/** An empty page is centered on the whole height; a list keeps some room under its last row. */
internal fun bodyPadding(empty: Boolean) = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (empty) 0.dp else 24.dp)

@Composable
fun NoServices(modifier: Modifier, onRefresh: () -> Unit) = Empty(
    Carbon.Application, t("Your services will appear here"), t("Servers, hosting, domains and email linked to your account show up automatically."),
    modifier, t("Refresh"), onClick = onRefresh,
)

@Composable
private fun HomeBar(view: HomeView, actions: HomeActions) = Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Logo(33.dp)
    Spacer(Modifier.weight(1f))
    if (view.bell) IconButton(Carbon.Notification, t("Notifications"), badge = view.unread, onClick = actions.notifications)
    Spacer(Modifier.width(10.dp))
    val label = t("Account")
    Avatar(view.initials, photo = view.photo, modifier = Modifier.tap(shape = CircleShape, onClick = actions.account).semantics { contentDescription = label })
}

@Composable
private fun Greeting(title: String, text: String) = Column {
    H1(title)
    Sub(text)
}

/** "4 services, 1 to watch". */
private fun count(home: Home): String {
    val total = home.services.size
    return when (val watch = home.toWatch) {
        0 -> tn(total, "1 service, running well", "{0} services, all running well")
        1 -> tn(total, "1 service, 1 to watch", "{0} services, 1 to watch")
        else -> t("{0} services, {1} to watch", total, watch)
    }
}

private val Alert.service: Service?
    get() = when (this) {
        is Alert.Suspended -> service
        is Alert.PaymentDue -> service
        is Alert.Expired -> service
        is Alert.Expiring -> service
        is Alert.Credit -> null
    }

@Composable
private fun Tiles(home: Home) {
    val tiles = listOfNotNull(
        home.creditMicros?.let { t("Account credit") to formats.money(it) },
        home.nextRenewal?.let { t("Next renewal") to formats.day(it) },
    )
    if (tiles.isNotEmpty()) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        tiles.forEach { (label, value) ->
            Panel(Modifier.weight(1f).fillMaxHeight()) {
                Label(label)
                Spacer(Modifier.height(4.dp))
                Txt(value, size = 20, line = 28, weight = 600)
            }
        }
    }
}

@Composable
private fun Services(home: Home, actions: HomeActions) = Column {
    SectionTitle(t("Your services"), t("View all"), actions.services)
    Rows(home.services.take(ROWS)) { line ->
        ServiceRow(line.service, line.state, homeDetail(line.service), if (serviceRoute(line.service) != null) ({ actions.open(line.service) }) else null)
    }
}
