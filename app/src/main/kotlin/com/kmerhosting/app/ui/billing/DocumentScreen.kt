package com.kmerhosting.app.ui.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.common.ErrorPage
import com.kmerhosting.app.ui.common.OfflineLine
import com.kmerhosting.app.ui.common.rememberAction
import com.kmerhosting.app.ui.components.Fact
import com.kmerhosting.app.ui.components.Facts
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Label
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.billing.BillingDocument
import com.kmerhosting.shared.billing.BillingState
import com.kmerhosting.shared.billing.BillingStore
import com.kmerhosting.shared.billing.Movement
import com.kmerhosting.shared.billing.productName

data class DocumentView(
    val number: String,
    val kind: String,
    val amount: String,
    /** Date, status, product and, when the server gives it, the period. */
    val facts: List<Pair<String, String>>,
    val description: String,
)

internal fun viewOf(document: BillingDocument) = DocumentView(
    document.number, t(document.kind.word), formats.money(document.amountMicros),
    listOfNotNull(
        formats.millis(document.issuedAt)?.let { t("Date") to formats.fullDay(it) },
        t("Status") to when (document.status) {
            "paid" -> t("Paid")
            "issued" -> t("Issued")
            else -> document.status.replaceFirstChar { it.uppercase() }
        },
        t("Product") to t(productName(document.product)),
        document.billingMonths?.takeIf { it > 0 }?.let { t("Period") to tn(it, "1 month", "{0} months") },
    ),
    if (document.description.isBlank()) "" else movementText(Movement.of(document.description)),
)

@Composable
internal fun Document(id: String, store: BillingStore, state: BillingState, onRefresh: () -> Unit) {
    val document = state.documents?.firstOrNull { it.id == id }
    if (document == null) {
        if (state.loading || (state.documents == null && state.error == null)) DocumentSkeleton() else ErrorPage(Tab.Account, onRetry = onRefresh)
        return
    }
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    var sharing by remember { mutableStateOf(false) }
    fun deliver(bytes: ByteArray) = if (sharing) platform.shareFile(document.fileName, PDF, bytes) else platform.openFile(document.fileName, PDF, bytes)

    // What to do again is only known once the action exists.
    var again: () -> Unit = {}
    val prepare = rememberAction(onError = { toasts.show(Mood.Error, t("Unable to open this document."), t("Try again")) { again() } }) { deliver(store.pdf(document)) }
    again = { prepare() }
    fun start(share: Boolean) {
        sharing = share
        // A file already prepared opens at once, even without a network.
        val saved = store.savedPdf(document)
        if (saved != null) deliver(saved) else prepare()
    }
    DocumentScreen(viewOf(document), prepare.busy, onOpen = { start(false) }, onShare = { start(true) })
}

private const val PDF = "application/pdf"

@Composable
fun DocumentScreen(view: DocumentView, preparing: Boolean = false, onOpen: () -> Unit = {}, onShare: () -> Unit = {}, over: @Composable BoxScope.() -> Unit = {}) =
    Page({ TopBar(view.number) }, Tab.Account, over = over) {
        OfflineLine()
        Panel {
            Label(view.kind)
            Spacer(Modifier.height(4.dp))
            Txt(view.amount, size = 28, line = 36, weight = 600)
            Spacer(Modifier.height(18.dp))
            Facts(view.facts)
            if (view.description.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(kh.line))
                Fact(t("Description"), view.description, Modifier.padding(top = 14.dp))
            }
        }
        KhButton(t(if (preparing) "Preparing PDF…" else "Open PDF"), Modifier.fillMaxWidth(), icon = Carbon.DocumentPdf, busy = preparing, onClick = onOpen)
        KhButton(t("Share"), Modifier.fillMaxWidth(), Kind.Outline, Carbon.Share, enabled = !preparing, onClick = onShare)
    }

@Composable
private fun DocumentSkeleton() = Page({ TopBar() }, Tab.Account) {
    Panel {
        Skeleton(Modifier.padding(vertical = 2.dp).size(52.dp, 12.dp))
        Skeleton(Modifier.padding(top = 9.dp, bottom = 24.dp).size(96.dp, 26.dp))
        repeat(2) { Skeleton(Modifier.padding(vertical = 12.dp).fillMaxWidth(if (it == 0) .8f else .7f).height(14.dp)) }
    }
}
