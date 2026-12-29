package com.kmerhosting.app.ui.domains

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.domains.DnsDraft
import com.kmerhosting.shared.domains.DnsProblems
import com.kmerhosting.shared.domains.DnsRecord
import com.kmerhosting.shared.domains.DnsType
import com.kmerhosting.shared.domains.ttlChoices

data class RecordFormView(
    val draft: DnsDraft = DnsDraft(),
    /** Changing a record that exists, and not adding one. */
    val editing: Boolean = false,
    val problems: DnsProblems = DnsProblems(),
    val saving: Boolean = false,
)

@Composable
fun RecordFormScreen(
    view: RecordFormView,
    onChange: (DnsDraft) -> Unit = {},
    onPickType: () -> Unit = {},
    onPickTtl: () -> Unit = {},
    onSave: () -> Unit = {},
    onDelete: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    /** Workbench only: the value has the cursor. */
    typing: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {},
) {
    val draft = view.draft
    val mail = draft.type == DnsType.MX
    val bars = LocalBars.current
    // The mail form is one field longer: with the keyboard open, only what is typed stays.
    val short = mail && bars.keyboard > bars.bottom
    val focus = LocalFocusManager.current
    val next = { focus.moveFocus(FocusDirection.Down); Unit }
    val change = { new: DnsDraft -> if (!view.saving) onChange(new) }
    Page(
        top = {
            TopBar(t(if (view.editing) "Edit record" else "Add record"), onBack) {
                if (view.editing) IconButton(Carbon.TrashCan, t("Delete"), color = kh.errText, enabled = !view.saving, onClick = onDelete)
            }
        },
        tab = Tab.Services, padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), over = over,
    ) {
        Picker(t("Type"), draft.type.name, !view.saving) { focus.clearFocus(); onPickType() }
        Field(
            draft.host, { change(draft.copy(host = it)) }, label = t("Host"), placeholder = "app", entry = Entry.Url, mono = true,
            help = if (short) null else t("Use @ for the domain itself."), error = view.problems.host?.sentence(),
            enabled = draft.type != DnsType.ALIAS, action = ImeAction.Next, onAction = next,
        )
        Field(
            draft.value, { change(draft.copy(value = it)) }, label = valueLabel(draft.type.name), placeholder = draft.type.example(), entry = Entry.Url, mono = true,
            error = view.problems.value?.sentence(), focused = typing,
            action = if (mail) ImeAction.Next else ImeAction.Done, onAction = if (mail) next else ({ focus.clearFocus() }),
        )
        if (mail) Field(
            draft.priority, { text -> change(draft.copy(priority = text.filter(Char::isDigit).take(5))) }, label = t("Priority"), entry = Entry.Number,
            error = view.problems.priority?.sentence(),
            action = ImeAction.Done, onAction = { focus.clearFocus() },
        )
        if (!short) Picker(t("TTL"), ttlLabel(draft.ttl), !view.saving) { focus.clearFocus(); onPickTtl() }
        KhButton(
            t(if (view.saving) "Saving…" else if (view.editing) "Save record" else "Add record"), Modifier.padding(top = 8.dp).fillMaxWidth(),
            enabled = draft.complete, busy = view.saving,
        ) { focus.clearFocus(); onSave() }
    }
}

/** Looks like a field, opens a list. */
@Composable
private fun Picker(label: String, value: String, enabled: Boolean, onClick: () -> Unit) = Column {
    Txt(label, size = 13, line = 18, color = kh.t2)
    Spacer(Modifier.height(6.dp))
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(kh.bg).border(1.dp, kh.field, shape).tap(enabled, shape, onClick = onClick).padding(horizontal = 15.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { Txt(value, size = 15, line = 21, maxLines = 1) }
        Icon(Carbon.ChevronDown, 20.dp, kh.t2)
    }
}

@Composable
fun BoxScope.TypeSheet(types: List<DnsType>, selected: DnsType, onClose: () -> Unit = {}, onPick: (DnsType) -> Unit = {}) = Sheet(t("Record type"), onClose) {
    SheetRows(types) { type ->
        Item(type.name, type.explained(), minHeight = 56.dp, inset = 0.dp, onClick = { onPick(type) }, end = if (type == selected) ({ Icon(Carbon.Checkmark, 20.dp, kh.link) }) else null)
    }
}

@Composable
fun BoxScope.TtlSheet(selected: Int, onClose: () -> Unit = {}, onPick: (Int) -> Unit = {}) = Sheet(t("TTL"), onClose) {
    SheetRows(ttlChoices(selected)) { ttl ->
        Item(ttlLabel(ttl), minHeight = 56.dp, inset = 0.dp, titleWeight = 400, onClick = { onPick(ttl) }, end = if (ttl == selected) ({ Icon(Carbon.Checkmark, 20.dp, kh.link) }) else null)
    }
}

@Composable
fun BoxScope.DeleteRecord(record: DnsRecord, busy: Boolean = false, onClose: () -> Unit = {}, onConfirm: () -> Unit = {}) = Modal(
    t("Delete the {0} record {1}?", record.type, record.name),
    listOf(ModalButton(t("Cancel"), Kind.Outline, enabled = !busy, onClick = onClose), ModalButton(t("Delete"), Kind.Danger, busy = busy, onClick = onConfirm)),
    onClose, closable = !busy,
) { ModalText(t("Services that rely on this record may stop working.")) }
