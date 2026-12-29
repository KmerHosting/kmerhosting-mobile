package com.kmerhosting.app

import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.kmerhosting.app.platform.AndroidPlatform
import com.kmerhosting.app.platform.applyLanguage
import com.kmerhosting.app.platform.startLanguage
import com.kmerhosting.app.ui.KmerApp
import com.kmerhosting.app.ui.newNavigator
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.WindowBars
import com.kmerhosting.app.ui.theme.KhFonts
import kotlinx.coroutines.CancellationException

class MainActivity : FragmentActivity() {
    private val platform by lazy { AndroidPlatform(this) }
    private val navigator = newNavigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val kmer = (application as KmerApplication).kmer
        applyLanguage(startLanguage(kmer.prefs))
        platform.register()
        setContent {
            val dark = isSystemInDarkTheme()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(style, style)
            }
            Back()
            CompositionLocalProvider(LocalPlatform provides platform, LocalBars provides bars()) {
                KmerApp(kmer, navigator, dark, remember { fonts() })
            }
        }
    }

    @Composable
    private fun Back() = PredictiveBackHandler(navigator.canGoBack) { progress ->
        try {
            progress.collect { }
            navigator.back()
        } catch (_: CancellationException) {
            // The customer changed their mind during the gesture.
        }
    }

    @Composable
    private fun bars(): WindowBars {
        val system = WindowInsets.systemBars.asPaddingValues()
        return WindowBars(system.calculateTopPadding(), system.calculateBottomPadding(), WindowInsets.ime.asPaddingValues().calculateBottomPadding())
    }

    private fun fonts() = KhFonts(
        FontFamily(Font(R.font.google_sans_flex_regular, FontWeight(400)), Font(R.font.google_sans_flex_medium, FontWeight(500)), Font(R.font.google_sans_flex_semibold, FontWeight(600))),
        FontFamily(Font(R.font.roboto_mono_regular, FontWeight(400)), Font(R.font.roboto_mono_medium, FontWeight(500))),
    )
}
