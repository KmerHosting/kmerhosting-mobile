package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SectionTitle
import com.kmerhosting.app.ui.components.Switch
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.account.Alert
import com.kmerhosting.shared.account.AlertChoices
import com.kmerhosting.shared.account.Profile.NotificationPreferences
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

private val Alert.title get() = when (this) {
    Alert.Expirations -> "Expirations and renewals"
    Alert.Suspensions -> "Suspended services"
    Alert.Replies -> "Support replies"
    Alert.Orders -> "Orders and credit"
    Alert.Security -> "Security"
}

private val Alert.detail get() = when (this) {
    Alert.Expirations -> "Before a service expires, or if a renewal fails"
    Alert.Orders -> "Order recorded, credit added"
    Alert.Security -> "Always on"
    else -> null
}

/**
 * [allowed]: Android lets the app show notifications. [email] is null until the profile is known,
 * [sending] while a change is on its way.
 */
@Composable
fun PreferencesScreen(
    allowed: Boolean,
    wanted: Set<Alert>,
    email: NotificationPreferences?,
    sending: Boolean = false,
    /** The phone may stop the app in the background. */
    late: Boolean = false,
    onAllowBackground: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAlert: (Alert, Boolean) -> Unit = { _, _ -> },
    onEmail: (NotificationPreferences) -> Unit = {},
    over: @Composable BoxScope.() -> Unit = {},
) = Page(top = { TopBar(t("Notifications")) }, tab = Tab.Account, over = over) {
    if (!allowed) Note(
        Mood.Warn, t("Notifications are off on this phone"), t("Turn them on in Android settings to receive alerts."), t("Open settings"), onLink = onOpenSettings,
    )
    if (allowed && late) Note(
        Mood.Warn, t("Alerts can arrive late"), t("This phone stops apps to save its battery. In the settings of the app, allow it to run in the background."),
        t("Open settings"), onLink = onAllowBackground,
    )
    Column {
        SectionTitle(t("On this phone"))
        Rows(Alert.entries) { alert ->
            Choice(t(alert.title), alert.detail?.let { t(it) }, alert in wanted, allowed && alert != Alert.Security) { onAlert(alert, it) }
        }
    }
    val shown = email ?: NotificationPreferences(marketingOffers = false)
    val ready = email != null
    Column {
        SectionTitle(t("By email"))
        Rows(
            { Choice(t("Offers and promotions"), t("Promo codes and top-up bonuses"), shown.marketingOffers, ready) { if (!sending) onEmail(shown.copy(marketingOffers = it)) } },
            { Choice(t("Newsletter"), null, shown.newsletter, ready) { if (!sending) onEmail(shown.copy(newsletter = it)) } },
        )
    }
}

@Composable
private fun Choice(title: String, detail: String?, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) =
    Item(title, detail, lines = 3, role = Role.Switch, onClick = if (enabled) ({ onChange(!on) }) else null) { Switch(on, title, enabled, onChange) }

@Composable
internal fun PreferencesPage() {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val gate = rememberGate()
    val own = ownProfile()
    val choices = remember(kmer) { AlertChoices(kmer.prefs, kmer.sessions.session?.userId.orEmpty()) }
    var wanted by remember { mutableStateOf(Alert.entries.filter(choices::wants).toSet()) }
    // Shown at once; the server's answer replaces it, or the switch goes back.
    var sending by remember { mutableStateOf<NotificationPreferences?>(null) }
    // Read again when the customer comes back from the settings of the phone.
    val visible = platform.inForeground()
    val allowed = remember(visible) { platform.notificationsAllowed() }
    val late = remember(visible) { platform.stopsApps() }

    PreferencesScreen(
        allowed, wanted, sending ?: own.value?.notificationPreferences, sending != null,
        late = late, onAllowBackground = platform::openAppSettings, onOpenSettings = platform::openNotificationSettings,
        onAlert = { alert, on ->
            choices.choose(alert, on)
            wanted = if (on) wanted + alert else wanted - alert
        },
        onEmail = { choice ->
            gate.run {
                sending = choice
                scope.launch {
                    try {
                        // The server replaces the whole set: both are always sent.
                        val fields = mapOf("newsletter" to choice.newsletter, "marketingOffers" to choice.marketingOffers)
                        own.save(kmer.account.updateProfile(mapOf("notification_preferences" to fields)))
                    } catch (error: ApiError) {
                        toasts.show(Mood.Error, failure(error))
                    } finally {
                        sending = null
                    }
                }
            }
        },
    ) { OfflineWindow(gate) }
}
