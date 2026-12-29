package com.kmerhosting.app

import NOW
import NoNetwork
import NoStore
import allScenes
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.kmerhosting.app.platform.AndroidPlatform
import com.kmerhosting.app.platform.applyLanguage
import com.kmerhosting.app.platform.fonts
import com.kmerhosting.app.ui.KhSurface
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalSettings
import com.kmerhosting.app.ui.Settings
import com.kmerhosting.app.ui.components.LocalMotion
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.newNavigator
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.WindowBars
import com.kmerhosting.shared.JvmCrypto
import com.kmerhosting.shared.JvmFormats
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Clock
import java.time.ZoneId
import java.util.Locale

/**
 * Debug only: shows one screen of the workbench on a real Android, with fixed data and no account.
 * `adb shell am start -n com.kmerhosting.app/.GalleryActivity --es scene 5.1 --ez dark true`
 */
class GalleryActivity : FragmentActivity() {
    private var asked by mutableStateOf("4.1" to false)

    /** For the pictures of the store page: another language, and the bars of this phone. */
    private var language by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val platform = AndroidPlatform(this, NoStore).apply { register() }
        read(intent)
        setContent {
            val (number, dark) = asked
            val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
            enableEdgeToEdge(style, style)
            val scene = allScenes.first { it.number == number }
            val spoken = language ?: scene.language
            key(asked, language) {
                remember {
                    applyLanguage(spoken)
                    I18n.formats = JvmFormats(Locale.forLanguageTag(spoken), ZoneId.of("Africa/Douala"), now = { NOW }, pattern = DateFormat::getBestDateTimePattern)
                }
                val system = WindowInsets.systemBars.asPaddingValues()
                // Same bars as the approved pictures, so that both can be compared.
                CompositionLocalProvider(
                    LocalPlatform provides platform, LocalMotion provides false, LocalSettings provides Settings(NoStore), LocalNavigator provides remember { newNavigator() },
                    LocalKmer provides remember { Kmer(NoNetwork, NoStore, NoStore, NoStore, object : Clock { override fun now() = NOW }, JvmCrypto, "KmerHosting") },
                    LocalBars provides if (language == null) WindowBars(44.dp, 22.dp, scene.keyboard.dp) else WindowBars(system.calculateTopPadding(), system.calculateBottomPadding()),
                    LocalDensity provides Density(LocalDensity.current.density, scene.fontScale),
                ) { KhSurface(dark, remember { fonts() }) { scene.content() } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        language = intent.getStringExtra("language")
        intent.getStringExtra("scene")?.let { asked = it to intent.getBooleanExtra("dark", false) }
    }
}
