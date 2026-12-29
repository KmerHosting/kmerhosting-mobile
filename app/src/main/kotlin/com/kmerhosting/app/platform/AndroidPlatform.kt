package com.kmerhosting.app.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PersistableBundle
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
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
import com.kmerhosting.shared.auth.Prefs
import java.util.Locale

/** The screens' requests, answered by Android. */
class AndroidPlatform(private val activity: FragmentActivity, private val prefs: Prefs) : Platform {
    /** Called once, before the first screen: Android wants its windows declared early. */
    fun register() = Unit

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

    @Composable override fun remoteImage(url: String?): Painter? = null

    @Composable override fun Captcha(round: Int, modifier: Modifier, onToken: (String?) -> Unit) = Unit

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

    override fun openPage(url: String) = quietly { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(activity, url.toUri()) }
    override fun openApp(uri: String) = quietly { activity.startActivity(Intent(Intent.ACTION_VIEW, uri.toUri())) }
    override fun openMailApp() = quietly { activity.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    override fun copy(text: String, secret: Boolean) {
        val clip = ClipData.newPlainText("KmerHosting", text)
        if (secret && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    override fun share(text: String) = quietly { activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
    override fun openFile(name: String, type: String, bytes: ByteArray) = Unit
    override fun shareFile(name: String, type: String, bytes: ByteArray) = Unit
    override fun saveFile(name: String, type: String, bytes: ByteArray, onDone: (Boolean) -> Unit) = Unit
    override fun pickFiles(types: List<String>, onPicked: (List<PickedFile>) -> Unit) = Unit
    override fun pickPhoto(camera: Boolean, onPicked: (PickedFile?) -> Unit) = Unit
    override fun unlockAvailable() = false
    override fun unlock(title: String, subtitle: String, onResult: (UnlockResult) -> Unit) = Unit

    override fun notificationsAllowed() = NotificationManagerCompat.from(activity).areNotificationsEnabled()
    override fun askNotifications(onResult: (Boolean) -> Unit) = Unit
    override fun openNotificationSettings() = quietly {
        activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
    }

    override fun signInWithGoogle(onResult: (OutsideSignIn) -> Unit) = onResult(OutsideSignIn.Failed)
    override fun startUpdate() = openApp("market://details?id=${activity.packageName}")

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
