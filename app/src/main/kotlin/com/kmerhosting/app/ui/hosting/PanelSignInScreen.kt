package com.kmerhosting.app.ui.hosting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.shared.hosting.PanelSignIn

class PanelSignInView(
    /** Null while it loads. */
    val details: PanelSignIn? = null,
    val failed: Boolean = false,
    /** Only while the customer looks at it. */
    val password: String? = null,
    val revealing: Boolean = false,
)

@Composable
fun PanelSignInScreen(view: PanelSignInView, onCopy: (String) -> Unit = {}, onCopyPassword: () -> Unit = {}, onReveal: () -> Unit = {}, onHide: () -> Unit = {}, onRetry: () -> Unit = {}) =
    Page({ TopBar(t("Sign-in details")) }, Tab.Services) {
        if (view.failed) {
            Empty(Carbon.WarningAlt, t("Something went wrong"), t("Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary, onRetry)
            return@Page
        }
        val details = view.details
        Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
            Sub(t("Use these details in the panel sign-in page, FTP or apps."), Modifier.padding(bottom = 4.dp))
            if (details == null) {
                listOf(168.dp, 72.dp, 96.dp).forEachIndexed { index, width ->
                    DetailRow(listOf("Panel URL", "Username", "Password")[index], first = index == 0) { Skeleton(Modifier.width(width).height(12.dp)) }
                }
                return@Panel
            }
            val rows = listOfNotNull<@Composable (Boolean) -> Unit>(
                details.shortUrl?.let { shown -> { first -> DetailRow("Panel URL", first) { Copied(shown) { onCopy(details.url.orEmpty()) } } } },
                details.username?.let { name -> { first -> DetailRow("Username", first) { Copied(name) { onCopy(name) } } } },
                if (details.passwordAvailable) ({ first -> PasswordRow(view, first, onCopyPassword, onReveal, onHide) }) else null,
            )
            Column { rows.forEachIndexed { index, row -> row(index == 0) } }
        }
        if (view.password != null) Small(t("Hidden again automatically after one minute."), Modifier.padding(horizontal = 16.dp))
    }

@Composable
private fun DetailRow(label: String, first: Boolean, gap: Dp = 10.dp, end: @Composable RowScope.() -> Unit) {
    if (!first) Line()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Sub(t(label))
        Row(Modifier.weight(1f), Arrangement.spacedBy(gap, Alignment.End), Alignment.CenterVertically, content = end)
    }
}

@Composable
private fun RowScope.Mono(text: String) = Txt(text, Modifier.weight(1f, fill = false), 13, 18, align = TextAlign.End, mono = true)

@Composable
private fun RowScope.Copied(text: String, onCopy: () -> Unit) {
    Mono(text)
    SmallAction(Carbon.Copy, t("Copy"), onCopy)
}

@Composable
private fun PasswordRow(view: PanelSignInView, first: Boolean, onCopy: () -> Unit, onReveal: () -> Unit, onHide: () -> Unit) = DetailRow("Password", first, 12.dp) {
    Mono(view.password ?: "••••••••••••")
    when {
        view.password != null -> {
            SmallAction(Carbon.ViewOff, t("Hide password"), onHide)
            SmallAction(Carbon.Copy, t("Copy"), onCopy)
        }
        view.revealing -> Spinner(18.dp)
        else -> SmallAction(Carbon.View, t("Show password"), onReveal)
    }
}
