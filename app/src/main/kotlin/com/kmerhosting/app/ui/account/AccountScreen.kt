package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalSettings
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.ThemeChoice
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Avatar
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.RadioMark
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.Switch
import com.kmerhosting.app.ui.components.TabTitle
import com.kmerhosting.app.ui.components.Value
import com.kmerhosting.app.ui.components.initials
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.AccountRoute
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.UnlockResult
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.shared.account.DevicesApi
import com.kmerhosting.shared.account.LanguageSync
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

/** First screen of the Account tab. A null value is not shown: unknown yet, or not allowed. */
data class AccountView(
    val name: String,
    val email: String,
    val photo: String? = null,
    val credit: String? = null,
    val theme: ThemeChoice = ThemeChoice.System,
    /** Null on a phone without any screen lock: the row has no use there. */
    val locked: Boolean? = null,
    val devices: Int? = null,
)

class AccountActions(
    val onProfile: () -> Unit = {},
    val onBilling: () -> Unit = {},
    val onLanguage: () -> Unit = {},
    val onTheme: () -> Unit = {},
    val onPreferences: () -> Unit = {},
    val onLock: (Boolean) -> Unit = {},
    val onDevices: () -> Unit = {},
    val onHelp: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

private val ThemeChoice.word get() = when (this) { ThemeChoice.System -> "System"; ThemeChoice.Light -> "Light"; ThemeChoice.Dark -> "Dark" }

@Composable
fun AccountScreen(view: AccountView, actions: AccountActions, onRefresh: (() -> Unit)? = null, refreshing: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) =
    Page(top = { TabTitle(t("Account")) }, tab = Tab.Account, gap = 10.dp, onRefresh = onRefresh, refreshing = refreshing, over = over) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Avatar(initials(view.name.ifBlank { view.email }), 56.dp, view.photo, 18)
            Column(Modifier.weight(1f)) {
                Txt(view.name.ifBlank { view.email }, size = 18, line = 24, weight = 600)
                if (view.name.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Small(view.email)
                }
            }
        }
        Rows(
            { Door(Carbon.UserProfile, t("Profile"), onClick = actions.onProfile) },
            { Door(Carbon.Wallet, t("Billing"), view.credit, actions.onBilling) },
        )
        Rows(
            { Door(Carbon.Language, t("Language"), I18n.language.native, actions.onLanguage) },
            { Door(Carbon.Light, t("Theme"), t(view.theme.word), actions.onTheme) },
            { Door(Carbon.Notification, t("Notifications"), onClick = actions.onPreferences) },
        )
        Rows(
            listOfNotNull<@Composable () -> Unit>(
                view.locked?.let { on ->
                    {
                        Item(t("Fingerprint unlock"), icon = Carbon.FingerprintRecognition, minHeight = 52.dp, lines = 2, role = Role.Switch, onClick = { actions.onLock(!on) }) {
                            Switch(on, t("Fingerprint unlock"), onChange = actions.onLock)
                        }
                    }
                },
                { Door(Carbon.Laptop, t("Connected devices"), view.devices?.toString(), actions.onDevices) },
            ),
        ) { it() }
        Rows(
            { Door(Carbon.Help, t("Help and legal"), onClick = actions.onHelp) },
            { Item(t("Sign out"), icon = Carbon.Logout, minHeight = 52.dp, onClick = actions.onSignOut) },
        )
    }

/** Row that opens a screen, with its current value. */
@Composable
private fun Door(icon: ImageVector, title: String, value: String? = null, onClick: () -> Unit) = Item(title, icon = icon, minHeight = 52.dp, onClick = onClick) {
    if (value != null) Value(value)
    Chevron()
}

@Composable
fun BoxScope.ThemeSheet(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit, onClose: () -> Unit) = Sheet(t("Theme"), onClose) {
    SheetRows(ThemeChoice.entries) { choice ->
        Item(
            t(choice.word), if (choice == ThemeChoice.System) t("Follows your phone") else null,
            minHeight = 56.dp, inset = 0.dp, titleWeight = 500, role = Role.RadioButton, onClick = { onSelect(choice) },
        ) { RadioMark(choice == selected) }
    }
}

@Composable
fun BoxScope.SignOutWindow(onConfirm: () -> Unit, onClose: () -> Unit) = Modal(
    t("Sign out?"), listOf(ModalButton(t("Cancel"), Kind.Outline, onClick = onClose), ModalButton(t("Sign out"), onClick = onConfirm)), onClose,
) { ModalText(t("The data saved on this phone will be erased. Your services are not affected.")) }

private enum class Above { Theme, SignOut }

@Composable
internal fun AccountPage() {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val state = accountState()
    val api = remember(kmer) { DevicesApi(kmer.backend, kmer.cache) }
    var devices by remember { mutableStateOf(api.saved()?.size) }
    var above by remember { mutableStateOf<Above?>(null) }

    suspend fun countDevices() {
        try {
            devices = api.load().size
        } catch (_: ApiError) {
            // The number is only a hint; the devices screen says what went wrong.
        }
    }
    LaunchedEffect(Unit) {
        launch { LanguageSync(kmer.prefs, kmer.account).send()?.let(kmer::keep) }
        countDevices()
    }

    // On somebody else's account, the person is still the one who signed in.
    val summary = state.data?.summary
    val member = summary?.member
    val email = kmer.sessions.session?.email.orEmpty()
    val view = AccountView(
        name = (if (member != null) member.fullName else summary?.profile?.fullName).orEmpty(),
        email = (if (member != null) member.email else summary?.profile?.email).orEmpty().ifBlank { email },
        photo = if (member != null) null else summary?.profile?.profilePhotoUrl,
        credit = summary?.takeIf { state.may(Permission.ViewBilling) }?.let { formats.money(it.credit.balanceMicros) },
        theme = settings.theme,
        locked = settings.locked.takeIf { it || platform.unlockAvailable() },
        devices = devices,
    )
    // Turning the lock off is asked too: otherwise an unlocked phone would be enough to remove it.
    fun lock(on: Boolean) {
        if (!platform.unlockAvailable()) return settings.lock(false)
        platform.unlock(t("Unlock KmerHosting"), t("Touch the fingerprint sensor")) { result ->
            when (result) {
                UnlockResult.Unlocked -> settings.lock(on)
                UnlockResult.Failed -> toasts.show(Mood.Error, t("Fingerprint not recognized."))
                UnlockResult.Cancelled -> Unit
            }
        }
    }
    AccountScreen(
        view,
        AccountActions(
            onProfile = { nav.open(AccountRoute.Profile) },
            onBilling = { nav.open(BillingRoute.Overview) },
            onLanguage = { nav.open(LanguageRoute) },
            onTheme = { above = Above.Theme },
            onPreferences = { nav.open(AccountRoute.Preferences) },
            onLock = ::lock,
            onDevices = { nav.open(DevicesRoute) },
            onHelp = { nav.open(HelpRoute) },
            onSignOut = { above = Above.SignOut },
        ),
        onRefresh = { scope.launch { launch { kmer.store.refresh() }; countDevices() } },
        refreshing = state.loading,
    ) {
        when (above) {
            Above.Theme -> ThemeSheet(settings.theme, { settings.chooseTheme(it); above = null }) { above = null }
            Above.SignOut -> SignOutWindow({ above = null; leave(kmer, settings, nav) }) { above = null }
            null -> Unit
        }
    }
}
