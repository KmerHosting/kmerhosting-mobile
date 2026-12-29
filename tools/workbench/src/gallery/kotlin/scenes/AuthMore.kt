package scenes

import Scene
import com.kmerhosting.app.ui.auth.*
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t

private const val EMAIL = "aicha@agence.example"
private const val TYPED = "0123456789"
private val form = RegisterView(
    email = EMAIL, name = "Aïcha Nguemo", country = "cm", countryName = "Cameroon", calling = "+237", password = TYPED, confirm = TYPED,
)
private val countries = listOf(
    CountryRow("cm", "Cameroon", "237"), CountryRow("ca", "Canada", "1"), CountryRow("ci", "Côte d’Ivoire", "225"), CountryRow("ga", "Gabon", "241"),
    CountryRow("ng", "Nigeria", "234"), CountryRow("sn", "Senegal", "221"), CountryRow("fr", "France", "33"), CountryRow("be", "Belgium", "32"),
)

fun authMoreScenes() = listOf(
    Scene("2.14") { RegisterScreen(RegisterView()) },
    Scene("2.15") { RegisterFormScreen(form) },
    Scene("2.16") { Page({ TopBar(t("Create your account")) }, over = { CountrySheet(countries, "cm") }) { } },
    // Below the fields, the page keeps the newsletter and the terms of 2.15, left out of this board.
    Scene("2.17", ignore = listOf(626..822)) {
        RegisterFormScreen(form.copy(calling = "+234", callingWrong = true, phone = "6 70 00 00 00", passwordError = t("Add an uppercase letter and a symbol."), confirmError = t("Passwords do not match.")))
    },
    Scene("2.18") { CheckEmailScreen(sentTo(t("We sent a confirmation link to"), EMAIL, t("Open it to finish creating your account. Check your spam folder too.")), 42, t("Use a different email")) },
    Scene("2.19") { EmailConfirmedScreen() },
    Scene("2.20", keyboard = 229) { RecoverScreen(EMAIL, focused = true) },
    Scene("2.21") { CheckEmailScreen(sentTo(t("If an account uses this address, a recovery link is on its way:"), EMAIL), 58, t("Use another email")) },
    Scene("2.22") { NewPasswordScreen(EMAIL, TYPED, TYPED) },
    Scene("2.23") { PasswordChangedScreen() },
    Scene("2.24") { LinkExpiredScreen() },
    Scene("2.25", keyboard = 245) { CodeScreen("418") },
    Scene("2.26", keyboard = 245) { CodeScreen("418026", t("This code was not accepted. Enter the newest one.")) },
    Scene("2.27") { OfferUnlockScreen() },
    // The veil and the window are drawn by the phone.
    Scene("2.28", ignore = listOf(44..822)) { LockScreen() },
    Scene("2.29") { LockScreen(choices = true, failed = true) },
    Scene("2.32") { OfferNotificationsScreen() },
)
