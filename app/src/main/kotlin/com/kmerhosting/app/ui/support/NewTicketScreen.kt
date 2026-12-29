package com.kmerhosting.app.ui.support

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.IconBox
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Picker
import com.kmerhosting.app.ui.components.RadioMark
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.app.ui.theme.LocalFonts
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.support.Department
import com.kmerhosting.shared.support.Priority
import com.kmerhosting.shared.support.SupportLimits

/** A service the request can be about. */
data class About(val id: String, val name: String)

enum class NewTicketSheet { Department, About, Priority }

/** What the form shows. */
data class NewTicketView(
    val department: Department = Department.Support,
    /** Services of the account; the line is not drawn without any. */
    val services: List<About> = emptyList(),
    val about: String? = null,
    val priority: Priority = Priority.Medium,
    val subject: String = "",
    val message: String = "",
    val subjectError: String? = null,
    val messageError: String? = null,
    val files: List<PickedFile> = emptyList(),
    val sending: Boolean = false,
    val sheet: NewTicketSheet? = null,
)

/** A file over the limit: the phone does not even read it, so it comes empty. */
val PickedFile.tooLarge: Boolean get() = bytes.isEmpty() || bytes.size > SupportLimits.FILE_BYTES

@Composable
fun NewTicketScreen(
    view: NewTicketView,
    onSheet: (NewTicketSheet?) -> Unit = {},
    onDepartment: (Department) -> Unit = {},
    onAbout: (String?) -> Unit = {},
    onPriority: (Priority) -> Unit = {},
    onSubject: (String) -> Unit = {},
    onMessage: (String) -> Unit = {},
    onAttach: () -> Unit = {},
    onRemove: (PickedFile) -> Unit = {},
    onSubmit: () -> Unit = {},
) = Page(
    { TopBar(t("New request")) }, Tab.Support, PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), 0.dp,
    over = {
        when (view.sheet) {
            NewTicketSheet.Department -> Sheet(t("Department"), { onSheet(null) }) {
                SheetRows(Department.entries) { Choice(t(it.label), it == view.department) { onDepartment(it) } }
            }
            NewTicketSheet.About -> Sheet(t("About"), { onSheet(null) }) {
                SheetRows(listOf<About?>(null) + view.services) { Choice(it?.name ?: t("No service in particular"), it?.id == view.about) { onAbout(it?.id) } }
            }
            NewTicketSheet.Priority -> Sheet(t("Priority"), { onSheet(null) }) {
                SheetRows(Priority.entries) { Choice(t(it.label), it == view.priority) { onPriority(it) } }
            }
            null -> Unit
        }
    },
) {
    val open = !view.sending
    Picker(t(view.department.label), label = t("Department")) { if (open) onSheet(NewTicketSheet.Department) }
    Spacer(Modifier.height(16.dp))
    if (view.services.isNotEmpty()) {
        Picker(view.services.firstOrNull { it.id == view.about }?.name ?: t("No service in particular"), label = t("About")) { if (open) onSheet(NewTicketSheet.About) }
        Spacer(Modifier.height(16.dp))
    }
    Picker(t(view.priority.label), label = t("Priority")) { if (open) onSheet(NewTicketSheet.Priority) }
    Spacer(Modifier.height(16.dp))
    Field(view.subject, { if (open) onSubject(it) }, label = t("Subject"), error = view.subjectError)
    Spacer(Modifier.height(16.dp))
    Field(view.message, { if (open) onMessage(it) }, label = t("Message"), placeholder = t("Describe your request"), lines = 5, error = view.messageError)
    Spacer(Modifier.height(16.dp))
    if (view.files.isNotEmpty()) Rows(view.files) { FileRow(it, open) { onRemove(it) } }
    // The two fields to correct come first; the files wait.
    val correcting = view.subjectError != null || view.messageError != null
    if (open && !correcting && view.files.size < SupportLimits.FILES) {
        if (view.files.isNotEmpty()) Spacer(Modifier.height(16.dp))
        KhButton(t("Add attachments"), Modifier.fillMaxWidth(), Kind.Outline, Carbon.Attachment, onClick = onAttach)
        if (view.files.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Txt(t("Up to 3 files, 10 MB each. Do not send passwords or card details."), size = 12, line = 16, color = kh.t2)
        }
    }
    Spacer(Modifier.height(if (correcting && view.files.isEmpty()) 8.dp else 16.dp))
    KhButton(t(if (view.sending) "Submitting…" else "Submit request"), Modifier.fillMaxWidth(), busy = view.sending, onClick = onSubmit)
}

@Composable
private fun Choice(text: String, on: Boolean, onClick: () -> Unit) =
    Item(text, titleWeight = 400, inset = 0.dp, minHeight = 56.dp, role = Role.RadioButton, onClick = onClick) { RadioMark(on) }

/** A chosen file, its size or why it cannot leave, and a cross to remove it. */
@Composable
fun FileRow(file: PickedFile, removable: Boolean = true, onRemove: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Box(Modifier.width(22.dp), Alignment.Center) { Icon(if (file.tooLarge) Carbon.WarningAlt else Carbon.Document, 20.dp, kh.t2) }
    Column(Modifier.weight(1f)) {
        Txt(file.name, size = 14, line = 20, weight = 500, maxLines = 1)
        if (file.tooLarge) Txt(t("This file is larger than 10 MB."), size = 13, line = 18, color = kh.errText)
        else Txt(formats.size(file.bytes.size.toLong()), size = 13, line = 18, color = kh.t2, maxLines = 1)
    }
    Box(Modifier.size(18.dp).tap(removable, CircleShape, onClick = onRemove)) { Icon(Carbon.Close, 18.dp, label = t("Delete")) }
}

/** The request left: its reference, and the way to it. */
@Composable
fun SubmittedScreen(reference: String, onView: () -> Unit = {}) = Page({ TopBar() }, Tab.Support, PaddingValues(start = 24.dp, end = 24.dp, bottom = 40.dp), 0.dp) {
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        IconBox(Carbon.CheckmarkFilled, kh.ok)
        Spacer(Modifier.height(20.dp))
        Txt(t("Request submitted"), size = 18, line = 24, weight = 600, align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        val mono = SpanStyle(color = kh.t1, fontFamily = LocalFonts.current.mono, fontWeight = FontWeight(500), fontSize = 13.sp)
        Txt(
            buildAnnotatedString {
                append(t("We reply here and by email. Your reference is"))
                append("\n")
                withStyle(mono) { append(reference) }
            },
            Modifier.width(294.dp), 14, 21, color = kh.t2, align = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        KhButton(t("View request"), Modifier.defaultMinSize(minWidth = 168.dp), onClick = onView)
    }
}
