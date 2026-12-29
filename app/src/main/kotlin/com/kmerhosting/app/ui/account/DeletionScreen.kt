package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.MessagePage
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.DeletionApi
import com.kmerhosting.shared.account.DeletionStatus
import com.kmerhosting.shared.account.Service

private const val UNTIL_THEN = "Until then it works as usual, and you can cancel the request."

enum class DeletionTrouble {
    /** The state of the account could not be read. */
    Unknown,

    /** Nobody answered the deletion, and the account is still there. */
    NoAnswer,

    /** KmerHosting refuses for now: support can help. */
    Refused,
}

/**
 * The account is younger than [days] days: it is deleted from [possibleAt]. [asked]: the request is made,
 * and can be taken back. Moments in milliseconds, null when the server did not say.
 */
data class DeletionWait(val days: Int, val createdAt: Long?, val possibleAt: Long?, val asked: Boolean = false)

/** [creditMicros] is what is lost. [services] must be ended first, or before the day when there is a [wait]. */
data class DeletionView(
    val creditMicros: Long = 0,
    val services: List<DeletionStatus.Blocker> = emptyList(),
    val wait: DeletionWait? = null,
    val trouble: DeletionTrouble? = null,
    val canContinue: Boolean = true,
    val busy: Boolean = false,
)

@Composable
fun DeletionScreen(
    view: DeletionView,
    onContinue: () -> Unit = {},
    onService: (DeletionStatus.Blocker) -> Unit = {},
    onCancel: () -> Unit = {},
    onRetry: () -> Unit = {},
    onSupport: () -> Unit = {},
    over: @Composable BoxScope.() -> Unit = {},
) = Page(top = { TopBar(t("Delete my account")) }, tab = Tab.Account, over = over) {
    view.wait?.let { WaitNote(it, view.services.isEmpty()) }
    if (view.services.isNotEmpty()) {
        val count = view.services.size
        Note(Mood.Warn, tn(count, "1 service is still active", "{0} services are still active"),
            t(if (view.wait != null) "If a service is still active that day, nothing is deleted." else if (count == 1) "End it before you delete your account." else "End them before you delete your account."))
        Rows(view.services) { service -> Item(service.title, service.kind.word?.let { t(it) }, service.kind.icon, onClick = { onService(service) }) { Chevron() } }
    }
    if (view.services.isEmpty() || view.wait != null) Panel {
        H2(t("What happens"), Modifier.padding(bottom = 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Consequence(t("Your profile is erased and all devices are signed out."))
            if (view.creditMicros > 0) Consequence(t("Your remaining credit of {0} is lost.", formats.money(view.creditMicros)))
            Consequence(t("You cannot use this email address again for 90 days."))
            Consequence(t("Billing records required by law are kept without your name."))
        }
    }
    when (view.trouble) {
        DeletionTrouble.Unknown -> Note(Mood.Error, t("Something went wrong"), t("Try again in a moment."), t("Try again"), onLink = onRetry)
        DeletionTrouble.NoAnswer -> Note(Mood.Error, t("Connection lost."), t("Try again in a moment."))
        DeletionTrouble.Refused -> Note(Mood.Error, t("Something went wrong"), t("You can still write to support@kmerhosting.com."), t("Contact support"), onLink = onSupport)
        null -> Unit
    }
    if (view.wait?.asked == true) KhButton(t("Cancel the request"), Modifier.fillMaxWidth(), Kind.Outline, busy = view.busy, onClick = onCancel)
    else KhButton(t("Continue"), Modifier.fillMaxWidth(), Kind.DangerOutline, enabled = view.canContinue && (view.wait != null || view.services.isEmpty()), onClick = onContinue)
}

@Composable
private fun DeletionWait.day() = possibleAt?.let {
    // On the day itself, the hour says why the account still waits.
    if (formats.isToday(it)) t("{0}, {1}", formats.fullDay(it), formats.time(it)) else formats.fullDay(it)
}

/** [free]: no service is active today. The list of services says the rest otherwise. */
@Composable
private fun WaitNote(wait: DeletionWait, free: Boolean) {
    val from = wait.day()
    if (wait.asked && from != null) {
        val still = t("If a service is still active that day, nothing is deleted.").takeIf { free }
        return Note(Mood.Info, t("Your account will be deleted on {0}", from), listOfNotNull(t(UNTIL_THEN), still).joinToString(" "))
    }
    val rule = t("An account can be deleted {0} days after it was created.", wait.days)
    val since = wait.createdAt?.let { t("Yours was created on {0}.", formats.fullDay(it)) }
    if (from == null) Note(Mood.Warn, rule, since) else Note(Mood.Warn, t("Your account can be deleted from {0}", from), listOfNotNull(rule, since).joinToString(" "))
}

@Composable
private fun Consequence(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(Carbon.Checkmark, 18.dp, kh.t2, Modifier.padding(top = 1.dp))
    Txt(text, Modifier.weight(1f))
}

private val Service.Kind.word get() = when (this) {
    Service.Kind.Lxc -> "LXC VPS"
    Service.Kind.Kvm -> "KVM VPS"
    Service.Kind.Hosting, Service.Kind.Reseller -> "Shared hosting"
    Service.Kind.Domain -> "Domain name"
    Service.Kind.Email -> "Email"
    Service.Kind.Other -> null
}

private val Service.Kind.icon get() = when (this) {
    Service.Kind.Lxc, Service.Kind.Kvm -> Carbon.VirtualMachine
    Service.Kind.Domain -> Carbon.Earth
    Service.Kind.Email -> Carbon.Email
    else -> Carbon.Application
}

/** Last step: a word to type. With a [wait], the account goes on that day and not now. */
@Composable
fun BoxScope.DeletionSheet(
    word: String, busy: Boolean, onWord: (String) -> Unit, onConfirm: () -> Unit, onClose: () -> Unit, focused: Boolean = false, wait: DeletionWait? = null,
) =
    Sheet(t(if (wait == null) "Delete account permanently" else "Request deletion"), { if (!busy) onClose() }) {
        val ready = word.trim() == DeletionApi.WORD
        val day = wait?.day()
        if (wait == null) Sub(t("This cannot be undone. Your account becomes unavailable immediately."))
        else {
            day?.let { Txt(t("Your account will be deleted on {0}", it), weight = 600) }
            Sub(t(UNTIL_THEN))
        }
        Spacer(Modifier.height(16.dp))
        Field(
            word, { if (!busy) onWord(it) }, label = t("Type DELETE to confirm"), entry = Entry.Name, focused = focused,
            action = ImeAction.Done, onAction = { if (ready && !busy) onConfirm() },
        )
        Spacer(Modifier.height(20.dp))
        KhButton(t(if (wait != null) "Request deletion" else if (busy) "Deleting…" else "Delete my account"), Modifier.fillMaxWidth(), Kind.Danger, enabled = ready, busy = busy, onClick = onConfirm)
    }

@Composable
fun DeletedScreen(confirmedTo: String?, onClose: () -> Unit) = MessagePage(
    Carbon.Checkmark, t("Your account is deleted"),
    if (confirmedTo != null) t("A confirmation was sent to {0}.", confirmedTo) else t("Your profile is erased and all devices are signed out."),
    back = false,
) { KhButton(t("Close"), Modifier.widthIn(min = 168.dp), onClick = onClose) }
