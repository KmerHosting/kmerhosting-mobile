package com.kmerhosting.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.common.MessagePadding
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.components.CheckMark
import com.kmerhosting.app.ui.components.Chips
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.support.UnreadDot
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.notifications.AlertCategory
import com.kmerhosting.shared.notifications.Event
import com.kmerhosting.shared.notifications.EventArea
import com.kmerhosting.shared.notifications.EventFilter
import com.kmerhosting.shared.notifications.EventWords

/** What the list of notifications shows. */
data class NotificationsView(
    /** Events of the chosen filter; null while nothing is known yet. */
    val events: List<Event>? = null,
    val filter: EventFilter = EventFilter.All,
    val failed: Boolean = false,
    /** Services of the account, for their names. */
    val services: List<Service> = emptyList(),
    /** Chosen lines, or null outside the selection. */
    val selected: Set<String>? = null,
    val confirming: Boolean = false,
    val deleting: Boolean = false,
    val refreshing: Boolean = false,
    val hasMore: Boolean = false,
    val offlineSince: Long? = null,
)

class NotificationsActions(
    val onFilter: (EventFilter) -> Unit = {},
    val onOpen: (Event) -> Unit = {},
    /** Long touch on a line, or a touch during the selection. */
    val onSelect: (Event) -> Unit = {},
    val onEndSelection: () -> Unit = {},
    /** Everything, or the chosen lines during the selection. */
    val onRead: () -> Unit = {},
    val onConfirm: (Boolean) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onMore: () -> Unit = {},
)

