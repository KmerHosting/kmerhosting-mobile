package com.kmerhosting.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

@Composable
private fun Banner(color: Color, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().background(color, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically, content,
)

/** What is on the screen comes from this phone. [since]: time of the last answer. */
@Composable
fun OfflineNote(since: Long) = Banner(kh.l1) {
    Icon(Carbon.WifiOff, 18.dp, kh.t2)
    val text = if (formats.isToday(since)) t("Offline. Last updated today at {0}.", formats.time(since)) else t("Offline. Last updated {0}.", formats.day(since))
    Txt(text, Modifier.weight(1f), 13, 18)
}

/** Whose account is open, and the way back to one's own. */
@Composable
internal fun MemberBanner(member: MemberAccount, onLeave: () -> Unit) = Banner(kh.tint) {
    Icon(Carbon.UserMultiple, 18.dp)
    Txt(if (member.role != null) t("{0}, {1} role", member.name, member.role) else member.name, Modifier.weight(1f), 13, 18)
    Txt(AnnotatedString(t("Leave"), SpanStyle(textDecoration = TextDecoration.Underline)), Modifier.tap(shape = RoundedCornerShape(4.dp), onClick = onLeave), 13, 18, 500)
}
