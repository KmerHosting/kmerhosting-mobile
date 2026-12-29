package com.kmerhosting.app.platform

import android.app.Activity
import android.text.format.DateFormat
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.shared.JvmFormats
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.format.Language
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.json
import java.util.Locale
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Choice made in the app, else the language of the phone when KmerHosting speaks it, else English. */
fun Activity.startLanguage(prefs: Prefs): String =
    Language.of(prefs.get("language"))?.code
        ?: (0 until resources.configuration.locales.size()).firstNotNullOfOrNull { Language.match(resources.configuration.locales[it].toLanguageTag()) }?.code
        ?: "en"

/** Changes every text of the app at once. */
fun Activity.applyLanguage(code: String) {
    val texts = if (code == "en") emptyMap() else runCatching {
        assets.open("i18n/$code.json").bufferedReader().use { json.parseToJsonElement(it.readText()).jsonObject.mapValues { (_, value) -> value.jsonPrimitive.content } }
    }.getOrDefault(emptyMap())
    I18n.formats = JvmFormats(Locale.forLanguageTag(code), use24Hours = DateFormat.is24HourFormat(this), pattern = DateFormat::getBestDateTimePattern)
    I18n.translator = Translator(code, texts)
}
