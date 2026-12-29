package scenes

import NOW
import Scene
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.kmerhosting.app.ui.components.*
import com.kmerhosting.app.ui.vps.*
import com.kmerhosting.shared.vps.*
import com.kmerhosting.shared.vps.terminal.Emulator
import com.kmerhosting.shared.vps.terminal.TerminalClient.Status

/** Same curve as the approved screen: its generator draws from a seed. */
private fun curve(seed: Int, top: Double): List<List<Point>> {
    var value = seed % 40 + 20.0
    var state = seed.toLong()
    return listOf(List(41) { i ->
        state = (state * 9301 + 49297) % 233280
        value = (value + (state / 233280.0 - .5) * 14).coerceIn(6.0, top)
        Point((i * 8.15 / 326).toFloat(), (value / 100).toFloat())
    })
}

private val usage = usage("1.8 MB/s", "640 KB/s", listOf("10 AM", "4 PM", "10 PM", "4 AM", "Now"))

private fun usage(download: String, upload: String, moments: List<String>) = UsageView(
    curve(71, 38.0), curve(222, 72.0), curve(913, 80.0), curve(48, 34.0), "12%", "55%", download, upload, uptime(21 * 86_400L + 4 * 3_600), "64",
    moments,
)

/** Four hours of measures with a stop in the middle, to see the real computation. */
private val measured = (0..250).filter { it !in 100..160 }.map {
    VpsSample(
        java.time.Instant.ofEpochMilli(NOW - (250 - it) * 300_000L).toString(), 20.0 + it % 17, 2_000_000_000L + it * 3_000_000L, 4_294_967_296L,
        download = 400_000.0 + 9_000 * (it % 40), upload = 90_000.0 + 1_000 * (it % 23), processes = 1_064, uptimeSeconds = 5_400,
    )
}

private val nginx = VpsSnapshot("before-nginx-update", "2026-12-27T17:40:00Z")
private val clean = VpsSnapshot("clean-install", "2026-10-11T13:05:00Z")
private val php = VpsSnapshot("before-php-84", "2026-12-28T10:20:00Z")

/** The boards leave the button out behind a window. */
@Composable
private fun Two(create: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) = SnapshotsScreen(SnapshotsView(items = listOf(nginx, clean), limit = 3, create = create), over = over)

private const val PROMPT = "\u001b[01;32mroot@vps-douala-01\u001b[00m:\u001b[01;34m~\u001b[00m# "

@Composable
private fun Shell(text: String, status: Status = Status.Open, cols: Int = 46, rows: Int = 20, over: @Composable BoxScope.() -> Unit = {}) {
    val emulator = remember { Emulator(cols, rows).also { it.feed(text.replace("\n", "\r\n")) } }
    TerminalScreen("vps-douala-01", emulator, status, over = over)
}

private const val STATUS = "Welcome to Ubuntu 24.04.4 LTS\n\n${PROMPT}systemctl status nginx\n\u001b[0;1;32m●\u001b[0m nginx.service - A high performance web\nserver\n" +
    "   Active: \u001b[0;1;32mactive (running)\u001b[0m since Tue 2026-12-\n08 06:14:02 UTC; 21 days ago\n Main PID: 812 (nginx)\n    Tasks: 3\n   Memory: 9.8M\n\n" +
    "${PROMPT}df -h /\nFilesystem  Size  Used Avail Use% Mounted\n/dev/root    50G   18G   32G  36% /\n\n$PROMPT"

private const val PANELS = "\u001b[44;1;37m\u001b[2J\u001b[H┌─ /root ────────────┐┌─ /etc ─────────────┐\r\n│\u001b[33mName        \u001b[37m│ \u001b[33mSize \u001b[37m││漢字.txt  │   12K │\r\n" +
    "│\u001b[30;46m/..         │UP--DIR\u001b[37;44m││\u001b[36minit.d\u001b[37m     │  4096 │\r\n╠══╦══╬══╣ ╔═╗ ▁▂▃▄▅▆▇█ ░▒▓ \u001b[4munder\u001b[24m \u001b[2mfaint\u001b[22m\r\n\u001b[38;5;208m256\u001b[38;2;255;100;200m rgb\u001b[0m \u001b[7minverse\u001b[0m \u001b[1mbold\u001b[0m \u001b[3mitalic\u001b[0m e\u0301"

