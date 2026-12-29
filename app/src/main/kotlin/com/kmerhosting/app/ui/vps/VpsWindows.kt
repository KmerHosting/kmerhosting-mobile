package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.PowerAction
import com.kmerhosting.shared.vps.VpsSession
import com.kmerhosting.shared.vps.can
import com.kmerhosting.shared.vps.usable

/** The other actions, only those that the server accepts now and that the person may ask. */
@Composable
fun BoxScope.VpsMenu(view: VpsView, actions: VpsActions, onClose: () -> Unit) {
    val vps = view.vps
    val open = view.work == null
    class Entry(val icon: ImageVector, val title: String, val detail: String?, val act: () -> Unit)
    val entries = buildList {
        if (open && view.rights.manage && vps.can(PowerAction.Freeze)) add(Entry(Carbon.Snowflake, t("Freeze"), t("Pause the server and keep its memory")) { actions.power(PowerAction.Freeze) })
        if (open && view.rights.access && vps.acceptsPassword && (vps.accepted != null || vps.status == "running") && vps.usable) add(Entry(Carbon.Password, t("Change root password"), null, actions.password))
        if (open && view.rights.manage && vps.usable) add(Entry(Carbon.Camera, t("Create a snapshot"), null, actions.snapshots))
        add(Entry(Carbon.RecentlyViewed, t("Activity"), null, actions.history))
        add(Entry(Carbon.Chat, t("Get help with this server"), null, actions.support))
    }
    Sheet(vps.hostname, onClose) {
        SheetRows(entries) { entry ->
            Item(entry.title, entry.detail, entry.icon, inset = 0.dp, minHeight = 56.dp, onClick = {
                onClose()
                entry.act()
            })
        }
    }
}

/** Restarting and stopping interrupt what the server is doing: the customer confirms. */
@Composable
fun BoxScope.VpsConfirm(action: PowerAction, name: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    val stop = action == PowerAction.Stop
    Modal(
        t(if (stop) "Stop {0}?" else "Restart {0}?", name),
        listOf(ModalButton(t("Cancel"), Kind.Outline, onClick = onClose), ModalButton(t(if (stop) "Stop" else "Restart"), if (stop) Kind.Danger else Kind.Primary, onClick = onConfirm)),
        onClose,
    ) { ModalText(t(if (stop) "Services inside the server will be unavailable until you start it again." else "The operating system and running services will restart.")) }
}

/** An action asked without a network: nothing is kept to be sent later. */
@Composable
fun BoxScope.VpsOffline(onRetry: () -> Unit, onClose: () -> Unit) = Modal(
    t("You are offline"),
    listOf(ModalButton(t("Close"), Kind.Outline, onClick = onClose), ModalButton(t("Try again"), onClick = onRetry)),
    onClose,
) { ModalText(t("This action needs a connection. Nothing was sent.")) }

/** In place of the page when there is nothing to show. Fills the height that is left. */
@Composable
fun ColumnScope.VpsProblem(error: ApiError, onRetry: () -> Unit) {
    val nav = LocalNavigator.current
    val whole = Modifier.weight(1f)
    when {
        error.offline -> Empty(Carbon.WifiOff, t("You are offline"), t("Check your connection. The app opens as soon as you are back online."), whole, t("Try again"), onClick = onRetry)
        error.status == 404 -> Empty(Carbon.Search, t("Service not found"), t("It was removed, or it belongs to another account."), whole, t("Back to services")) { nav.openIn(Tab.Services) }
        error.status == 403 && error.code != VpsSession.REFUSED ->
            Empty(Carbon.Locked, t("Access denied"), t("Your account is not allowed to open this page."), whole, t("Back to home")) { nav.openIn(Tab.Home) }
        else -> Empty(Carbon.WarningAlt, t("Something went wrong"), t("The page could not be displayed. Try again in a moment."), whole, t("Try again"), Kind.Primary, onRetry)
    }
}
