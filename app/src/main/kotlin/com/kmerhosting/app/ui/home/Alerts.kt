package com.kmerhosting.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.PanelShape
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.home.Alert

/** Alerts shown in full. The others wait behind one line. */
private const val SHOWN = 2

@Composable
internal fun Alerts(alerts: List<Alert>, onOpen: (Alert) -> Unit) {
    if (alerts.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    val more = if (all) 0 else (alerts.size - SHOWN).coerceAtLeast(0)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        alerts.dropLast(more).forEach { AlertNote(it) { onOpen(it) } }
        if (more > 0) MoreAlerts(more) { all = true }
    }
}

@Composable
private fun AlertNote(alert: Alert, onLink: () -> Unit) = when (alert) {
    is Alert.Suspended -> Note(
        if (alert.service.unused) Mood.Warn else Mood.Error,
        t(if (alert.service.unused) "{0} is stopped" else "{0} is suspended", alert.service.title),
        alert.keptUntil?.let { t("Its data is kept until {0}.", formats.day(it)) },
        view(alert.service), onLink = onLink,
    )
    is Alert.PaymentDue -> Note(Mood.Warn, alert.service.title, t("Renewal overdue"), view(alert.service), onLink = onLink)
    is Alert.Expired -> Note(
        Mood.Error, alert.service.title, t(if (alert.service.kind == Service.Kind.Domain) "This domain has expired" else "Expired"),
        view(alert.service), onLink = onLink,
    )
    is Alert.Expiring -> Note(
        Mood.Warn, t("{0} expires on {1}", alert.service.title, formats.day(alert.at)), t("Automatic renewal is off."),
        view(alert.service), onLink = onLink,
    )
    is Alert.Credit -> {
        val before = formats.day(alert.ahead.until)
        val cost = formats.money(alert.ahead.costMicros)
        val credit = formats.money(alert.creditMicros)
        val text = if (alert.ahead.count == 1) t("1 renewal before {0} costs {1}. Your credit is {2}.", before, cost, credit)
        else t("{0} renewals before {1} cost {2}. Your credit is {3}.", alert.ahead.count, before, cost, credit)
        Note(Mood.Warn, t("Not enough credit for upcoming renewals"), text, t("View renewals"), onLink = onLink)
    }
}

private fun view(service: Service): String? = when (service.kind) {
    Service.Kind.Lxc, Service.Kind.Kvm -> t("View server")
    Service.Kind.Domain -> t("View domain")
    Service.Kind.Other -> null
    else -> t("View service")
}

@Composable
private fun MoreAlerts(count: Int, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(PanelShape).background(kh.l1).tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Icon(Carbon.WarningAltFilled, 20.dp, kh.warn)
    Txt(tn(count, "1 more alert", "{0} more alerts"), Modifier.weight(1f), 15, 20, 600)
    Icon(Carbon.ChevronRight, 20.dp, flip = true)
}
