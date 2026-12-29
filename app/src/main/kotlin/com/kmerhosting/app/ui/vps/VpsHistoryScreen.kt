package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.vps.ActivityAuthor
import com.kmerhosting.shared.vps.ActivityKind
import com.kmerhosting.shared.vps.VpsActivity
import com.kmerhosting.shared.vps.VpsEvent
import com.kmerhosting.shared.vps.VpsHistory
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** What the history draws. [lines] is null until the first answer. */
data class VpsHistoryView(
    val lines: List<VpsActivity>? = null,
    /** Older lines exist and are read when the list is scrolled to its end. */
    val more: Boolean = false,
    /** Moment of the lines when the phone is offline, or null. */
    val offlineSince: Long? = null,
    /** False on somebody else's account: "You" is then the member, not the owner. */
    val owner: Boolean = true,
    /** E-mail of the person who holds the phone. */
    val me: String = "",
)

@Composable
fun VpsHistoryScreen(view: VpsHistoryView, refreshing: Boolean = false, onRefresh: () -> Unit = {}, onMore: () -> Unit = {}) {
    val list = rememberLazyListState()
    LaunchedEffect(list, view.more, view.lines?.size) {
        if (view.more) snapshotFlow { list.layoutInfo.run { (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 1 } }.distinctUntilChanged().filter { it }.collect { onMore() }
    }
    val days = days(view.lines.orEmpty())
    Page(top = { TopBar(t("Activity")) }, tab = Tab.Services, padding = PaddingValues(0.dp), scroll = view.lines?.isEmpty() == true, onRefresh = onRefresh, refreshing = refreshing) {
        if (view.lines?.isEmpty() == true) return@Page Empty(Carbon.RecentlyViewed, t("No activity yet"), t("The actions made on this server appear here."), Modifier.weight(1f))
        LazyColumn(Modifier.weight(1f), list, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (view.offlineSince != null) item { VpsStrip(Carbon.WifiOff, offlineSince(view.offlineSince), 10) }
            if (view.lines == null) item { SkeletonLines(5) }
            else items(days, key = { it.second.first().id }) { (day, lines) -> Day(day, lines, view) }
            if (view.more) item { SkeletonLines(1) }
        }
    }
}

/** Lines of the same day together, newest first. The day is null when a line has no date. */
@Composable
private fun days(lines: List<VpsActivity>): List<Pair<String?, List<VpsActivity>>> = remember(lines, formats) {
    lines.groupBy { line -> formats.millis(line.at)?.let(formats::fullDay) }.values.map { day ->
        val at = formats.millis(day.first().at)
        (if (at == null) null else if (formats.isToday(at)) t("Today") else formats.longDay(at)) to day
    }
}

@Composable
private fun Day(name: String?, lines: List<VpsActivity>, view: VpsHistoryView) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (name != null) Txt(name, size = 13, line = 18, weight = 600, color = kh.t2)
    Rows(lines) { line ->
        val time = formats.millis(line.at)?.let(formats::time)
        val author = author(line.author, view)
        Item(if (line.known) t(line.title) else line.title, if (time == null) author else t("{0}, {1}", author, time), icon(line.kind)) {
            when {
                line.failed -> Status(t("Failed"), kh.err)
                line.pending -> Status(t("In progress"), kh.link)
                else -> Status(t("Done"), kh.ok)
            }
        }
    }
}

@Composable
private fun SkeletonLines(count: Int) = Rows(List(count) { it }) { Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(if (it % 2 == 0) .44f else .58f, .5f) } }

private fun author(author: ActivityAuthor, view: VpsHistoryView): String = when (author) {
    ActivityAuthor.Owner -> t(if (view.owner) "You" else "Owner")
    is ActivityAuthor.Member -> if (author.email.equals(view.me, ignoreCase = true)) t("You") else author.email
    ActivityAuthor.Billing -> t("Automatic billing")
    ActivityAuthor.Platform -> "KmerHosting"
}

private fun icon(kind: ActivityKind): ImageVector = when (kind) {
    ActivityKind.Start -> Carbon.PlayOutline
    ActivityKind.Restart -> Carbon.Restart
    ActivityKind.Freeze -> Carbon.Snowflake
    ActivityKind.Stop -> Carbon.StopOutline
    ActivityKind.Password, ActivityKind.Access -> Carbon.Password
    ActivityKind.Snapshot -> Carbon.Camera
    ActivityKind.Reinstall -> Carbon.Renew
    ActivityKind.Terminal -> Carbon.Terminal
    ActivityKind.Domain -> Carbon.Earth
    ActivityKind.Renewal -> Carbon.Renew
    ActivityKind.Suspended -> Carbon.Locked
    ActivityKind.Cancellation -> Carbon.Close
    ActivityKind.Traffic -> Carbon.Network3
    ActivityKind.Other -> Carbon.RecentlyViewed
}

@Composable
internal fun VpsHistoryLive(id: String) {
    val open = openVps(id)
    val store = open.store ?: return VpsHistoryScreen(VpsHistoryView())
    val state by store.state.collectAsState()
    val online = LocalPlatform.current.isOnline()
    val scope = rememberCoroutineScope()
    // The first page is already there with the server; the next ones are read on the way down.
    val first = state.detail?.events?.takeIf { it.isNotEmpty() }
    var pages by remember(store) { mutableStateOf<List<VpsEvent>?>(null) }
    var next by remember(store) { mutableStateOf<String?>(null) }
    var error by remember(store) { mutableStateOf<ApiError?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var reading by remember(store) { mutableStateOf(false) }

    suspend fun read(before: String?) {
        if (reading) return
        reading = true
        try {
            val page = store.history(before)
            pages = if (before == null) page.items else pages.orEmpty() + page.items
            next = page.next
            error = null
        } catch (failure: ApiError) {
            error = failure
        } finally {
            reading = false
        }
    }
    LaunchedEffect(store, online) { if (online || pages == null) read(null) }

    val events = pages ?: first
    val failure = error
    if (events == null && failure != null) {
        return Page(top = { TopBar(t("Activity")) }, tab = Tab.Services) { VpsProblem(failure) { scope.launch { read(null) } } }
    }
    val lines = remember(events) { events?.let(VpsHistory::of) }
    val summary = open.account.data?.summary
    VpsHistoryScreen(
        VpsHistoryView(lines, next != null && failure == null, state.savedAt.takeIf { (!online || failure?.offline == true) && it > 0 }, open.rights.owner, summary?.member?.email ?: summary?.user?.email.orEmpty()),
        refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                read(null)
                refreshing = false
            }
        },
        onMore = { scope.launch { read(next) } },
    )
}
