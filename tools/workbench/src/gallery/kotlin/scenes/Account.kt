package scenes

import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.ThemeChoice
import com.kmerhosting.app.ui.account.*
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Toast
import com.kmerhosting.app.ui.components.ToastMessage
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.shared.account.Alert
import com.kmerhosting.shared.account.DeletionStatus
import com.kmerhosting.shared.account.Device
import com.kmerhosting.shared.account.Profile.NotificationPreferences
import com.kmerhosting.shared.account.ProfileForm

private const val EMAIL = "aicha@agence.example"

@Composable private fun Home(name: String = "Aïcha Nguemo", over: @Composable BoxScope.() -> Unit = {}) =
    AccountScreen(AccountView(name, EMAIL, credit = formats.money(18_400_000), locked = true, devices = 3), AccountActions(), over = over)

private val form = ProfileForm("Aïcha Nguemo", "Agence Nguemo", "+237", "6 70 00 00 00")
@Composable private fun Form(view: ProfileView = ProfileView(form, "Aïcha Nguemo", EMAIL), focused: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) = ProfileScreen(view, focused = focused, over = over)

@Composable private fun BoxScope.Said(text: String, action: String? = null) = Toast(ToastMessage(Mood.Ok, text, action), 102.dp)

// The approved screens show a city in place of the address: same position, other word.
private const val WINDOWS = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
private const val IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
private val devices = listOf(
    Device("1", "2026-12-29T09:24:00Z", "KmerHosting/1.0.0 (Android 15; Pixel 8)", "Douala", true),
    Device("2", "2026-12-29T06:12:00Z", WINDOWS, "Douala"),
    Device("3", "2026-12-26T09:00:00Z", IPHONE, "Yaoundé"),
)

private val standard = Alert.entries.filter { it.standard }.toSet()
private val emails = NotificationPreferences(newsletter = true, marketingOffers = false)

private val rules = DeletionView(18_400_000)
// Created on December 20, 2026, deleted from February 18, 2027.
private val wait = DeletionWait(60, 1_797_750_000_000, 1_802_934_000_000)
private val blocked = listOf(
    DeletionStatus.Blocker("1", "LXC VPS · vps-douala-01", "lxc_vps"), DeletionStatus.Blocker("2", "agence-nguemo.com", "shared_hosting"),
    DeletionStatus.Blocker("3", "boutique-nguemo.cm", "domain"), DeletionStatus.Blocker("4", "agence-nguemo.com", "email_hosting"),
)

fun accountScenes() = listOf(
    Scene("12.1") { Home() },
    Scene("12.2") { Form() },
    Scene("12.3") { Form { PictureSheet(true, {}, {}, {}, {}) } },
    Scene("12.4", keyboard = 229) { Form(ProfileView(form.copy(name = "Aïcha Nguemo Mballa"), "Aïcha Nguemo", EMAIL, canSave = true), focused = true) },
    Scene("12.5") { Form(ProfileView(form.copy(code = "+234"), "Aïcha Nguemo", EMAIL, codeError = true, canSave = true)) },
    Scene("12.6") { Form { Said(t("Profile saved.")) } },
    Scene("12.7") { LanguageScreen("", "en", {}, {}) },
    Scene("12.8", "fr") { LanguageScreen("", "fr", {}, {}) { Said(t("The app is now in English."), t("Undo")) } },
    Scene("12.9", "fr") { Home() },
    Scene("12.10", "ar") { Home("عائشة نغيمو") },
    Scene("12.11") { Home { ThemeSheet(ThemeChoice.System, {}, {}) } },
    Scene("12.12") { DevicesScreen(devices) },
    Scene("12.13") { DevicesScreen(null) },
    Scene("12.14") { DevicesScreen(devices) { DeviceWindow("Safari on iPhone", false, {}, {}) } },
    Scene("12.15") { DevicesScreen(devices.dropLast(1)) { Said(t("{0} is signed out.", "Safari on iPhone")) } },
    Scene("12.16") { PreferencesScreen(true, standard, emails) },
    Scene("12.17") { PreferencesScreen(false, standard, emails) },
    Scene("12.18") { HelpScreen("1.0.0") },
    Scene("12.19") { Home { SignOutWindow({}, {}) } },
    Scene("12.20") { DeletionScreen(rules) },
    Scene("12.21") { DeletionScreen(DeletionView(services = blocked)) },
    Scene("12.22", keyboard = 229) { DeletionScreen(rules) { DeletionSheet("DEL", false, {}, {}, {}, focused = true) } },
    Scene("12.23") { DeletionScreen(rules) { DeletionSheet("DELETE", true, {}, {}, {}) } },
    Scene("12.24") { DeletedScreen(EMAIL) {} },
    Scene("12.27", "fr") { PreferencesScreen(true, standard, emails, late = true) },
    Scene("12.25") { DeletionScreen(rules.copy(wait = wait)) },
    Scene("12.26", "fr") { DeletionScreen(DeletionView(services = blocked.take(1), wait = wait)) },
    // The request is made, and waits for the 60th day.
    Scene("12.27") { DeletionScreen(rules.copy(wait = wait)) { DeletionSheet("DELETE", false, {}, {}, {}, wait = wait) } },
    Scene("12.28") { DeletionScreen(rules.copy(wait = wait.copy(asked = true))) },
    Scene("12.25f", "fr") { DeletionScreen(rules.copy(wait = wait)) },
    Scene("12.27f", "fr") { DeletionScreen(rules.copy(wait = wait)) { DeletionSheet("DELETE", false, {}, {}, {}, wait = wait) } },
    Scene("12.28f", "fr") { DeletionScreen(rules.copy(wait = wait.copy(asked = true))) },
    Scene("12.29") { DeletionScreen(DeletionView(services = blocked.take(1), wait = wait.copy(asked = true))) },
)
