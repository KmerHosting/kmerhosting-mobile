package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Flag
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.SearchField
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.Value
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.auth.PhoneCountries

/** A row of the list: ISO code, name in the language of the app, calling code. */
data class CountryRow(val code: String, val name: String, val calling: String)

/** Every country in alphabetical order, the chosen one first. */
@Composable
fun countryRows(selected: String): List<CountryRow> {
    val platform = LocalPlatform.current
    val sorted = remember(I18n.language) {
        PhoneCountries.all.map { CountryRow(it.code, platform.countryName(it.code), it.calling) }.sortedBy { PhoneCountries.plain(it.name) }
    }
    return remember(sorted, selected) { sorted.sortedBy { it.code != selected } }
}

@Composable
fun BoxScope.CountrySheet(countries: List<CountryRow>, selected: String, onClose: () -> Unit = {}, onChoose: (CountryRow) -> Unit = {}) =
    Sheet(t("Country"), onClose, height = 640.dp, scroll = false) {
        var search by remember { mutableStateOf("") }
        val shown = remember(countries, search) {
            val words = PhoneCountries.plain(search)
            if (words.isEmpty()) countries else countries.filter { words in PhoneCountries.plain(it.name) || it.code == words || it.calling.startsWith(words) }
        }
        SearchField(search, t("Search countries")) { search = it }
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) Sub(t("Check the spelling or clear your search."), Modifier.fillMaxWidth().padding(top = 24.dp), TextAlign.Center)
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(shown, key = { _, row -> row.code }) { index, row ->
                if (index > 0) Line()
                Item(row.name, leading = { Flag(row.code, 28.dp) }, minHeight = 56.dp, inset = 0.dp, titleWeight = 500, onClick = { onChoose(row) }) {
                    // The mark keeps "+" before the digits in right-to-left languages.
                    if (row.calling.isNotEmpty()) Value("\u200E+${row.calling}")
                    if (row.code == selected) Icon(Carbon.Checkmark, 20.dp, kh.link)
                }
            }
        }
    }
