package com.kmerhosting.app.ui.billing

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.common.ErrorPage
import com.kmerhosting.app.ui.common.MessagePadding
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.RadioMark
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SearchField
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.billing.BillingDocument
import com.kmerhosting.shared.billing.BillingState
import com.kmerhosting.shared.billing.DocumentFilter
import com.kmerhosting.shared.billing.matching
import com.kmerhosting.shared.billing.productName
import com.kmerhosting.shared.billing.products
import com.kmerhosting.shared.billing.years
import kotlinx.coroutines.launch

/** Choice open in the bottom panel. */
enum class DocumentChoice { Kind, Year, Product }

@Composable
internal fun Documents(billing: Billing, state: BillingState, onRefresh: () -> Unit) {
    val documents = state.documents
    if (documents == null) {
        if (state.error != null && !state.loading) ErrorPage(Tab.Account, t("Invoices and receipts"), onRefresh) else DocumentsSkeleton()
        return
    }
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf<DocumentChoice?>(null) }
    DocumentsScreen(
        documents, billing.filter ?: DocumentFilter(year = years(documents).firstOrNull()), choice,
        onFilter = {
            billing.filter = it
            choice = null
            scope.launch { billing.scroll.scrollToItem(0) }
        },
        onChoice = { choice = it }, onOpen = { nav.open(DocumentDetail(it.id)) },
        onRefresh = onRefresh, refreshing = state.loading, scroll = billing.scroll,
    )
}

@Composable
fun DocumentsScreen(
    documents: List<BillingDocument>, filter: DocumentFilter, choice: DocumentChoice? = null,
    onFilter: (DocumentFilter) -> Unit = {}, onChoice: (DocumentChoice?) -> Unit = {}, onOpen: (BillingDocument) -> Unit = {},
    onRefresh: (() -> Unit)? = null, refreshing: Boolean = false, scroll: LazyListState = remember { LazyListState() },
) {
    if (documents.isEmpty()) {
        Page({ TopBar(t("Invoices and receipts")) }, Tab.Account, MessagePadding, onRefresh = onRefresh, refreshing = refreshing) {
            OfflineLine()
            Empty(Carbon.Receipt, t("No billing documents yet"), t("Purchases and renewals produce invoices and receipts. They will appear here."), Modifier.weight(1f))
        }
        return
    }
    val nameOf = { code: String -> t(productName(code)) }
    val shown = documents.matching(filter, nameOf)
    Page(
        { TopBar(t("Invoices and receipts")) }, Tab.Account, PaddingValues(top = 4.dp), onRefresh = onRefresh, refreshing = refreshing, scroll = false,
        over = {
            when (choice) {
                DocumentChoice.Kind -> Choice(t("Document type"), listOf(null) + BillingDocument.Kind.entries, filter.kind, { t(it?.word ?: "All types") }, { onChoice(null) }) { onFilter(filter.copy(kind = it)) }
                DocumentChoice.Year -> Choice(t("Year"), listOf(null) + years(documents), filter.year, { it ?: t("All years") }, { onChoice(null) }) { onFilter(filter.copy(year = it)) }
                DocumentChoice.Product -> Choice(t("Product"), listOf(null) + products(documents, nameOf), filter.product, { it ?: t("All products") }, { onChoice(null) }) { onFilter(filter.copy(product = it)) }
                null -> Unit
            }
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
            OfflineLine()
            SearchField(filter.text, t("Number, product or description")) { onFilter(filter.copy(text = it)) }
        }
        // The chips leave at the edge of the screen, not at the margin.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            DropChip(t(filter.kind?.word ?: "All types")) { onChoice(DocumentChoice.Kind) }
            DropChip(filter.year ?: t("All years")) { onChoice(DocumentChoice.Year) }
            DropChip(filter.product ?: t("All products")) { onChoice(DocumentChoice.Product) }
        }
        if (shown.isEmpty()) NoMatch { onFilter(DocumentFilter()) }
        else LazyColumn(Modifier.fillMaxWidth().weight(1f), scroll, PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            itemsIndexed(shown, key = { _, document -> document.id }) { index, document ->
                PanelRow(index == 0, index == shown.lastIndex) { DocumentRow(document) { onOpen(document) } }
            }
        }
    }
}

/** Centered in what the search leaves, and scrolls when the keyboard leaves too little. */
@Composable
private fun ColumnScope.NoMatch(onClear: () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)) {
    Box(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight), Alignment.Center) {
        Empty(Carbon.Search, t("No document matches"), t("Try other filters."), button = t("Clear filters"), onClick = onClear)
    }
}

/** A long number goes to a second line rather than losing its end. */
@Composable
private fun DocumentRow(document: BillingDocument, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Icon(Carbon.DocumentPdf, 22.dp, kh.t2)
    Column(Modifier.weight(1f)) {
        Txt(document.number, size = 15, line = 20, weight = 600)
        val date = formats.millis(document.issuedAt)?.let(formats::day)
        Txt(if (date == null) t(document.kind.word) else t("{0}, {1}", t(document.kind.word), date), size = 13, line = 18, color = kh.t2)
    }
    Txt(formats.money(document.amountMicros), maxLines = 1)
}

/** Filter that opens a list of choices. */
@Composable
private fun DropChip(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.height(36.dp).clip(shape).border(1.dp, kh.field, shape).tap(shape = shape, role = Role.DropdownList, onClick = onClick).padding(horizontal = 15.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Txt(label, maxLines = 1)
        Icon(Carbon.ChevronDown, 16.dp)
    }
}

@Composable
private fun <T> BoxScope.Choice(title: String, values: List<T>, current: T, name: (T) -> String, onClose: () -> Unit, onChoose: (T) -> Unit) = Sheet(title, onClose) {
    SheetRows(values) { value -> Item(name(value), minHeight = 56.dp, inset = 0.dp, titleWeight = 400, role = Role.RadioButton, onClick = { onChoose(value) }) { RadioMark(value == current) } }
}

@Composable
private fun DocumentsSkeleton() = Page({ TopBar(t("Invoices and receipts")) }, Tab.Account) {
    Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(106, 83, 128).forEach { Skeleton(Modifier.size(it.dp, 36.dp), RoundedCornerShape(18.dp)) } }
    Rows(listOf(.56f to .40f, .60f to .38f, .56f to .36f, .54f to .46f, .58f to .40f, .60f to .36f)) { (first, second) ->
        Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(first, second) }
    }
}
