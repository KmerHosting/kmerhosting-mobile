package com.kmerhosting.shared.opening

/** Language to show on this phone, and language to save in the profile with its source. */
data class LanguageSync(val show: String? = null, val save: String? = null, val source: String? = null)

/**
 * The last choice wins between the phone and the profile.
 * [chosen]: picked before the sign-in, not saved yet. [stored]: choice kept on this phone. [shown]: language on
 * the screen, which is the phone's own when nothing was chosen. [synced]: last language both sides agreed on.
 */
fun syncLanguage(profile: String, source: String, chosen: String?, stored: String?, shown: String, synced: String?): LanguageSync {
    if (chosen != null) return if (chosen == profile && source == "user") LanguageSync() else LanguageSync(save = chosen, source = "user")
    val phone = stored ?: shown.takeIf { source == "default" }
    return when {
        phone == null || phone == profile -> LanguageSync(show = profile.takeIf { it != shown })
        source == "default" -> LanguageSync(save = phone, source = "detected")
        // The choice changed on this phone after the last agreement.
        synced == profile -> LanguageSync(save = phone, source = "user")
        else -> LanguageSync(show = profile)
    }
}
