package scenes

import Scene
import com.kmerhosting.app.ui.auth.SignInScreen
import com.kmerhosting.app.ui.auth.SignInView

fun authScenes() = listOf(
    Scene("2.1") { SignInScreen(SignInView()) },
    Scene("2.4", "fr") { SignInScreen(SignInView()) },
    Scene("2.5", "ar") { SignInScreen(SignInView()) },
    Scene("2.10") { SignInScreen(SignInView("aicha@agence.example", "0123456789", busy = true)) },
)
