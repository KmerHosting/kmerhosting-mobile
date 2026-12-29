package com.kmerhosting.app.ui.home

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Avatar
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.initials
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.TeamAccount

/** The person themselves, first line of the sheet. */
data class Me(val initials: String, val email: String, val photo: String? = null)

/** One's own account and those where the person was invited. [onChoose] gives null for one's own. */
@Composable
fun BoxScope.AccountsSheet(me: Me, accounts: List<TeamAccount>, open: TeamAccount?, onClose: () -> Unit, onChoose: (TeamAccount?) -> Unit) = Sheet(t("Accounts"), onClose) {
    SheetRows(listOf<TeamAccount?>(null) + accounts) { account ->
        val on = account?.id == open?.id
        Item(
            account?.label ?: t("My account"), if (account == null) me.email else roleName(account.role) ?: account.email,
            leading = { if (account == null) Avatar(me.initials, photo = me.photo) else Avatar(initials(account.label)) },
            minHeight = 56.dp, inset = 0.dp, onClick = { onChoose(account) },
        ) { if (on) Icon(Carbon.Checkmark, 20.dp, kh.link, Modifier.semantics { selected = true }) }
    }
}

internal val TeamAccount.label: String get() = name.ifBlank { email }

/** Null for a set of permissions made by hand: it has no name. */
fun roleName(role: String): String? = when (role) {
    "admin" -> t("Admin")
    "technical" -> t("Technical")
    "billing" -> t("Billing")
    "viewer" -> t("Viewer")
    else -> null
}
