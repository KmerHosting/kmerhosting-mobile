package com.kmerhosting.app.ui.support

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.support.Attachment
import com.kmerhosting.shared.support.Message
import com.kmerhosting.shared.support.Ticket

enum class TicketWindow { Menu, Close }

/** What a conversation shows. */
data class TicketView(
    val ticket: Ticket?,
    /** Null while it loads. */
    val messages: List<Message>? = null,
    /** Text of a reply that did not leave. */
    val unsent: String? = null,
    val retrying: Boolean = false,
    val reply: String = "",
    val files: List<PickedFile> = emptyList(),
    val sending: Boolean = false,
    /** Id of the attachment that is being read. */
    val downloading: String? = null,
    /** The question about the request; null as long as it is not closed. */
    val rating: RatingView? = null,
    val window: TicketWindow? = null,
    val closing: Boolean = false,
    val offlineSince: Long? = null,
)

class TicketActions(
    val onWindow: (TicketWindow?) -> Unit = {},
    val onCopy: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onReply: (String) -> Unit = {},
    val onAttach: () -> Unit = {},
    val onRemove: (PickedFile) -> Unit = {},
    val onSend: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onFile: (Attachment) -> Unit = {},
    val onRate: (Boolean) -> Unit = {},
    val onComment: (String) -> Unit = {},
    val onSendComment: () -> Unit = {},
    val onChangeRating: () -> Unit = {},
)

@Composable
fun TicketScreen(view: TicketView, actions: TicketActions = TicketActions(), focused: Boolean = false) = Page(
    top = {
        Column {
            TopBar { if (view.ticket != null) IconButton(Carbon.OverflowMenuVertical, t("Actions")) { actions.onWindow(TicketWindow.Menu) } }
            if (view.ticket != null) Header(view.ticket)
        }
    },
    tab = Tab.Support, padding = PaddingValues(0.dp), gap = 0.dp, scroll = false,
    footer = { if (view.messages != null) Composer(view, actions, focused) },
    over = {
        val ticket = view.ticket
        when (view.window) {
            TicketWindow.Menu -> Sheet(ticket?.reference, { actions.onWindow(null) }) {
                Item(t("Copy reference"), icon = Carbon.Copy, minHeight = 56.dp, inset = 0.dp, onClick = actions.onCopy)
                if (ticket?.closed == false) {
                    Line()
                    Item(t("Close request"), icon = Carbon.CheckmarkOutline, minHeight = 56.dp, inset = 0.dp) { actions.onWindow(TicketWindow.Close) }
                }
            }
            TicketWindow.Close -> Modal(
                t("Close this request?"),
                listOf(ModalButton(t("Cancel"), Kind.Outline, enabled = !view.closing) { actions.onWindow(null) }, ModalButton(t("Close request"), busy = view.closing, onClick = actions.onClose)),
                { actions.onWindow(null) }, closable = !view.closing,
            ) { ModalText(t("You can reopen it at any time by replying.")) }
            null -> Unit
        }
    },
) {
    val scroll = rememberScrollState()
    // The newest message is the one to read, and it stays in view above the keyboard.
    LaunchedEffect(view.messages?.size, view.unsent, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        if (view.offlineSince != null) OfflineLine(view.offlineSince)
        if (view.messages == null) MessagesSkeleton()
        view.messages?.forEach { MessageBubble(it, view.downloading, actions.onFile) }
        if (view.unsent != null) Unsent(view.unsent, view.retrying, actions.onRetry)
        if (view.rating != null) Rating(view.rating, actions)
    }
}

@Composable
private fun Header(ticket: Ticket) = Column(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        H2(ticket.subject)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val (word, tone) = ticket.state
            Status(t(word), kh.of(tone))
            Small(ticket.reference)
        }
        ticket.priority?.let {
            Spacer(Modifier.height(4.dp))
            PriorityWord(it)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(kh.line))
}

private val MyShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
private val TheirShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)

@Composable
private fun ColumnScope.MessageBubble(message: Message, downloading: String?, onFile: (Attachment) -> Unit) = Column(
    Modifier.align(if (message.mine) Alignment.End else Alignment.Start).widthIn(max = 300.dp)
        .clip(if (message.mine) MyShape else TheirShape).background(if (message.mine) kh.myMessage else kh.l1).padding(horizontal = 14.dp, vertical = 12.dp),
) {
    val author = if (message.mine) t("You") else message.authorName?.takeIf { it.isNotBlank() } ?: t("KmerHosting support")
    Txt(t("{0}, {1}", author, moment(message.createdAt)), size = 12, line = 16, color = kh.t2)
    Spacer(Modifier.height(4.dp))
    SelectionContainer { Txt(message.body) }
    message.attachments.forEach { file ->
        val shape = RoundedCornerShape(10.dp)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.height(36.dp).clip(shape).border(1.dp, kh.field, shape).tap(downloading == null, shape) { onFile(file) }.padding(horizontal = 11.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            if (downloading == file.id) Spinner(18.dp) else Icon(Carbon.Document, 18.dp)
            Txt(file.name, size = 13, line = 18, maxLines = 1)
        }
    }
}

/** The hour today, the day and the hour before. */
private fun moment(iso: String): String {
    val millis = formats.millis(iso) ?: return ""
    return if (formats.isToday(millis)) formats.time(millis) else t("{0}, {1}", formats.day(millis), formats.time(millis))
}

@Composable
private fun ColumnScope.Unsent(text: String, retrying: Boolean, onRetry: () -> Unit) = Column(
    Modifier.align(Alignment.End), Arrangement.spacedBy(6.dp), Alignment.End,
) {
    Box(Modifier.alpha(.7f).widthIn(max = 300.dp).clip(MyShape).background(kh.myMessage).padding(horizontal = 14.dp, vertical = 12.dp)) { Txt(text) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (retrying) Spinner(16.dp) else Icon(Carbon.WarningFilled, 16.dp, kh.errText)
        Txt(t("Not sent."), size = 13, line = 18, color = kh.errText)
        Link(t("Try again"), size = 13, line = 18, enabled = !retrying, onClick = onRetry)
    }
}

@Composable
private fun ColumnScope.MessagesSkeleton() {
    Skeleton(Modifier.align(Alignment.End).size(300.dp, 98.dp), MyShape)
    Skeleton(Modifier.size(300.dp, 78.dp), TheirShape)
}
