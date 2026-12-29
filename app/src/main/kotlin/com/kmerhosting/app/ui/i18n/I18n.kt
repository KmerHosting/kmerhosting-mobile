package com.kmerhosting.app.ui.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.format.Language
import com.kmerhosting.shared.format.Translator

/** Language of the app. Changing it redraws every text at once, without a restart. */
object I18n {
    var translator by mutableStateOf(Translator("en"))
    var formats: Formats? by mutableStateOf(null)
    val language: Language get() = Language.of(translator.language) ?: Language.all.first()
}

/** `t("Renews in {0} days", 5)`. The English sentence is the key and the fallback. */
fun t(english: String, vararg parts: Any?): String = I18n.translator.text(english, *parts)

/** One or many: `tn(count, "1 service", "{0} services")`. */
fun tn(count: Int, one: String, many: String): String = if (count == 1) t(one, 1) else t(many, count)

/** Dates, money and sizes in the language of the app. */
val formats: Formats get() = checkNotNull(I18n.formats)
