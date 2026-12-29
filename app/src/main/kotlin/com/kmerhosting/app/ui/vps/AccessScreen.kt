package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.VpsDetail
import com.kmerhosting.shared.vps.VpsStore
import kotlinx.coroutines.launch

/** [onCopy]: the value, then the sentence that confirms it. */
@Composable
fun AccessScreen(vps: VpsDetail?, error: ApiError? = null, onRetry: () -> Unit = {}, onCopy: (String, String) -> Unit = { _, _ -> }) = Page({ TopBar(t("Access and ports")) }, Tab.Services) {
    val host = vps?.sshHost ?: vps?.ipv4
    if (host != null) Connect(vps!!, host, onCopy)
    val port = vps?.sshPort
    if (port != null) Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
        H2(t("Your ports"))
        Sub(t("Each port reaches the same port number on your server."), Modifier.padding(vertical = 4.dp))
        val copied = t("Port copied.")
        PortRow("$port", "SSH", "TCP", line = false) { onCopy("$port", copied) }
        PortRow("$port", t("Your services"), "UDP", line = true) { onCopy("$port", copied) }
        vps.extraPorts?.let { extra ->
            val range = "${extra.start}-${extra.end}"
            PortRow(range, tn(extra.count, "1 extra port", "{0} extra ports"), "TCP, UDP", line = true) { onCopy(range, t("Ports copied.")) }
        }
    }
    if (host == null) if (error != null) VpsProblem(error, onRetry) else AccessSkeleton()
}

@Composable
private fun Connect(vps: VpsDetail, host: String, onCopy: (String, String) -> Unit) = Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
    val command = if (vps.sshPort != null) "ssh -p ${vps.sshPort} ${vps.user}@$host" else "ssh ${vps.user}@$host"
    H2(t("Connect over SSH"))
    Sub(t("Paste this command in a terminal, or enter these details in your SSH app."), Modifier.padding(top = 4.dp, bottom = 12.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(kh.bg).tap(label = t("Copy")) { onCopy(command, t("Command copied.")) }
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Txt(command, Modifier.weight(1f), 12.5, 18, mono = true)
        Icon(Carbon.Copy, 18.dp, kh.link)
    }
    Spacer(Modifier.height(4.dp))
    VpsCopyRow(t(if (vps.sshHost != null) "Shared IPv4" else "Address"), host, false) { onCopy(host, t("Address copied.")) }
    vps.sshPort?.let { port -> VpsCopyRow(t("Port"), "$port", true) { onCopy("$port", t("Port copied.")) } }
    VpsCopyRow(t("User"), vps.user, true) { onCopy(vps.user, t("User copied.")) }
}

@Composable
private fun PortRow(port: String, name: String, kind: String, line: Boolean, onCopy: () -> Unit) = Column {
    if (line) Line()
    Row(Modifier.fillMaxWidth().tap(label = t("Copy"), onClick = onCopy).heightIn(min = 56.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(port, size = 14, line = 20, mono = true)
            Small(name)
        }
        Small(kind)
        Icon(Carbon.Copy, 18.dp, kh.link)
    }
}

@Composable
private fun AccessSkeleton() {
    for (row in listOf(48.dp, 56.dp)) Panel {
        Skeleton(Modifier.padding(vertical = 3.dp).fillMaxWidth(.46f).height(16.dp))
        Skeleton(Modifier.padding(top = 7.dp).fillMaxWidth(.92f).height(14.dp))
        Skeleton(Modifier.padding(top = 6.dp, bottom = 3.dp).fillMaxWidth(.5f).height(14.dp))
        repeat(3) {
            Row(Modifier.fillMaxWidth().height(row), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Skeleton(Modifier.size(72.dp, 12.dp))
                Skeleton(Modifier.size(128.dp, 14.dp))
            }
        }
    }
}

@Composable
internal fun AccessLive(store: VpsStore) {
    val state by store.state.collectAsState()
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    KeepFresh(store)
    AccessScreen(state.detail, state.error, { scope.launch { store.refresh() } }) { value, said ->
        platform.copy(value)
        toasts.show(Mood.Ok, said)
    }
}