fun vpsMoreScenes() = listOf(
    Scene("5.21") { UsageScreen(UsageRange.Day, UsageContent.Ready(usage)) },
    // The French page of the store.
    Scene("5.21f") { UsageScreen(UsageRange.Day, UsageContent.Ready(usage("1,8 Mo/s", "640 Ko/s", listOf("10:00", "16:00", "22:00", "04:00", "Maintenant")))) },
    Scene("5.22") { UsageScreen(UsageRange.Hour, UsageContent.Nothing) },
    Scene("5.23") { AccessScreen(douala) },
    Scene("5.24") { Server { Said(Mood.Ok, "Address copied.") } },
    Scene("5.25", keyboard = 229) { Server { RootPasswordForm(RootPasswordView(password = "0123456789", focused = true)) } },
    Scene("5.26") { Server { RootPasswordForm(RootPasswordView(password = "0123456789", confirmation = "9876543210", different = true)) } },
    Scene("5.27") { Server { Said(Mood.Ok, "Root password changed. KmerHosting does not store it.") } },
    Scene("5.28") { Two(create = true) },
    Scene("5.29") { SnapshotsScreen(SnapshotsView(items = emptyList(), limit = 3)) },
    Scene("5.30") { SnapshotsScreen(SnapshotsView(items = listOf(php, nginx, clean), limit = 3)) },
    Scene("5.31", keyboard = 229) { Two { SnapshotForm(VpsKind.Lxc, "before-php-84", focused = true) } },
    Scene("5.32") { SnapshotsScreen(SnapshotsView(items = listOf(nginx, clean), limit = 3, work = VpsWork.CreateSnapshot("before-php-84"))) },
    Scene("5.33") { Two { SnapshotMenu(nginx) } },
    Scene("5.34") { Two { SnapshotConfirm("before-nginx-update", restore = true, understood = true) } },
    Scene("5.35") { Two { SnapshotConfirm("clean-install", restore = false, understood = false) } },
    Scene("5.36") { Shell("Connecting to vps-douala-01…", Status.Connecting) },
    Scene("5.37", keyboard = 229) { Shell(STATUS) },
    Scene("5.38") { Shell("Welcome to Ubuntu 24.04.4 LTS\n\n$PROMPT") { TerminalPaste(listOf("apt update", "apt upgrade -y", "systemctl restart nginx")) } },
    Scene("5.39") {
        Shell("${PROMPT}tail -f\n/var/log/nginx/access.log\n198.51.100.8 - GET / 200\n198.51.100.8 - GET /style.css 200\n\n\u001b[91mConnection lost.", Status.Closed)
    },
    // Not on the boards: loading, the real computation of the charts, and what full-screen programs draw.
    Scene("5.21-real") { UsageScreen(UsageRange.Day, UsageContent.Ready(usageView(measured, UsageRange.Day, NOW)!!)) },
    Scene("5.21-wait") { UsageScreen(UsageRange.Day, UsageContent.Loading) },
    Scene("5.21-de", "de", fontScale = 1.5f) { UsageScreen(UsageRange.Day, UsageContent.Ready(usageView(measured, UsageRange.Hour, NOW)!!)) },
    Scene("5.23-ar", "ar") { AccessScreen(douala) },
    Scene("5.23-wait") { AccessScreen(null) },
    Scene("5.28-wait") { SnapshotsScreen(SnapshotsView()) },
    Scene("5.28-de", "de", fontScale = 1.5f) { SnapshotsScreen(SnapshotsView(items = listOf(php, nginx, clean), limit = 3)) },
    Scene("5.37-mc") { Shell(PANELS, cols = 46) },
)
