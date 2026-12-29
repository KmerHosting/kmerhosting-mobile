package com.kmerhosting.app.ui.email

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Avatar
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Facts
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Meter
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.hosting.OfflineLine
import com.kmerhosting.app.ui.hosting.meterColor
import com.kmerhosting.app.ui.hosting.sizeText
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Label
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.shared.email.Mailbox
import com.kmerhosting.shared.hosting.Level

/** [onPassword] is null when the person may not change it, or when the service is not active. */
@Composable
fun MailboxScreen(
    mailbox: Mailbox, onWebmail: () -> Unit = {}, onPassword: (() -> Unit)? = {}, onCopy: () -> Unit = {},
    offlineSince: Long? = null, over: @Composable BoxScope.() -> Unit = {},
) = Page({ TopBar() }, Tab.Services, PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), over = over) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(mailbox.name.take(2).uppercase(), 56.dp, textSize = 18)
        Column(Modifier.weight(1f)) {
            Txt(mailbox.name, size = 18, line = 24, weight = 600)
            Small(mailbox.email, Modifier.padding(top = 2.dp))
        }
    }
    if (offlineSince != null) OfflineLine(offlineSince)
    val storage = mailbox.storage
    if (storage.level == Level.Full) Note(Mood.Warn, t("Mailbox {0}% full", storage.percent), t("Delete old messages. A full mailbox stops receiving mail."))
    sizeText(storage)?.let { size ->
        Panel {
            Label(t("Storage"))
            Txt(size, Modifier.padding(top = 2.dp))
            storage.part?.let { Meter(it.toFloat(), Modifier.padding(top = 8.dp), meterColor(storage)) }
        }
    }
    Rows(listOfNotNull<@Composable () -> Unit>(
        { Item(t("Open webmail"), icon = Carbon.Launch, onClick = onWebmail) },
        if (onPassword != null) ({ Item(t("Change password"), icon = Carbon.Password, onClick = onPassword) { Chevron() } }) else null,
        { Item(t("Copy address"), icon = Carbon.Copy, onClick = onCopy) },
    )) { it() }
    Panel {
        H2(t("Protocols"), Modifier.padding(bottom = 12.dp))
        Facts(listOf("IMAP" to t(if (mailbox.imap) "On" else "Off"), "POP3" to t(if (mailbox.pop3) "On" else "Off")))
    }
}

/** [error] is the sentence under the field. [field] lets the page put the cursor in it. */
@Composable
fun BoxScope.MailboxPasswordSheet(
    email: String, password: String, onChange: (String) -> Unit, error: String? = null, busy: Boolean = false,
    field: Modifier = Modifier, focused: Boolean = false, onClose: () -> Unit = {}, onSubmit: () -> Unit = {},
) = Sheet(t("Change mailbox password"), { if (!busy) onClose() }) {
    Sub(t("{0} will be signed out of its mail apps.", email), Modifier.padding(bottom = 16.dp))
    Field(
        password, onChange, field, t("New password"), entry = Entry.NewPassword, help = t("At least 10 characters."), error = error,
        enabled = !busy, action = ImeAction.Done, onAction = onSubmit, focused = focused,
    )
    Spacer(Modifier.height(20.dp))
    KhButton(t("Change password"), Modifier.fillMaxWidth(), enabled = password.isNotEmpty(), busy = busy, onClick = onSubmit)
}
