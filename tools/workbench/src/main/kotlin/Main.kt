import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
import com.kmerhosting.app.ui.theme.KhFonts
import com.kmerhosting.shared.JvmFormats
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.Cache
import java.awt.Color
import java.awt.Font as AwtFont
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Moment of the approved screens: Tuesday December 29, 2026, 10:24 in Douala. */
const val NOW = 1_798_536_240_000L

private object NoStore : SecretStore, Prefs, Cache {
    override fun read(name: String): String? = null
    override fun write(name: String, value: String?) = Unit
    override fun get(name: String): String? = null
    override fun set(name: String, value: String?) = Unit
    override fun clear() = Unit
}

private object NoNetwork : HttpEngine {
    override suspend fun send(request: HttpRequest): HttpResponse = throw NoAnswer()
    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
}

// Close to what Android answers for the skeletons used by the app.
private fun pattern(locale: Locale, skeleton: String): String {
    val english = locale.language == "en"
    return when (skeleton) {
        "MMMd" -> if (english) "MMM d" else if (locale.language in setOf("zh", "ja")) "M月d日" else "d MMM"
        "MMMMd" -> if (english) "MMMM d" else if (locale.language in setOf("zh", "ja")) "M月d日" else "d MMMM"
        "yMMMMd" -> if (english) "MMMM d, y" else DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.LONG, null, IsoChronology.INSTANCE, locale)
        "yMMMd" -> if (english) "MMM d, y" else DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.MEDIUM, null, IsoChronology.INSTANCE, locale)
        "hm" -> if (english) "h:mm a" else "HH:mm"
        "Hm" -> "HH:mm"
        else -> skeleton
    }
}

/** `run --args="2.1,3.2 [l|d|ld]"`: draws the scenes and writes app | approved | difference into /out. */
fun main(args: Array<String>) {
    val root = File(System.getProperty("user.dir")).resolve("../..").canonicalFile
    val app = root.resolve("app/src/main")
    val reference = File(System.getenv("KH_REFERENCE") ?: "/home/claude/brief/ref")
    val out = File(System.getenv("KH_OUT") ?: "$root/out").apply { mkdirs() }
    val wanted = args.getOrNull(0)?.takeIf { it != "all" }?.split(',')
    val modes = args.getOrNull(1) ?: "ld"
    val fonts = KhFonts(
        FontFamily(listOf("regular" to 400, "medium" to 500, "semibold" to 600).map { (n, w) -> Font(app.resolve("res/font/google_sans_flex_$n.ttf"), FontWeight(w)) }),
        FontFamily(listOf("regular" to 400, "medium" to 500).map { (n, w) -> Font(app.resolve("res/font/roboto_mono_$n.ttf"), FontWeight(w)) }),
    )
    val platform = DeskPlatform(app)
    val scenes = allScenes.filter { s -> wanted == null || wanted.any { it == s.number || (it.endsWith(".") && s.number.startsWith(it)) } }
    var failed = 0
    for (scene in scenes) for (mode in modes) {
        val locale = Locale.forLanguageTag(scene.language)
        I18n.formats = JvmFormats(locale, ZoneId.of("Africa/Douala"), now = { NOW }, pattern = ::pattern)
        I18n.translator = Translator(scene.language, app.resolve("assets/i18n/${scene.language}.json").takeIf { it.exists() }?.let { f -> json.parseToJsonElement(f.readText()).jsonObject.mapValues { it.value.jsonPrimitive.content } }.orEmpty())
        val kmer = Kmer(NoNetwork, NoStore, NoStore, NoStore, object : Clock { override fun now() = NOW }, com.kmerhosting.shared.JvmCrypto, "KmerHosting/1.0.0")
        val name = "${scene.number}-$mode"
        val image = try {
            val view = ImageComposeScene(780, 1688, Density(2f, scene.fontScale)) {
                CompositionLocalProvider(
                    LocalPlatform provides platform, LocalMotion provides false, LocalKmer provides kmer, LocalSettings provides Settings(NoStore), LocalNavigator provides newNavigator(),
                    LocalBars provides WindowBars(44.dp, 22.dp, scene.keyboard.dp),
                ) { KhSurface(mode == 'd', fonts) { scene.content() } }
            }
            repeat(4) { view.render(it * 16_000_000L) }
            val png = view.render(2_000_000_000L).encodeToData()!!.bytes
            view.close()
            ImageIO.read(png.inputStream())
        } catch (error: Throwable) {
            failed++
            println("FAIL  $name  ${error.javaClass.simpleName}: ${error.message}")
            error.stackTrace.take(6).forEach { println("        $it") }
            continue
        }
        val expected = reference.resolve("$name.png").takeIf { it.exists() }?.let(ImageIO::read)
        val score = compare(name, scene, image, expected, out)
        println("${if (score < 0.3) "ok   " else "LOOK "} $name  difference ${"%.2f".format(Locale.ROOT, score)} %")
    }
    if (failed > 0) kotlin.system.exitProcess(1)
}

/** Part of the pixels that differ clearly, in percent, outside the system bars and the keyboard. */
private fun compare(name: String, scene: Scene, got: BufferedImage, expected: BufferedImage?, out: File): Double {
    if (expected == null) {
        ImageIO.write(got, "png", out.resolve("$name.png"))
        return 100.0
    }
    val w = got.width
    val h = got.height
    val diff = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    val top = 44 * 2
    val bottom = h - maxOf(22, scene.keyboard) * 2
    val mine = got.getRGB(0, 0, w, h, null, 0, w)
    val theirs = expected.getRGB(0, 0, w, h, null, 0, w)
    // Two engines never put a letter on exactly the same pixel: a neighbor within a pixel or two is a match.
    fun missing(from: IntArray, to: IntArray, x: Int, y: Int): Boolean {
        val c = from[y * w + x]
        for (dy in -3..3) for (dx in -2..2) {
            val ny = y + dy
            val nx = x + dx
            if (ny !in 0 until h || nx !in 0 until w) continue
            val o = to[ny * w + nx]
            if (abs((c shr 16 and 255) - (o shr 16 and 255)) <= 40 && abs((c shr 8 and 255) - (o shr 8 and 255)) <= 40 && abs((c and 255) - (o and 255)) <= 40) return false
        }
        return true
    }
    var wrong = 0
    for (y in 0 until h) for (x in 0 until w) {
        val a = mine[y * w + x]
        val counted = y in top until bottom && scene.ignore.none { y / 2 in it }
        val bad = counted && a != theirs[y * w + x] && (missing(mine, theirs, x, y) || missing(theirs, mine, x, y))
        if (bad) wrong++
        val gray = 255 - (255 - ((a shr 16 and 255) + (a shr 8 and 255) + (a and 255)) / 3) / 4
        diff.setRGB(x, y, if (!counted) 0xB0B0B0 else if (bad) 0xE00000 else (gray shl 16) or (gray shl 8) or gray)
    }
    val sheet = BufferedImage(w * 3 + 80, h + 60, BufferedImage.TYPE_INT_RGB)
    val g = sheet.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.color = Color(0x80868B)
    g.fillRect(0, 0, sheet.width, sheet.height)
    listOf("app" to got, "approved" to expected, "difference" to diff).forEachIndexed { i, (label, picture) ->
        g.color = Color.WHITE
        g.font = AwtFont("SansSerif", AwtFont.PLAIN, 30)
        g.drawString("$name $label", i * (w + 40) + 10, 40)
        g.drawImage(picture, i * (w + 40), 60, null)
    }
    g.dispose()
    ImageIO.write(sheet, "png", out.resolve("$name.png"))
    return wrong * 100.0 / (w * (bottom - top))
}
