package scenes

import Scene
import com.kmerhosting.app.ui.auth.LanguagePanel
import com.kmerhosting.app.ui.auth.SignInScreen
import com.kmerhosting.app.ui.auth.SignInView
import com.kmerhosting.shared.format.Language

fun authScenes() = listOf(
    Scene("2.1") { SignInScreen(SignInView()) },
    Scene("2.2") { SignInScreen(SignInView()) { LanguagePanel("", {}, Language.all, "en", {}, {}) } },
    Scene("2.3", keyboard = 229) {
        SignInScreen(SignInView()) { LanguagePanel("p", {}, listOf("pt", "pl", "fa").mapNotNull(Language::of), "en", {}, {}, focused = true) }
    },
    Scene("2.4", "fr") { SignInScreen(SignInView()) },
    Scene("2.5", "ar") { SignInScreen(SignInView()) },
    Scene("2.10") { SignInScreen(SignInView("aicha@agence.example", "0123456789", busy = true)) },
)
