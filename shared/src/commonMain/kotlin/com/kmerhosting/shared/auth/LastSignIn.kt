package com.kmerhosting.shared.auth

import com.kmerhosting.shared.net.json
import kotlinx.serialization.Serializable

/** Method of the last sign-in on this phone: "google", "github" or "password", with a masked address. */
@Serializable
data class LastSignIn(val method: String, val email: String?, val savedAt: Long) {
    companion object {
        private const val KEY = "last-sign-in"
        private const val DAYS_180 = 180L * 86_400_000

        fun read(prefs: Prefs, now: Long): LastSignIn? =
            prefs.get(KEY)?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }?.takeIf { now - it.savedAt in 0..DAYS_180 }

        fun save(prefs: Prefs, method: String, email: String, now: Long) =
            prefs.set(KEY, json.encodeToString(serializer(), LastSignIn(method, mask(email), now)))

        /** "aicha@agence.example" is kept "a•••@agence.example". */
        fun mask(email: String): String? {
            val address = email.trim().lowercase()
            val at = address.indexOf('@')
            return if (at <= 0 || at == address.lastIndex) null else "${address.first()}•••@${address.substring(at + 1)}"
        }
    }
}
