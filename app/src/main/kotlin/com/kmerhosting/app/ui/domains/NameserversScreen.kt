package com.kmerhosting.app.ui.domains

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

/** [servers] is null while they are read, or when they cannot be. */
@Composable
fun NameserversScreen(domain: String, servers: List<String>?, failed: Boolean = false, onCopy: (String) -> Unit = {}, onRetry: () -> Unit = {}, onRefresh: (() -> Unit)? = null) =
    Page(top = { TopBar(t("Nameservers")) }, tab = Tab.Services, onRefresh = onRefresh) {
        when {
            servers == null && failed ->
                Empty(Carbon.WarningAlt, t("Something went wrong"), t("The page could not be displayed. Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary, onRetry)
            servers == null -> Rows(listOf(148, 148)) { Server { Skeleton(Modifier.size(it.dp, 14.dp)) } }
            servers.isEmpty() -> Rows({ Server { Txt("—", size = 14, color = kh.t2) } })
            else -> {
                Rows(servers) { name ->
                    Server(Modifier.tap(label = t("Copy address")) { onCopy(name) }) {
                        Box(Modifier.weight(1f)) { Txt(name, size = 14, line = 20, mono = true) }
                        Icon(Carbon.Copy, 18.dp, kh.link)
                    }
                }
                Small(t("These servers answer for {0}.", domain), Modifier.padding(horizontal = 16.dp))
            }
        }
    }

@Composable
private fun Server(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content)
