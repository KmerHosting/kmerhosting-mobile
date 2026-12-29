package com.kmerhosting.app.ui.support

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.common.MessagePadding
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Chips
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SearchField
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.TabTitle
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.support.Priority
import com.kmerhosting.shared.support.Ticket
import com.kmerhosting.shared.support.TicketFilter
import com.kmerhosting.shared.support.matching

/** What the list of requests shows. */
data class TicketsView(
    /** Null while nothing is known yet. */
    val tickets: List<Ticket>? = null,
    val failed: Boolean = false,
    val search: String = "",
    val filter: TicketFilter = TicketFilter.All,
    /** Requests with an answer to read. */
    val unread: Set<String> = emptySet(),
    val refreshing: Boolean = false,
    /** Set when the list comes from this phone, without a network. */
    val offlineSince: Long? = null,
)

@Composable
fun TicketsScreen(
    view: TicketsView,
    onSearch: (String) -> Unit = {},
    onFilter: (TicketFilter) -> Unit = {},
    onOpen: (Ticket) -> Unit = {},
    onNew: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val shown = view.tickets?.matching(view.filter, view.search)
    Page(
        { TabTitle(t("Support")) { IconButton(Carbon.Add, t("New request"), onClick = onNew) } }, Tab.Support,
        padding = if (shown.isNullOrEmpty()) MessagePadding else PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        onRefresh = onRetry.takeIf { view.tickets != null }, refreshing = view.refreshing,
    ) {
        if (view.offlineSince != null) OfflineLine(view.offlineSince)
        when {
            shown == null && view.failed -> Empty(
                Carbon.WarningAlt, t("Unable to load your requests"), t("You can still write to support@kmerhosting.com."),
                Modifier.weight(1f), t("Try again"), Kind.Primary, onRetry,
            )
            shown == null -> TicketsSkeleton()
            view.tickets.isEmpty() -> Empty(
                Carbon.Chat, t("No support requests yet"), t("Ask us anything about your services. We reply here and by email."),
                Modifier.weight(1f), t("New request"), Kind.Primary, onNew,
            )
            else -> {
                SearchField(view.search, t("Search by subject or reference"), onChange = onSearch)
                Chips(TicketFilter.entries.map { t(it.label) }, view.filter.ordinal) { onFilter(TicketFilter.entries[it]) }
                if (shown.isNotEmpty()) Rows(shown) { TicketRow(it, it.id in view.unread) { onOpen(it) } }
                else Empty(Carbon.Search, t("No request matches"), t("Check the reference or clear your search."), Modifier.weight(1f), t("Clear search")) {
                    onSearch("")
                    onFilter(TicketFilter.All)
                }
            }
        }
    }
}

@Composable
private fun TicketRow(ticket: Ticket, unread: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(onClick = onClick).heightIn(min = 86.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Txt(ticket.subject, size = 15, line = 20, weight = 600, maxLines = 1)
        Txt(detail(ticket), size = 13, line = 18, color = kh.t2, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        val (word, tone) = ticket.state
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Status(t(word), kh.of(tone))
            ticket.priority?.let { PriorityWord(it) }
        }
    }
    if (unread) UnreadDot()
    Chevron()
}

/** "Priority High", beside the state of a request. */
@Composable
internal fun PriorityWord(priority: Priority) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Txt(t("Priority"), size = 13, line = 18, color = kh.t2, maxLines = 1)
    Txt(t(priority.label), size = 13, line = 18, weight = 500, color = if (priority == Priority.High) kh.errText else kh.t1, maxLines = 1)
}

private fun detail(ticket: Ticket): String {
    val millis = formats.millis(ticket.date) ?: return ticket.reference
    return if (formats.isToday(millis)) t("{0}, today", ticket.reference) else t("{0}, {1}", ticket.reference, formats.day(millis))
}

@Composable
fun UnreadDot(modifier: Modifier = Modifier) {
    val label = t("Unread")
    Box(modifier.size(8.dp).background(kh.link, CircleShape).semantics { contentDescription = label })
}

@Composable
private fun TicketsSkeleton() {
    Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(48, 72, 76).forEach { Skeleton(Modifier.width(it.dp).height(36.dp), RoundedCornerShape(18.dp)) }
    }
    Rows(listOf(.70f, .74f, .66f, .58f)) { width ->
        Column(Modifier.fillMaxWidth().height(86.dp).padding(horizontal = 16.dp), Arrangement.Center) {
            Skeleton(Modifier.fillMaxWidth(width).height(14.dp))
            Spacer(Modifier.height(8.dp))
            Skeleton(Modifier.fillMaxWidth(.46f).height(11.dp))
            Spacer(Modifier.height(9.dp))
            Skeleton(Modifier.fillMaxWidth(.26f).height(11.dp))
        }
    }
}
