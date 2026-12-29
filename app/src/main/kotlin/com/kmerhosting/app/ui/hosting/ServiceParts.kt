package com.kmerhosting.app.ui.hosting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.hosting.ServiceDetails

// Parts used by the hosting pages and by the email pages.

/** Icon, name, status and kind of the service. */
@Composable
fun ServiceHead(icon: ImageVector, service: ServiceDetails, kind: String) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(56.dp).background(kh.l1, RoundedCornerShape(16.dp)), Alignment.Center) { Icon(icon, 28.dp, kh.t2) }
    Column(Modifier.weight(1f)) {
        Txt(service.name, size = 18, line = 24, weight = 600, maxLines = 1)
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Status(service.state)
            Small(kind)
        }
    }
}

/** [second] is the width of the line under the name, 0 to 1. */
@Composable
fun ServiceHeadSkeleton(second: Float) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Skeleton(Modifier.size(56.dp), RoundedCornerShape(16.dp))
    Column(Modifier.weight(1f)) {
        Skeleton(Modifier.fillMaxWidth(.62f).height(18.dp))
        Spacer(Modifier.height(12.dp))
        Skeleton(Modifier.fillMaxWidth(second).height(12.dp))
    }
}

/** Why the page shows older data. */
@Composable
fun OfflineLine(savedAt: Long) = Row(
    Modifier.fillMaxWidth().background(kh.l1, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Icon(Carbon.WifiOff, 18.dp, kh.t2)
    val text = if (formats.isToday(savedAt)) t("Offline. Last updated today at {0}.", formats.time(savedAt)) else t("Offline. Last updated on {0}.", formats.day(savedAt))
    Txt(text, Modifier.weight(1f), 13, 18)
}

/** An action was asked without a network. */
@Composable
fun BoxScope.OfflineModal(onClose: () -> Unit, onRetry: () -> Unit) = Modal(
    t("You are offline"), listOf(ModalButton(t("Close"), Kind.Outline, onClick = onClose), ModalButton(t("Try again"), onClick = onRetry)), onClose,
) { ModalText(t("This action needs a connection. Nothing was sent.")) }

/**
 * Says what is known: the unpaid renewal and the last day ([unpaid] has its date), or only the last day.
 * Without a cause from the server, a renewal date that is past tells it.
 * Support explains the rest.
 */
@Composable
fun SuspendedNote(title: String, unpaid: String, service: ServiceDetails, now: Long, onSupport: () -> Unit) {
    val until = formats.millis(service.keptUntil)
    val due = formats.millis(service.renewsAt)
    val text = when {
        until == null -> null
        service.unpaid ?: (!service.free && due != null && due < now) -> t(unpaid, formats.day(until))
        else -> t("Its data is kept until {0}.", formats.day(until))
    }
    Note(Mood.Error, title, text, t("Contact support"), onLink = onSupport)
}

@Composable
fun BillingRow(service: ServiceDetails, now: Long, onClick: () -> Unit) = Item(t("Billing"), billingText(service, now), onClick = onClick) { Chevron() }

private fun billingText(service: ServiceDetails, now: Long): String {
    val date = formats.millis(service.renewsAt)
    val ends = formats.millis(service.cancelAt)?.takeIf { it > now }
    return when {
        ends != null -> t("Ends on {0}", formats.day(ends))
        service.free && service.renewsAt == null -> t("Free indefinitely")
        date == null -> t(if (service.autoRenew) "Automatic renewal is on." else "Automatic renewal is off.")
        service.pastDue && date < now -> t("Was due on {0}", formats.day(date))
        service.autoRenew -> t("Renews automatically on {0}", formats.day(date))
        else -> t("Expires on {0}", formats.day(date))
    }
}

/** Blue icon at the end of a line. The touch area is larger than the drawing and moves nothing. */
@Composable
fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit) = Box(Modifier.size(18.dp), Alignment.Center) {
    Box(Modifier.requiredSize(30.dp, 40.dp).tap(shape = CircleShape, onClick = onClick), Alignment.Center) { Icon(icon, 18.dp, kh.link, label = label) }
}
