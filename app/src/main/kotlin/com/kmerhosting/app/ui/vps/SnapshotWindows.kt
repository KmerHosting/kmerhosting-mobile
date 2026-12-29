package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.CheckRow
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.VpsKind
import com.kmerhosting.shared.vps.VpsOutcome
import com.kmerhosting.shared.vps.VpsSnapshot
import com.kmerhosting.shared.vps.VpsStore
import com.kmerhosting.shared.vps.acceptsSnapshotName
import com.kmerhosting.shared.vps.usable
import kotlinx.coroutines.launch

/** Opens the keyboard on the first field of a form that just appeared. */
@Composable
internal fun Modifier.focusFirst(): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) {
        withFrameNanos { }
        focus.requestFocus()
    }
    return focusRequester(focus)
}

/** [typing]: the keyboard opens with the form. */
@Composable
fun BoxScope.SnapshotForm(kind: VpsKind, name: String, error: String? = null, focused: Boolean = false, typing: Boolean = false, onName: (String) -> Unit = {}, onCreate: () -> Unit = {}, onClose: () -> Unit = {}) =
    Sheet(t("Create snapshot"), onClose) {
        // Entry.Search: no capital letter and no correction by the keyboard.
        Field(
            name, onName, if (typing) Modifier.focusFirst() else Modifier, label = t("Snapshot name"), entry = Entry.Search, mono = true, error = error, action = ImeAction.Done, onAction = onCreate, focused = focused,
            help = t(if (kind == VpsKind.Kvm) "Letters, numbers, spaces and hyphens. Maximum 30 characters." else "Lowercase letters, numbers and hyphens. Maximum 48 characters."),
        )
        Spacer(Modifier.height(16.dp))
        KhButton(t("Create snapshot"), Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = onCreate)
    }

@Composable
fun BoxScope.SnapshotMenu(snapshot: VpsSnapshot, onRestore: () -> Unit = {}, onDelete: () -> Unit = {}, onClose: () -> Unit = {}) = Sheet(snapshot.name, onClose) {
    val at = formats.millis(snapshot.createdAt)
    Item(t("Restore"), at?.let { t("Go back to {0}", t("{0}, {1}", formats.day(it), formats.time(it))) }, Carbon.Restart, inset = 0.dp, minHeight = 56.dp, onClick = onRestore)
    Line()
    Item(t("Delete"), icon = Carbon.TrashCan, iconColor = kh.errText, titleColor = kh.errText, inset = 0.dp, minHeight = 56.dp, onClick = onDelete)
}

/** Restoring and deleting cannot be undone: the button waits for the box. */
@Composable
fun BoxScope.SnapshotConfirm(name: String, restore: Boolean, understood: Boolean, onUnderstood: (Boolean) -> Unit = {}, onConfirm: () -> Unit = {}, onClose: () -> Unit = {}) = Modal(
    t(if (restore) "Restore snapshot?" else "Delete snapshot?"),
    listOf(ModalButton(t("Cancel"), Kind.Outline, onClick = onClose), ModalButton(t(if (restore) "Restore" else "Delete"), Kind.Danger, enabled = understood, onClick = onConfirm)),
    onClose,
) {
    ModalText(t(if (restore) "All changes made after snapshot {0} will be lost." else "Snapshot {0} will be permanently deleted.", name))
    CheckRow(t("I understand that this cannot be undone."), understood, onChange = onUnderstood)
}

private sealed interface SnapshotWindow {
    data object Create : SnapshotWindow
    data class Menu(val snapshot: VpsSnapshot) : SnapshotWindow
    data class Confirm(val snapshot: VpsSnapshot, val restore: Boolean) : SnapshotWindow
    class Offline(val retry: () -> Unit) : SnapshotWindow
}

@Composable
internal fun SnapshotsLive(store: VpsStore, rights: VpsRights) {
    val state by store.state.collectAsState()
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    var window by remember { mutableStateOf<SnapshotWindow?>(null) }
    var name by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<ApiError?>(null) }
    var read by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    // The page of the server says "none" too when its host did not answer; this reading tells the difference.
    suspend fun load() {
        try {
            store.refreshSnapshots()
            read = true
            failure = null
        } catch (error: ApiError) {
            failure = error
        }
    }
    val online = platform.isOnline()
    LaunchedEffect(store, online) { load() }
    KeepFresh(store)

    fun connected(action: () -> Unit) {
        window = if (platform.online()) null else SnapshotWindow.Offline { connected(action) }
        if (window == null) action()
    }
    fun ended(outcome: VpsOutcome, done: String?) {
        if (outcome is VpsOutcome.Failed) toasts.show(Mood.Error, refusal(outcome.error)) else if (outcome == VpsOutcome.Done && done != null) toasts.show(Mood.Ok, done)
    }
    val vps = state.detail
    val items = vps?.snapshots
    fun create() {
        val wanted = name.trim()
        nameError = when {
            !acceptsSnapshotName(store.kind, wanted) -> t(if (store.kind == VpsKind.Kvm) "Letters, numbers, spaces and hyphens. Maximum 30 characters." else "Lowercase letters, numbers and hyphens. Maximum 48 characters.")
            items.orEmpty().any { it.name == wanted } -> t("This name is already used.")
            else -> null
        }
        if (nameError == null) connected { store.createSnapshot(wanted) { ended(it, null) } }
    }
    val usable = vps?.usable == true
    SnapshotsScreen(
        SnapshotsView(store.kind, items?.takeIf { it.isNotEmpty() || read }, vps?.snapshotLimit, state.work, rights.manage && usable, rights.delete && usable, failure ?: state.error.takeIf { vps == null }),
        onCreate = { name = ""; nameError = null; window = SnapshotWindow.Create },
        onOpen = { window = SnapshotWindow.Menu(it) },
        onRetry = { failure = null; scope.launch { store.refresh(); load() } },
        refreshing = refreshing,
        onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } },
    ) {
        when (val shown = window) {
            SnapshotWindow.Create -> SnapshotForm(store.kind, name, nameError, typing = true, onName = { name = it; nameError = null }, onCreate = ::create) { window = null }
            is SnapshotWindow.Menu -> SnapshotMenu(shown.snapshot, { window = SnapshotWindow.Confirm(shown.snapshot, true) }, { window = SnapshotWindow.Confirm(shown.snapshot, false) }) { if (window == shown) window = null }
            is SnapshotWindow.Confirm -> {
                var understood by remember(shown) { mutableStateOf(false) }
                SnapshotConfirm(shown.snapshot.name, shown.restore, understood, { understood = it }, {
                    connected {
                        if (shown.restore) store.restoreSnapshot(shown.snapshot) { ended(it, t("Snapshot restored")) } else store.deleteSnapshot(shown.snapshot) { ended(it, null) }
                    }
                }) { window = null }
            }
            is SnapshotWindow.Offline -> VpsOffline(shown.retry) { window = null }
            null -> Unit
        }
    }
}
