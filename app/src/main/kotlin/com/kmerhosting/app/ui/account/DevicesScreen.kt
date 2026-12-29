package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.Device
import com.kmerhosting.shared.account.DevicesApi
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

/** "Chrome on Windows", or what is known of it. */
internal val Device.title: String get() {
    val app = app
    val system = system
    return if (app != null && system != null) t("{0} on {1}", app, system) else app ?: system ?: address ?: t("Unknown device")
}

/** Where and when: "41.202.207.12, today at 7:12 AM". The place is the address of the network, when it is known. */
internal val Device.detail: String get() {
    val place = address
    if (current) return if (place != null) t("{0}, now", place) else t("Now")
    val at = formats.millis(lastSeenAt) ?: return place.orEmpty()
    return when {
        formats.isToday(at) -> if (place != null) t("{0}, today at {1}", place, formats.time(at)) else t("{0}, {1}", t("Today"), formats.time(at))
        else -> if (place != null) t("{0}, {1}", place, formats.day(at)) else formats.day(at)
    }
}

/** [devices] is null while they load. */
@Composable
fun DevicesScreen(
    devices: List<Device>?,
    onSignOut: (Device) -> Unit = {},
    onSignOutOthers: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(top = { TopBar(t("Connected devices")) }, tab = Tab.Account, onRefresh = onRefresh, refreshing = refreshing, over = over) {
    if (devices == null) {
        Skeleton(Modifier.padding(vertical = 3.dp).fillMaxWidth(.72f).height(14.dp))
        Rows({ Panelled(.60f, .38f) }, { Panelled(.52f, .58f) }, { Panelled(.48f, .36f) })
        Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
        return@Page
    }
    Sub(t("Sign out any device you do not recognize."))
    Rows(devices) { device ->
        Item(device.title, device.detail, if (device.handheld) Carbon.Mobile else Carbon.Laptop, lines = 2) {
            if (device.current) Status(t("This device"), kh.ok) else Link(t("Sign out")) { onSignOut(device) }
        }
    }
    if (devices.any { !it.current }) KhButton(t("Sign out other devices"), Modifier.fillMaxWidth(), Kind.Outline, onClick = onSignOutOthers)
}

@Composable
private fun Panelled(first: Float, second: Float) = Column(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second) }

@Composable
fun BoxScope.DeviceWindow(name: String, busy: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) = Modal(
    t("Sign out {0}?", name),
    listOf(ModalButton(t("Cancel"), Kind.Outline, enabled = !busy, onClick = onClose), ModalButton(t("Sign out"), busy = busy, onClick = onConfirm)),
    onClose, closable = !busy,
) { ModalText(t("This device will need to sign in again.")) }

/** Every device that will be signed out is named, like for a single one. */
@Composable
fun BoxScope.OtherDevicesWindow(names: List<String>, busy: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) = Modal(
    t("Sign out other devices"),
    listOf(ModalButton(t("Cancel"), Kind.Outline, enabled = !busy, onClick = onClose), ModalButton(t("Sign out"), busy = busy, onClick = onConfirm)),
    onClose, closable = !busy,
) { ModalText(names.joinToString("\n")) }

private sealed interface Asked {
    data class One(val device: Device) : Asked
    data object Others : Asked
}

@Composable
internal fun DevicesPage() {
    val kmer = LocalKmer.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val gate = rememberGate()
    val api = remember(kmer) { DevicesApi(kmer.backend, kmer.cache) }
    var devices by remember { mutableStateOf(api.saved()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf<Asked?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        loading = true
        failed = false
        try {
            devices = api.load()
        } catch (error: ApiError) {
            // The last known list stays readable.
            if (devices == null) failed = true else toasts.show(Mood.Error, failure(error))
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }
    if (failed) return Failed(t("Connected devices")) { scope.launch { load() } }

    fun confirm(target: Asked) = gate.run {
        busy = true
        scope.launch {
            try {
                val among = devices.orEmpty()
                val others = among.filter { !it.current }
                devices = if (target is Asked.One) api.signOut(target.device, among) else api.signOutOthers(among)
                val name = (target as? Asked.One)?.device ?: others.singleOrNull()
                toasts.show(Mood.Ok, if (name != null) t("{0} is signed out.", name.title) else t("Done"))
            } catch (error: ApiError) {
                toasts.show(Mood.Error, failure(error))
            } finally {
                busy = false
                asked = null
            }
        }
    }

    DevicesScreen(devices, { asked = Asked.One(it) }, { asked = Asked.Others }, { scope.launch { load() } }, loading) {
        val close = { if (!busy) asked = null }
        when (val target = asked) {
            is Asked.One -> DeviceWindow(target.device.title, busy, { confirm(target) }, close)
            Asked.Others -> OtherDevicesWindow(devices.orEmpty().filter { !it.current }.map { it.title }, busy, { confirm(target) }, close)
            null -> Unit
        }
        OfflineWindow(gate)
    }
}