@Composable
fun NotificationsScreen(view: NotificationsView, actions: NotificationsActions = NotificationsActions()) {
    val listed = !view.events.isNullOrEmpty()
    val chosen = view.selected?.size ?: 0
    Page(
        top = {
            if (view.selected != null) SelectionBar(chosen, actions)
            else TopBar(t("Notifications")) { if (listed || view.filter != EventFilter.All && view.events != null) IconButton(Carbon.CheckmarkDouble, t("Mark all as read"), onClick = actions.onRead) }
        },
        tab = Tab.Home, padding = if (listed) PaddingValues(0.dp) else MessagePadding, scroll = !listed,
        onRefresh = actions.onRetry.takeIf { view.events != null && view.selected == null }, refreshing = view.refreshing,
        over = {
            if (view.confirming) Modal(
                tn(chosen, "Delete 1 notification?", "Delete {0} notifications?"),
                listOf(
                    ModalButton(t("Cancel"), Kind.Outline, enabled = !view.deleting) { actions.onConfirm(false) },
                    ModalButton(t("Delete"), Kind.Danger, busy = view.deleting, onClick = actions.onDelete),
                ),
                { actions.onConfirm(false) }, closable = !view.deleting,
            ) { ModalText(t("This action cannot be undone.")) }
        },
    ) {
        when {
            view.events == null && view.failed -> Empty(Carbon.WarningAlt, t("Unable to load notifications"), t("Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary, actions.onRetry)
            view.events == null -> NotificationsSkeleton()
            listed -> EventList(view, actions)
            else -> {
                if (view.offlineSince != null) OfflineLine(view.offlineSince)
                if (view.filter != EventFilter.All) Filters(view.filter, actions)
                if (view.filter == EventFilter.Unread) Empty(Carbon.CheckmarkOutline, t("You are up to date"), t("Nothing unread."), Modifier.weight(1f))
                else Empty(Carbon.Notification, t("No notifications"), t("New service and account events will appear here."), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SelectionBar(count: Int, actions: NotificationsActions) =
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        IconButton(Carbon.Close, t("Cancel"), onClick = actions.onEndSelection)
        Txt(tn(count, "1 selected", "{0} selected"), Modifier.weight(1f).padding(start = 4.dp), 18, 24, 600, maxLines = 1)
        IconButton(Carbon.CheckmarkDouble, t("Mark all as read"), onClick = actions.onRead)
        IconButton(Carbon.TrashCan, t("Delete")) { actions.onConfirm(true) }
    }

@Composable
private fun Filters(filter: EventFilter, actions: NotificationsActions) =
    Chips(EventFilter.entries.map { t(it.label) }, filter.ordinal) { actions.onFilter(EventFilter.entries[it]) }

@Composable
private fun EventList(view: NotificationsView, actions: NotificationsActions) {
    val list = rememberLazyListState()
    val events = view.events.orEmpty()
    val nearEnd by remember { derivedStateOf { list.layoutInfo.run { (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 6 } } }
    LaunchedEffect(nearEnd, events.size, view.hasMore) { if (nearEnd && view.hasMore) actions.onMore() }
    val texts = I18n.translator
    val dates = formats
    val words = remember(texts, dates, view.services) { EventWords(texts, dates, view.services) }
    val (today, earlier) = remember(events, dates) { events.partition { isToday(it, dates) } }
    val current = t("Today")
    val before = t("Earlier")
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)) {
        if (view.offlineSince != null) item(key = "offline") { Box(Modifier.padding(bottom = 16.dp)) { OfflineLine(view.offlineSince) } }
        if (view.selected == null) item(key = "filters") { Box(Modifier.padding(bottom = 16.dp)) { Filters(view.filter, actions) } }
        group(current, today, view, words, actions, last = earlier.isEmpty())
        group(before, earlier, view, words, actions, last = true)
        if (view.hasMore) item(key = "more") { Box(Modifier.fillMaxWidth().padding(top = 16.dp), Alignment.Center) { Spinner() } }
    }
}

private fun isToday(event: Event, dates: Formats) = dates.millis(event.occurredAt)?.let(dates::isToday) == true

/** A day and its panel, in separate pieces so that only the visible lines are drawn. */
private fun LazyListScope.group(title: String, events: List<Event>, view: NotificationsView, words: EventWords, actions: NotificationsActions, last: Boolean) {
    if (events.isEmpty()) return
    item(key = title) { Txt(title, Modifier.padding(bottom = 8.dp), 13, 18, 600, kh.t2) }
    itemsIndexed(events, { _, event -> event.id }) { index, event ->
        val top = if (index == 0) 16.dp else 0.dp
        val bottom = if (index == events.lastIndex) 16.dp else 0.dp
        val shape = RoundedCornerShape(top, top, bottom, bottom)
        Column(Modifier.padding(bottom = if (index == events.lastIndex && !last) 16.dp else 0.dp).clip(shape).background(kh.l1)) {
            if (index > 0) Line(Modifier.padding(horizontal = 16.dp))
            EventRow(event, view, words, actions)
        }
    }
}

@Composable
private fun EventRow(event: Event, view: NotificationsView, words: EventWords, actions: NotificationsActions) {
    val said = remember(event, words) { words.list(event) }
    val selection = view.selected
    Row(
        Modifier.fillMaxWidth().press(selected = selection?.contains(event.id), onLong = { actions.onSelect(event) }) { if (selection != null) actions.onSelect(event) else actions.onOpen(event) }
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        if (selection != null) Box(Modifier.padding(top = 1.dp)) { CheckMark(event.id in selection) }
        else Icon(icon(event, view.services), 22.dp, event.tone?.let(kh::of) ?: kh.t2)
        Column(Modifier.weight(1f)) {
            Txt(said.title, size = 15, line = 20, weight = if (event.unread) 600 else 500)
            if (said.text.isNotEmpty()) Txt(said.text, size = 13, line = 18, color = kh.t2)
            val millis = formats.millis(event.occurredAt)
            if (millis != null) Txt(if (formats.isToday(millis)) formats.time(millis) else formats.day(millis), Modifier.padding(top = 4.dp), 13, 18, color = kh.t3)
        }
        if (selection == null && event.unread) UnreadDot(Modifier.padding(top = 6.dp))
    }
}

private fun icon(event: Event, services: List<Service>): ImageVector {
    val category = AlertCategory.of(event)
    return when {
        category == AlertCategory.Replies -> Carbon.Chat
        category == AlertCategory.Security -> Carbon.Security
        category == AlertCategory.Orders -> Carbon.Wallet
        event.type == "service_renewal_succeeded" || event.type?.contains("auto_renew") == true -> Carbon.Renew
        else -> when (EventArea.of(event, services)) {
            EventArea.Vps -> Carbon.VirtualMachine
            EventArea.Hosting -> Carbon.Application
            EventArea.Domains -> Carbon.Earth
            EventArea.Email -> Carbon.Email
            EventArea.Billing -> Carbon.Wallet
            EventArea.Other -> Carbon.Notification
        }
    }
}

@Composable
private fun NotificationsSkeleton() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(48, 76, 56, 82).forEach { Skeleton(Modifier.width(it.dp).height(36.dp), RoundedCornerShape(18.dp)) }
    }
    Rows(listOf(.70f, .62f, .48f, .66f, .54f)) { width ->
        Row(Modifier.fillMaxWidth().height(86.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            Skeleton(Modifier.padding(top = 14.dp).size(22.dp))
            Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
                Skeleton(Modifier.fillMaxWidth(width).height(14.dp))
                Spacer(Modifier.height(9.dp))
                Skeleton(Modifier.fillMaxWidth(.78f).height(11.dp))
                Spacer(Modifier.height(9.dp))
                Skeleton(Modifier.fillMaxWidth(.24f).height(11.dp))
            }
        }
    }
}
