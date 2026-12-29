package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Flag
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.SearchField
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.LanguageSync
import com.kmerhosting.shared.format.Language
import kotlinx.coroutines.launch

/** Choice of the language, in the account. */
@Composable
fun LanguageScreen(search: String, selected: String, onSearch: (String) -> Unit, onSelect: (String) -> Unit, over: @Composable BoxScope.() -> Unit = {}) =
    Page(top = { TopBar(t("Language")) }, tab = Tab.Account, over = over) {
        SearchField(search, t("Search languages"), onChange = onSearch)
        val word = search.trim()
        val found = remember(word) { Language.all.filter { it.native.contains(word, true) || it.english.contains(word, true) || it.code.equals(word, true) } }
        Column {
            SheetRows(found) { language ->
                Item(
                    language.native, language.english.takeIf { it != language.native }, minHeight = 58.dp, inset = 0.dp, titleWeight = 500, role = Role.RadioButton,
                    leading = { Flag(language.flag, 28.dp) }, onClick = { onSelect(language.code) },
                ) { if (language.code == selected) Icon(Carbon.Checkmark, 20.dp, kh.link) }
            }
        }
        if (found.isEmpty()) Sub(t("Check the spelling or clear your search."))
    }

@Composable
internal fun LanguagePage() {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    var search by remember { mutableStateOf("") }

    // The texts change at once; the server is told afterwards, and Undo may be touched from another screen.
    fun apply(code: String) {
        platform.setLanguage(code)
        background.launch { LanguageSync(kmer.prefs, kmer.account).choose(code)?.let(kmer::keep) }
    }
    LanguageScreen(search, I18n.translator.language, { search = it }, { code ->
        val before = I18n.translator.language
        if (code != before) {
            apply(code)
            toasts.show(Mood.Ok, t("The app is now in English."), t("Undo")) { apply(before) }
        }
    })
}
