package com.kmerhosting.app.ui.domains

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Chips
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Fact
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Note
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.LocalColors
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.domains.DnsRecord

/** Types with a filter of their own. */
private val FILTERS = listOf("A", "CNAME", "MX", "TXT")

data class DnsView(
    /** Null while the zone is read for the first time, or when it cannot be read. */
    val records: List<DnsRecord>? = null,
    val failed: Boolean = false,
    /** False: the domain uses other nameservers, so these records have no effect. */
    val managed: Boolean = true,
    val editable: Boolean = true,
    /** Type shown alone, or null. */
    val filter: String? = null,
    val offline: String? = null,
)

@Composable
fun DnsScreen(
    view: DnsView,
    onFilter: (String?) -> Unit = {},
    onAdd: () -> Unit = {},
    onOpen: (DnsRecord) -> Unit = {},
    onRetry: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(
    top = { TopBar(t("DNS records")) { if (view.editable && !view.failed) IconButton(Carbon.Add, t("Add record"), onClick = onAdd) } },
    tab = Tab.Services,
    // A message alone is centered on the whole height.
    padding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (view.records?.isEmpty() ?: view.failed) 0.dp else 24.dp),
    onRefresh = onRefresh, refreshing = refreshing, over = over,
) {
    val records = view.records
    when {
        records == null && view.failed ->
            Empty(Carbon.WarningAlt, t("Unable to load the DNS records"), t("Your current records still work. Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary, onRetry)
        records == null -> DnsSkeleton()
        else -> {
            if (view.offline != null) OfflineLine(view.offline)
            if (!view.managed) Note(Mood.Warn, t("Other nameservers are in use"), t("These records only take effect while the domain uses the KmerHosting nameservers."))
            if (!view.editable) InfoLine(Carbon.Locked, t("You can view these records. Ask the owner for more access."))
            if (records.isEmpty()) {
                Empty(Carbon.Network3, t("No DNS records yet"), t("Add a record to connect this domain to a site or an email service."), Modifier.weight(1f), if (view.editable) t("Add record") else null, Kind.Primary, onAdd)
            } else {
                val types = FILTERS.filter { type -> records.any { it.type == type } }
                val filter = view.filter?.takeIf { it in types }
                Chips(listOf(t("All")) + types, types.indexOf(filter) + 1) { onFilter(types.getOrNull(it - 1)) }
                Rows(if (filter == null) records else records.filter { it.type == filter }) { RecordRow(it, view.editable, onOpen) }
            }
        }
    }
}

@Composable
private fun RecordRow(record: DnsRecord, editable: Boolean, onOpen: (DnsRecord) -> Unit) {
    // With large characters, names and values take the lines they need.
    val large = LocalDensity.current.fontScale > 1.15f
    val lines = if (large) Int.MAX_VALUE else 1
    Row(
        Modifier.fillMaxWidth().then(if (editable || record.readOnly) Modifier.tap { onOpen(record) } else Modifier).heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = if (large) 12.dp else 0.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Txt(record.type, Modifier.widthIn(min = 52.dp), 12, 17, 500, kh.link, maxLines = 1, mono = true)
        Column(Modifier.weight(1f)) {
            Txt(record.name, size = 14, line = 20, weight = 500, maxLines = lines, mono = true)
            Txt(record.content, size = 12, line = 18, color = kh.t2, maxLines = lines, mono = true)
        }
        if (record.readOnly) Icon(Carbon.Locked, 18.dp, kh.t3) else if (editable) Chevron()
    }
}

@Composable
private fun DnsSkeleton() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(52, 44, 84, 56).forEach { Skeleton(Modifier.size(it.dp, 36.dp), RoundedCornerShape(18.dp)) } }
    Rows(listOf(.30f to .60f, .36f to .66f, .30f to .60f, .24f to .70f, .24f to .74f, .44f to .64f)) { (name, value) ->
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Skeleton(Modifier.size(36.dp, 12.dp))
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f)) {
                Skeleton(Modifier.fillMaxWidth(name).height(14.dp))
                Spacer(Modifier.height(9.dp))
                Skeleton(Modifier.fillMaxWidth(value).height(11.dp))
            }
        }
    }
}

/** A record that is only read: one that KmerHosting keeps, or a type the app does not write. */
@Composable
fun BoxScope.RecordSheet(record: DnsRecord, onClose: () -> Unit = {}) = Sheet(t("{0} record", record.type), onClose) {
    Column(Modifier.padding(top = 4.dp, bottom = if (record.locked) 16.dp else 0.dp), Arrangement.spacedBy(18.dp)) {
        Fact(valueLabel(record.type), record.value)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Fact(t("Host"), record.name, Modifier.weight(1f))
            record.priority?.let { Fact(t("Priority"), it.toString(), Modifier.weight(1f)) }
            Fact(t("TTL"), ttlLabel(record.ttl), Modifier.weight(1f))
        }
    }
    // Inside a sheet, a panel takes the color of the page.
    if (record.locked) CompositionLocalProvider(LocalColors provides kh.copy(l1 = kh.bg)) {
        Note(Mood.Info, t("Managed by KmerHosting"), if (record.email) t("This record is needed by your email service and cannot be changed here.") else null)
    }
}
