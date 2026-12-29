package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Flag
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.SearchField
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.format.Language

/** The 26 languages, each written in its own. The caller applies the choice and closes the sheet. */
@Composable
fun BoxScope.LanguageSheet(selected: String, onSelect: (Language) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    LanguagePanel(query, { query = it }, remember(query) { Language.all.filter { it.matches(query) } }, selected, onSelect, onClose)
}

/** [focused]: workbench only, draws the search as if it had the cursor. */
@Composable
fun BoxScope.LanguagePanel(
    query: String, onQuery: (String) -> Unit, languages: List<Language>, selected: String,
    onSelect: (Language) -> Unit, onClose: () -> Unit, focused: Boolean = false,
) = Sheet(t("Language"), onClose, height = if (LocalBars.current.keyboard > 0.dp) null else 700.dp, scroll = false) {
    SearchField(query, t("Search languages"), focused = focused, onChange = onQuery)
    Spacer(Modifier.height(8.dp))
    LazyColumn(Modifier.weight(1f, fill = false)) {
        itemsIndexed(languages, key = { _, language -> language.code }) { index, language ->
            if (index > 0) Line()
            Item(
                language.native, language.english.takeIf { it != language.native }, leading = { Flag(language.flag, 28.dp) },
                minHeight = 56.dp, inset = 0.dp, titleWeight = 500, role = Role.RadioButton, onClick = { onSelect(language) },
            ) { if (language.code == selected) Icon(Carbon.Checkmark, 20.dp, kh.link) }
        }
    }
}

/** The search looks at the beginning of the words, in English and in the language itself. */
private fun Language.matches(query: String): Boolean {
    val wanted = query.trim().ifEmpty { return true }
    return listOf(english, native).any { name -> name.startsWith(wanted, true) || name.split(' ', '/').any { it.startsWith(wanted, true) } }
}
