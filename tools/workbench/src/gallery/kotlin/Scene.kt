import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.nav.Route

/**
 * One approved screen, drawn by the real code of the app with fixed data.
 * [keyboard]: height in dp of the keyboard drawn on the approved screen (229 for letters, 245 for digits); that part is not compared.
 */
class Scene(
    val number: String,
    val language: String = "en",
    val keyboard: Int = 0,
    val fontScale: Float = 1f,
    /** Bands of the screen that are drawn by the phone and not by the app: not compared (top to bottom, in dp). */
    val ignore: List<IntRange> = emptyList(),
    val content: @Composable () -> Unit,
)

/** Every area adds its scenes to its own file in `scenes/` and its list here. */
val allScenes: List<Scene> by lazy { scenes.registry.flatMap { it() } }
