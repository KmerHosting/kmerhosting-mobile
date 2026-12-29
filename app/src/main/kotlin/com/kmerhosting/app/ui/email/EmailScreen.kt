package com.kmerhosting.app.ui.email

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Meter
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.hosting.BillingRow
import com.kmerhosting.app.ui.hosting.OfflineLine
import com.kmerhosting.app.ui.hosting.ServiceHead
import com.kmerhosting.app.ui.hosting.ServiceHeadSkeleton
import com.kmerhosting.app.ui.hosting.SuspendedNote
import com.kmerhosting.app.ui.hosting.meterColor
import com.kmerhosting.app.ui.hosting.sizeText
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.H2
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.email.Mailbox
import com.kmerhosting.shared.hosting.Phase
import com.kmerhosting.shared.hosting.ServiceDetails

data class EmailView(
    /** Null while nothing is known. */
    val service: ServiceDetails? = null,
    /** Null while they load, or when they could not be read. */
    val mailboxes: List<Mailbox>? = null,
    val limit: Int? = null,
    val failed: Boolean = false,
    val now: Long = 0,
    val offlineSince: Long? = null,
)

class EmailActions(
    val mailbox: (Mailbox) -> Unit = {},
    val billing: () -> Unit = {},
    val support: () -> Unit = {},
    val retry: () -> Unit = {},
)

@Composable
fun EmailScreen(view: EmailView, actions: EmailActions = EmailActions(), refreshing: Boolean = false, onRefresh: (() -> Unit)? = null) {
    // A message is centered in all the height that is left.
    val message = view.failed || view.mailboxes?.isEmpty() == true
    Page({ TopBar() }, Tab.Services, PaddingValues(start = 16.dp, end = 16.dp, bottom = if (message) 0.dp else 24.dp), onRefresh = onRefresh, refreshing = refreshing) {
        val service = view.service
        val mailboxes = view.mailboxes
        if (service == null) ServiceHeadSkeleton(.40f) else ServiceHead(Carbon.Email, service, t("Email"))
        if (service != null && view.offlineSince != null) OfflineLine(view.offlineSince)
        if (service?.phase == Phase.Ended) {
            Note(Mood.Info, t(if (service.cancelled) "This service is cancelled" else service.state.word))
            return@Page
        }
        val suspended = service?.phase == Phase.Suspended
        if (service != null && suspended) SuspendedNote(t("Email suspended"), "The renewal was not paid. Your mail is kept until {0}.", service, view.now, actions.support)
        when {
            view.failed -> Empty(Carbon.WarningAlt, t("Unable to load your mailboxes"), t("Your mail still arrives. Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary, actions.retry)
            service == null || mailboxes == null -> MailboxesSkeleton()
            mailboxes.isEmpty() -> Empty(Carbon.Email, t("No mailbox yet"), t("Mailboxes you create on the KmerHosting dashboard appear here."), Modifier.weight(1f), t("Refresh"), onClick = actions.retry)
            else -> {
                Mailboxes(mailboxes, view.limit, actions.mailbox)
                if (!suspended) Rows({ BillingRow(service, view.now, actions.billing) })
            }
        }
    }
}

@Composable
private fun Mailboxes(mailboxes: List<Mailbox>, limit: Int?, onOpen: (Mailbox) -> Unit) = Column {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        H2(t("Mailboxes"), Modifier.weight(1f))
        Small(if (limit == null) "${mailboxes.size}" else t("{0} of {1}", mailboxes.size, limit))
    }
    Rows(mailboxes) { MailboxRow(it) { onOpen(it) } }
}

/** The bar is only drawn when the space used is known. */
@Composable
private fun MailboxRow(mailbox: Mailbox, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Txt(mailbox.name, size = 15, line = 20, weight = 600, maxLines = 1)
        mailbox.storage.part?.let { Meter(it.toFloat(), Modifier.padding(top = 7.dp).widthIn(max = 150.dp), meterColor(mailbox.storage)) }
    }
    sizeText(mailbox.storage)?.let { Txt(it, size = 13, line = 18, color = kh.t2, maxLines = 1) }
    Chevron()
}

@Composable
private fun MailboxesSkeleton() = Column {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).height(22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Skeleton(Modifier.size(88.dp, 16.dp))
        Skeleton(Modifier.size(48.dp, 12.dp))
    }
    Rows(listOf(.40f, .32f, .48f, .40f, .26f, .30f)) { Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(it, .56f, icon = false) } }
}
