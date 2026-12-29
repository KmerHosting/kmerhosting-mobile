package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.VpsKind
import com.kmerhosting.shared.vps.VpsSnapshot
import com.kmerhosting.shared.vps.VpsWork

data class SnapshotsView(
    val kind: VpsKind = VpsKind.Lxc,
    /** Newest first; null while it is not known. */
    val items: List<VpsSnapshot>? = null,
    val limit: Int? = null,
    val work: VpsWork? = null,
    /** The person may create one, and the server accepts it now. */
    val create: Boolean = true,
    /** The same, for restoring and deleting. */
    val change: Boolean = true,
    val error: ApiError? = null,
)

internal val PageMargins = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)

/** A message in the middle of the screen is centered on all of the height. */
internal val EmptyMargins = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp)

@Composable
fun SnapshotsScreen(
    view: SnapshotsView, onCreate: () -> Unit = {}, onOpen: (VpsSnapshot) -> Unit = {}, onRetry: () -> Unit = {},
    refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, over: @Composable BoxScope.() -> Unit = {},
) = Page({ TopBar(t("Snapshots")) }, Tab.Services, if (view.items?.isEmpty() == true && view.work == null) EmptyMargins else PageMargins, onRefresh = onRefresh, refreshing = refreshing, over = over) {
    val items = view.items
    val coming = (view.work as? VpsWork.CreateSnapshot)?.name?.takeIf { name -> items.orEmpty().none { it.name == name } }
    val used = items.orEmpty().size + if (coming != null) 1 else 0
    when {
        items == null && view.error != null -> VpsProblem(view.error, onRetry)
        items == null -> {
            Skeleton(Modifier.padding(vertical = 3.dp).size(84.dp, 14.dp))
            Rows(listOf(.52f to .46f, .38f to .46f)) { (name, date) -> Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(name, date, end = false) } }
            Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
        }
        used == 0 -> Empty(
            Carbon.Camera, t("No snapshots yet"), t("A snapshot saves the state of your server, so you can go back to it after a mistake."), Modifier.weight(1f),
            t("Create snapshot").takeIf { view.create }, Kind.Primary, onCreate,
        )
        else -> {
            if (view.limit != null) Sub(t("{0} of {1} used", used, view.limit))
            Rows(listOfNotNull(coming?.let { VpsSnapshot(it) }) + items) { snapshot -> SnapshotRow(snapshot, view, snapshot.name == coming) { onOpen(snapshot) } }
            val full = view.limit != null && used >= view.limit
            if (full && coming == null) Note(Mood.Info, t("No snapshot left"), t("Delete one to create another."))
            if (view.create) KhButton(t("Create snapshot"), Modifier.fillMaxWidth(), icon = Carbon.Add, enabled = !full && view.work == null, onClick = onCreate)
        }
    }
}

@Composable
private fun SnapshotRow(snapshot: VpsSnapshot, view: SnapshotsView, creating: Boolean, onOpen: () -> Unit) {
    val doing = when (val work = view.work) {
        is VpsWork.CreateSnapshot -> if (creating) t("Creating…") else null
        is VpsWork.RestoreSnapshot -> if (work.name == snapshot.name) t("Restoring…") else null
        is VpsWork.DeleteSnapshot -> if (work.name == snapshot.name) t("Deleting…") else null
        else -> null
    }
    val open = view.change && view.work == null
    Row(
        Modifier.fillMaxWidth().then(if (open) Modifier.tap(onClick = onOpen) else Modifier).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (doing != null) Box(Modifier.size(22.dp), Alignment.Center) { Spinner(20.dp) } else Icon(Carbon.Camera, 22.dp, kh.t2)
        Column(Modifier.weight(1f)) {
            Txt(snapshot.name, size = 14, line = 20, weight = 500, mono = true)
            (doing ?: snapshotDate(snapshot))?.let { Small(it) }
        }
        if (view.change && !creating) Icon(Carbon.OverflowMenuVertical, 20.dp)
    }
}

/** "Dec 27, 2026, 6:40 PM". */
@Composable
private fun snapshotDate(snapshot: VpsSnapshot): String? {
    val at = formats.millis(snapshot.createdAt) ?: return null
    val date = t("{0}, {1}", formats.fullDay(at), formats.time(at))
    return day(snapshot.expiresAt)?.let { t("{0}, expires {1}", date, it) } ?: date
}
