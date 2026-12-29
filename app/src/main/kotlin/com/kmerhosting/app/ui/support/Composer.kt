package com.kmerhosting.app.ui.support

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.ButtonPair
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.app.ui.theme.textStyle
import com.kmerhosting.shared.support.SupportLimits

/** Reply field under a conversation: it grows with the text, up to six lines. */
@Composable
internal fun Composer(view: TicketView, actions: TicketActions, focused: Boolean) = Column(Modifier.fillMaxWidth()) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(kh.line))
    if (view.files.isNotEmpty()) Rows(view.files, Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)) { FileRow(it, !view.sending) { actions.onRemove(it) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
        Box(Modifier.size(40.dp, 44.dp).tap(!view.sending && view.files.size < SupportLimits.FILES, CircleShape, onClick = actions.onAttach), Alignment.Center) {
            Icon(Carbon.Attachment, 22.dp, label = t("Add attachments"))
        }
        val source = remember { MutableInteractionSource() }
        val hasFocus by source.collectIsFocusedAsState()
        val focus = hasFocus || focused
        val hint = t(if (view.ticket?.closed == true) "Reply to reopen" else "Write your reply…")
        val shape = RoundedCornerShape(22.dp)
        BasicTextField(
            view.reply, { if (!view.sending) actions.onReply(it.take(SupportLimits.REPLY)) },
            Modifier.weight(1f).semantics { contentDescription = hint },
            textStyle = textStyle(15, 22), maxLines = 6, cursorBrush = SolidColor(kh.link), interactionSource = source,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(kh.bg)
                        .border(if (focus) 2.dp else 1.dp, if (focus) kh.link else kh.field, shape).padding(horizontal = 17.dp, vertical = 11.dp),
                ) {
                    if (view.reply.isEmpty()) Txt(hint, size = 15, line = 22, color = kh.t3, maxLines = 1)
                    inner()
                }
            },
        )
        val ready = view.reply.isNotBlank()
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (ready) kh.brand else kh.l1).tap(ready && !view.sending, CircleShape, onClick = actions.onSend), Alignment.Center) {
            val color = if (ready) Color.White else kh.t3
            if (view.sending) Spinner(18.dp, color) else Icon(Carbon.SendFilled, 20.dp, color, flip = true, label = t("Send"))
        }
    }
}

/** The opinion about a closed request. It is kept at the first touch; the comment may follow. */
data class RatingView(
    /** True: helpful. Null: no answer yet. */
    val helpful: Boolean? = null,
    val comment: String = "",
    /** Given and thanked for; it can still be changed. */
    val done: Boolean = false,
    /** The answer is on its way. */
    val saving: Boolean = false,
    /** The comment is on its way. */
    val sending: Boolean = false,
)

@Composable
internal fun Rating(view: RatingView, actions: TicketActions) = Panel(padding = PaddingValues(16.dp)) {
    if (view.done) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (view.helpful == true) Icon(Carbon.ThumbsUpFilled, 20.dp, kh.link) else Icon(Carbon.ThumbsDown, 20.dp, kh.link)
            Column {
                Txt(t("Thanks for your feedback"), size = 15, line = 20, weight = 600)
                Link(t("Change"), onClick = actions.onChangeRating)
            }
        }
        return@Panel
    }
    H2(t("Was this request handled well?"))
    ButtonPair(Modifier.padding(top = 12.dp).height(IntrinsicSize.Min)) {
        val open = !view.saving && !view.sending
        KhButton(t("Helpful"), Modifier.weight(1f).fillMaxHeight(), if (view.helpful == true) Kind.Tertiary else Kind.Outline, Carbon.ThumbsUp, open || view.helpful == true, height = 44.dp) { if (open) actions.onRate(true) }
        KhButton(t("Not helpful"), Modifier.weight(1f).fillMaxHeight(), if (view.helpful == false) Kind.Tertiary else Kind.Outline, Carbon.ThumbsDown, open || view.helpful == false, height = 44.dp) { if (open) actions.onRate(false) }
    }
    if (view.helpful != null) {
        Field(
            view.comment, { actions.onComment(it.take(SupportLimits.COMMENT)) }, Modifier.padding(top = 12.dp),
            label = t(if (view.helpful) "What went well? (optional)" else "What could we do better? (optional)"),
        )
        KhButton(t("Send"), Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !view.saving, busy = view.sending, height = 44.dp, onClick = actions.onSendComment)
    }
}
