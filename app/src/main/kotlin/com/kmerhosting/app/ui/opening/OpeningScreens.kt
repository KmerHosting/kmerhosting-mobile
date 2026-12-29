package com.kmerhosting.app.ui.opening

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.LoadingBar
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.StackedLogo
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.kh

/** Build number of the installed app. 0 when unknown: no update is then required. */
val LocalVersionCode = staticCompositionLocalOf { 0 }

/** The logo stays where Android drew it: in the middle of the whole window. */
@Composable
fun OpeningScreen(slow: Boolean = false) = Box(Modifier.fillMaxSize().background(kh.bg)) {
    StackedLogo(132.dp, Modifier.align(Alignment.Center))
    Column(
        Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 96.dp + LocalBars.current.bottom),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
    ) {
        LoadingBar()
        Small(t(if (slow) "Your connection is slow. Still loading." else "Loading your services"), align = TextAlign.Center)
    }
}

@Composable
fun NoNetworkScreen(onRetry: () -> Unit) =
    Block(Carbon.WifiOff, t("You are offline"), t("Check your connection. The app opens as soon as you are back online."), t("Try again"), onRetry)

/** [back]: when the platform should be back, already written in the customer's language, or null. */
@Composable
fun MaintenanceScreen(back: String?, onRetry: () -> Unit) {
    val about = t("We are working on the platform to make it better.")
    Block(Carbon.Tools, t("Maintenance in progress"), if (back == null) about else "$about ${t("Expected back: {0}.", back)}", t("Try again"), onRetry)
}

@Composable
fun UpdateRequiredScreen(onUpdate: () -> Unit) =
    Block(Carbon.Upgrade, t("Update required"), t("This version is no longer supported. Install the latest one to keep managing your services safely."), t("Update"), onUpdate)

@Composable
private fun Block(icon: ImageVector, title: String, text: String, button: String, onClick: () -> Unit) =
    Page(padding = PaddingValues(0.dp)) { Empty(icon, title, text, Modifier.weight(1f), button, Kind.Primary, onClick) }
