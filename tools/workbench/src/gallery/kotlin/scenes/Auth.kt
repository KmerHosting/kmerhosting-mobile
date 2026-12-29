package scenes

import NOW
import Scene
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.auth.LanguagePanel
import com.kmerhosting.app.ui.auth.SignInScreen
import com.kmerhosting.app.ui.auth.SignInView
import com.kmerhosting.app.ui.auth.SuspendedScreen
import com.kmerhosting.app.ui.auth.TooManyAttemptsScreen
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.opening.MaintenanceScreen
import com.kmerhosting.app.ui.opening.NoNetworkScreen
import com.kmerhosting.app.ui.opening.OpeningScreen
import com.kmerhosting.app.ui.opening.UpdateRequiredScreen
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.format.Language

private val filled = SignInView("aicha@agence.example", "0123456789")

/** Drawn by Cloudflare in the app. */
@Composable
private fun CloudflareBox() = Row(
    Modifier.fillMaxWidth().height(64.dp).border(1.dp, kh.field, RoundedCornerShape(12.dp)).padding(horizontal = 17.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(24.dp).border(1.5.dp, kh.t2, RoundedCornerShape(5.dp)))
    Txt("Verify you are human", Modifier.weight(1f))
    Small("Cloudflare")
}

fun openingScenes() = listOf(
    Scene("1.3") { OpeningScreen() },
    Scene("1.4") { OpeningScreen(slow = true) },
    Scene("1.5") { NoNetworkScreen {} },
    Scene("1.6") { MaintenanceScreen(formats.time(NOW + 66 * 60_000)) {} },
    Scene("1.7") { UpdateRequiredScreen {} },
)

fun authScenes() = listOf(
    Scene("2.1") { SignInScreen(SignInView()) },
    Scene("2.2") { SignInScreen(SignInView()) { LanguagePanel("", {}, Language.all, "en", {}, {}) } },
    Scene("2.3", keyboard = 229) {
        SignInScreen(SignInView(), compact = false) { LanguagePanel("p", {}, listOf("pt", "pl", "fa").mapNotNull(Language::of), "en", {}, {}, focused = true) }
    },
    Scene("2.4", "fr") { SignInScreen(SignInView()) },
    Scene("2.5", "ar") { SignInScreen(SignInView()) },
    Scene("2.6") { SignInScreen(SignInView(lastMethod = "google")) },
    Scene("2.7", keyboard = 229) { SignInScreen(filled, passwordFocused = true) },
    Scene("2.8") { SignInScreen(filled.copy(checking = true), captcha = { LocalPlatform.current.Captcha(0, Modifier, {}) {} }) },
    Scene("2.9") { SignInScreen(filled.copy(checking = true), captcha = { CloudflareBox() }) },
    Scene("2.10") { SignInScreen(filled.copy(busy = true), captcha = { CloudflareBox() }) },
    Scene("2.11") { SignInScreen(filled.copy(passwordError = t("Incorrect email or password."))) },
    Scene("2.12") {
        SignInScreen(SignInView(), notice = { Note(Mood.Error, t("Sign-in unavailable"), t("We could not complete the Google sign-in.")) })
    },
    Scene("2.30") {
        SignInScreen(SignInView("aicha@agence.example"), notice = { Note(Mood.Info, t("Your session has ended"), t("Sign in again to continue.")) })
    },
    Scene("2.31") { SuspendedScreen({}, {}) },
    Scene("13.6") { TooManyAttemptsScreen(4) {} },
)
