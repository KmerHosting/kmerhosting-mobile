package com.kmerhosting.app.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmerhosting.shared.notifications.Alert

/** A file chosen on the phone. */
class PickedFile(val name: String, val type: String, val bytes: ByteArray)

enum class UnlockResult { Unlocked, Failed, Cancelled }

/** Result of a sign-in made in a window of Google or in the browser. */
sealed interface OutsideSignIn {
    data class GoogleToken(val idToken: String, val nonce: String) : OutsideSignIn
    data object Cancelled : OutsideSignIn
    data object Failed : OutsideSignIn
}

/**
 * Everything the screens ask of the phone. The screens never use Android directly: this keeps them
 * identical in the app and in the workbench that compares them with the approved designs.
 */
interface Platform {
    /** "logo_mark", "logo_stacked", "google_g". */
    @Composable fun image(name: String): Painter

    /** Round flag of a country ("cm"), or null. */
    @Composable fun flag(country: String): Painter?

    /** Picture from the web (profile photo): null until it is there, or when it fails. */
    @Composable fun remoteImage(url: String?): Painter?

    /** Cloudflare Turnstile. Gives a token, null when it expired or failed. A token works once: change [round] to ask for another. */
    @Composable fun Captcha(round: Int, modifier: Modifier, onTouch: (Boolean) -> Unit, onToken: (String?) -> Unit)

    /** The phone has a network, kept up to date. */
    @Composable fun isOnline(): Boolean

    /** The app is on the screen. Turns false when the customer leaves it. */
    @Composable fun inForeground(): Boolean

    /** Changes every text at once and keeps the choice on this phone. */
    fun setLanguage(code: String)

    /** Opens a page in a browser tab above the app. */
    fun openPage(url: String)

    /** Opens another app: mailto:, tel:, a store page. */
    fun openApp(uri: String)
    fun openMailApp()
    fun copy(text: String, secret: Boolean = false)
    /** Text copied in any app, or null. */
    fun paste(): String?

    /** While it is on the screen, Android refuses screenshots and hides the app among the recent ones. */
    @Composable fun NoCapture()

    /** White icons in the status bar while a dark page is open in the light theme. */
    @Composable fun DarkBars()
    fun share(text: String)
    fun openFile(name: String, type: String, bytes: ByteArray)
    fun shareFile(name: String, type: String, bytes: ByteArray)
    fun saveFile(name: String, type: String, bytes: ByteArray, onDone: (Boolean) -> Unit)
    fun pickFiles(types: List<String>, onPicked: (List<PickedFile>) -> Unit)

    /** One photo, cropped square and reduced to 320 px. */
    fun pickPhoto(camera: Boolean, onPicked: (PickedFile?) -> Unit)

    fun unlockAvailable(): Boolean
    fun unlock(title: String, subtitle: String, onResult: (UnlockResult) -> Unit)

    fun notificationsAllowed(): Boolean
    fun askNotifications(onResult: (Boolean) -> Unit)
    fun openNotificationSettings()

    /** The same notification as when the app is closed. */
    fun showAlert(alert: Alert)

    /** This phone may stop the app when it is closed, and its alerts then wait for the next opening. */
    fun stopsApps(): Boolean

    /** Page of the app in the settings of the phone: battery, automatic start. */
    fun openAppSettings()

    fun signInWithGoogle(onResult: (OutsideSignIn) -> Unit)

    /** Opens the page of the app in Google Play. */
    fun startUpdate()

    /** Installed from Google Play, which can then update it. */
    val fromStore: Boolean

    /** Name of a country in the language of the app. */
    fun countryName(code: String): String

    /** Country of the SIM card or of the phone's settings, lowercase ("cm"). */
    fun phoneCountry(): String
    fun online(): Boolean

    /** "1.0.0". */
    val version: String
    val deviceName: String
}

val LocalPlatform = staticCompositionLocalOf<Platform> { error("No platform") }

/** Parts of the window taken by the system bars and the keyboard. */
data class WindowBars(val top: Dp = 0.dp, val bottom: Dp = 0.dp, val keyboard: Dp = 0.dp)

val LocalBars = staticCompositionLocalOf { WindowBars() }
