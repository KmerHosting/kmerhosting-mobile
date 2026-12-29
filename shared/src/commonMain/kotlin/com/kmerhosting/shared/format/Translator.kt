package com.kmerhosting.shared.format

/**
 * The English sentence is the key. A missing translation shows the English sentence.
 * Variable parts are {0}, {1}.
 */
class Translator(val language: String, private val texts: Map<String, String> = emptyMap()) {
    fun text(english: String, vararg parts: Any?): String {
        val sentence = texts[english] ?: english
        if (parts.isEmpty()) return sentence
        return PLACE.replace(sentence) {
            val part = parts.getOrNull(it.groupValues[1].toInt())?.toString() ?: return@replace it.value
            // "4 janv." at the end of a sentence: one period is enough.
            if (sentence.getOrNull(it.range.last + 1) == '.') part.removeSuffix(".") else part
        }
    }

    private companion object {
        val PLACE = Regex("\\{(\\d)\\}")
    }
}

/** The 26 languages of KmerHosting. English is the first and the fallback. */
data class Language(val code: String, val flag: String, val english: String, val native: String) {
    val rtl: Boolean get() = code == "ar" || code == "fa" || code == "ur"

    companion object {
        val all: List<Language> = listOf(
            Language("en", "gb", "English", "English"),
            Language("fr", "fr", "French", "Français"),
            Language("es", "es", "Spanish", "Español"),
            Language("pt", "pt", "Portuguese", "Português"),
            Language("de", "de", "German", "Deutsch"),
            Language("zh-Hans", "cn", "Chinese Simplified", "简体中文"),
            Language("zh-Hant", "tw", "Chinese Traditional", "繁體中文"),
            Language("ar", "sa", "Arabic", "العربية"),
            Language("hi", "in", "Hindi", "हिन्दी"),
            Language("bn", "bd", "Bengali", "বাংলা"),
            Language("id", "id", "Indonesian", "Bahasa Indonesia"),
            Language("ja", "jp", "Japanese", "日本語"),
            Language("ru", "ru", "Russian", "Русский"),
            Language("it", "it", "Italian", "Italiano"),
            Language("ko", "kr", "Korean", "한국어"),
            Language("tr", "tr", "Turkish", "Türkçe"),
            Language("vi", "vn", "Vietnamese", "Tiếng Việt"),
            Language("ur", "pk", "Urdu", "اردو"),
            Language("nl", "nl", "Dutch", "Nederlands"),
            Language("pl", "pl", "Polish", "Polski"),
            Language("fa", "ir", "Persian / Farsi", "فارسی"),
            Language("ta", "in", "Tamil", "தமிழ்"),
            Language("te", "in", "Telugu", "తెలుగు"),
            Language("mr", "in", "Marathi", "मराठी"),
            Language("gu", "in", "Gujarati", "ગુજરાતી"),
            Language("pa", "in", "Punjabi", "ਪੰਜਾਬੀ"),
        )

        fun of(code: String?): Language? = all.firstOrNull { it.code == code }

        /** Language of a phone tag ("fr-CM", "zh-Hant-TW") among ours, or null. */
        fun match(tag: String): Language? {
            val t = tag.lowercase().replace('_', '-')
            if (t.startsWith("zh")) return of(if (Regex("^zh-(.*-)?(hant|tw|hk|mo)(-|$)").containsMatchIn(t)) "zh-Hant" else "zh-Hans")
            val base = t.substringBefore('-')
            return of(if (base == "in") "id" else base)
        }
    }
}
