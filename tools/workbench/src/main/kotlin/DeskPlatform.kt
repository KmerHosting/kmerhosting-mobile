import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.platform.OutsideSignIn
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.app.ui.platform.Platform
import com.kmerhosting.app.ui.platform.UnlockResult
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.notifications.Alert
import java.io.File
import java.util.Locale
import org.jetbrains.skia.Image

/** Stands in for the phone: images come from the app's own files, actions do nothing. */
class DeskPlatform(private val res: File) : Platform {
    private fun file(path: String): Painter? = File(res, path).takeIf { it.exists() }?.let { BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap(), filterQuality = androidx.compose.ui.graphics.FilterQuality.High) }

    @Composable override fun image(name: String): Painter = remember(name) { file("res/drawable-nodpi/$name.webp") ?: error("No image $name") }
    @Composable override fun flag(country: String): Painter? = remember(country) { file("assets/flags/$country.webp") }
    @Composable override fun remoteImage(url: String?): Painter? = null

    @Composable override fun Captcha(round: Int, modifier: Modifier, onTouch: (Boolean) -> Unit, onToken: (String?) -> Unit) =
        Row(modifier.fillMaxWidth().height(64.dp).border(1.dp, kh.field, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Spinner(22.dp)
            Txt("Checking that you are human")
        }

    @Composable override fun isOnline() = true
    @Composable override fun inForeground() = true
    override fun setLanguage(code: String) = Unit
    override fun openPage(url: String) = Unit
    override fun openApp(uri: String) = Unit
    override fun openMailApp() = Unit
    override fun copy(text: String, secret: Boolean) = Unit
    override fun paste(): String? = null
    @Composable override fun NoCapture() = Unit
    @Composable override fun DarkBars() = Unit
    override fun share(text: String) = Unit
    override fun openFile(name: String, type: String, bytes: ByteArray) = Unit
    override fun shareFile(name: String, type: String, bytes: ByteArray) = Unit
    override fun saveFile(name: String, type: String, bytes: ByteArray, onDone: (Boolean) -> Unit) = onDone(true)
    override fun pickFiles(types: List<String>, onPicked: (List<PickedFile>) -> Unit) = onPicked(emptyList())
    override fun pickPhoto(camera: Boolean, onPicked: (PickedFile?) -> Unit) = onPicked(null)
    override fun unlockAvailable() = true
    override fun unlock(title: String, subtitle: String, onResult: (UnlockResult) -> Unit) = onResult(UnlockResult.Unlocked)
    override fun notificationsAllowed() = true
    override fun askNotifications(onResult: (Boolean) -> Unit) = onResult(true)
    override fun openNotificationSettings() = Unit
    override fun showAlert(alert: Alert) = Unit
    override fun stopsApps() = false
    override fun openAppSettings() = Unit
    override fun signInWithGoogle(onResult: (OutsideSignIn) -> Unit) = onResult(OutsideSignIn.Cancelled)
    override fun startUpdate() = Unit
    override val fromStore = false
    override fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.ENGLISH)
    override fun phoneCountry() = "cm"
    override fun online() = true
    override val version = "1.0.0"
    override val deviceName = "Pixel 8"
}
