package com.kmerhosting.app.platform

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.WindowManager
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kmerhosting.app.BuildConfig
import com.kmerhosting.app.R
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.platform.OutsideSignIn
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.app.ui.platform.Platform
import com.kmerhosting.app.ui.platform.UnlockResult
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.JvmCrypto
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.notifications.Alert
import java.util.Locale

/** Brands that stop the apps left by the customer unless their settings say otherwise. */
private val STRICT = setOf("xiaomi", "redmi", "poco", "huawei", "honor", "oppo", "realme", "vivo", "oneplus", "tecno", "infinix", "itel")

/** The screens' requests, answered by Android. */
class AndroidPlatform(private val activity: FragmentActivity, private val prefs: Prefs) : Platform {
    private val google = GoogleSignIn(activity, JvmCrypto)
    private lateinit var notifications: NotificationPermission
    private lateinit var files: Files
    private lateinit var photos: Photos

    /** Called once, before the first screen: Android wants its windows declared early. */
    fun register() {
        notifications = NotificationPermission(activity)
        files = Files(activity)
        photos = Photos(activity)
    }

    @Composable override fun image(name: String): Painter = painterResource(
        when (name) {
            "logo_mark" -> R.drawable.logo_mark
            "logo_stacked" -> R.drawable.logo_stacked
            "google_g" -> R.drawable.google_g
            else -> error("No image $name")
        },
    )

    @Composable override fun flag(country: String): Painter? = remember(country) {
        runCatching { activity.assets.open("flags/$country.webp").use { BitmapPainter(BitmapFactory.decodeStream(it).asImageBitmap()) } }.getOrNull()
    }

    @Composable override fun remoteImage(url: String?): Painter? = rememberRemoteImage(url)

    @Composable override fun Captcha(round: Int, modifier: Modifier, onTouch: (Boolean) -> Unit, onToken: (String?) -> Unit) =
        CaptchaView(round, modifier, kh.dark, I18n.language.code, onTouch, onToken)

    @Composable override fun isOnline(): Boolean {
        val online by produceState(online()) {
            val manager = activity.getSystemService(ConnectivityManager::class.java)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { value = true }
                override fun onLost(network: Network) { value = online() }
            }
            manager.registerDefaultNetworkCallback(callback)
            awaitDispose { manager.unregisterNetworkCallback(callback) }
        }
        return online
    }

    @Composable override fun inForeground(): Boolean {
        val shown by produceState(true) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_START) value = true else if (event == Lifecycle.Event.ON_STOP) value = false
            }
            activity.lifecycle.addObserver(observer)
            awaitDispose { activity.lifecycle.removeObserver(observer) }
        }
        return shown
    }

    override fun setLanguage(code: String) {
        prefs.set("language", code)
        activity.applyLanguage(code)
    }

    override fun openPage(url: String) = quietly {
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        // The browser by its name: a KmerHosting address must not come back to this app.
        CustomTabsClient.getPackageName(activity, null)?.let(tab.intent::setPackage)
        tab.launchUrl(activity, url.toUri())
    }
    override fun openApp(uri: String) = quietly { activity.startActivity(Intent(Intent.ACTION_VIEW, uri.toUri())) }
    override fun openMailApp() = quietly { activity.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    override fun copy(text: String, secret: Boolean) {
        val clip = ClipData.newPlainText("KmerHosting", text)
        if (secret && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    override fun paste(): String? = activity.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString()

    @Composable override fun NoCapture() = DisposableEffect(Unit) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    @Composable override fun DarkBars() {
        val light = !kh.dark
        DisposableEffect(light) {
            val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            bars.isAppearanceLightStatusBars = false
            onDispose { bars.isAppearanceLightStatusBars = light }
        }
    }

    override fun share(text: String) = quietly { activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
    override fun openFile(name: String, type: String, bytes: ByteArray) = files.open(name, type, bytes)
    override fun shareFile(name: String, type: String, bytes: ByteArray) = files.share(name, type, bytes)
    override fun saveFile(name: String, type: String, bytes: ByteArray, onDone: (Boolean) -> Unit) = files.save(name, type, bytes, onDone)
    override fun pickFiles(types: List<String>, onPicked: (List<PickedFile>) -> Unit) = files.pick(types, onPicked)
    override fun pickPhoto(camera: Boolean, onPicked: (PickedFile?) -> Unit) = photos.pick(camera, onPicked)
    override fun unlockAvailable() = unlockAvailable(activity)
    override fun unlock(title: String, subtitle: String, onResult: (UnlockResult) -> Unit) = unlock(activity, title, subtitle, onResult)

    override fun notificationsAllowed() = NotificationManagerCompat.from(activity).areNotificationsEnabled()
    override fun askNotifications(onResult: (Boolean) -> Unit) = notifications.ask(onResult)
    override fun openNotificationSettings() = quietly {
        activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
    }

    override fun showAlert(alert: Alert) = Alerts.show(activity.applicationContext, listOf(alert), Wording.of(activity, prefs))

    override fun stopsApps(): Boolean {
        val power = activity.getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(activity.packageName)) return false
        val restricted = Build.VERSION.SDK_INT >= 28 && activity.getSystemService(ActivityManager::class.java).isBackgroundRestricted
        return restricted || power.isPowerSaveMode || Build.MANUFACTURER.lowercase() in STRICT
    }

    override fun openAppSettings() = quietly {
        activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
    }

    override fun signInWithGoogle(onResult: (OutsideSignIn) -> Unit) = google.ask(onResult)

    override fun startUpdate() {
        val page = "details?id=${activity.packageName}"
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, "market://$page".toUri()))
        } catch (_: ActivityNotFoundException) {
            openPage("https://play.google.com/store/apps/$page")
        }
    }

    @Suppress("DEPRECATION")
    override val fromStore: Boolean by lazy {
        val manager = activity.packageManager
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) manager.getInstallSourceInfo(activity.packageName).installingPackageName
            else manager.getInstallerPackageName(activity.packageName)
        }.getOrNull()
        installer == "com.android.vending"
    }

    override fun countryName(code: String): String = Locale.Builder().setRegion(code.uppercase()).build().getDisplayCountry(Locale.forLanguageTag(I18n.translator.language))
    override fun phoneCountry(): String {
        val phone = activity.getSystemService(TelephonyManager::class.java)
        return listOfNotNull(phone?.networkCountryIso, phone?.simCountryIso, Locale.getDefault().country).firstOrNull { it.length == 2 }?.lowercase().orEmpty()
    }

    override fun online(): Boolean {
        val manager = activity.getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    override val version: String = BuildConfig.VERSION_NAME
    override val deviceName: String = Build.MODEL

    private inline fun quietly(block: () -> Unit) {
        try {
            block()
        } catch (_: ActivityNotFoundException) {
            // No application for this on the phone: the screen stays as it is.
        }
    }
}
