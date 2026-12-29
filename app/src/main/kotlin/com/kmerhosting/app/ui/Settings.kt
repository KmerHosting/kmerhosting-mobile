package com.kmerhosting.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kmerhosting.shared.auth.Prefs

enum class ThemeChoice { System, Light, Dark }

/** Choices kept on this phone only. */
class Settings(private val prefs: Prefs) {
    var theme by mutableStateOf(ThemeChoice.entries.firstOrNull { it.name == prefs.get("theme") } ?: ThemeChoice.System)
        private set

    /** Fingerprint or face asked when the app opens. */
    var locked by mutableStateOf(prefs.get("lock") == "on")
        private set

    fun chooseTheme(choice: ThemeChoice) {
        theme = choice
        prefs.set("theme", choice.name)
    }

    fun lock(on: Boolean) {
        locked = on
        prefs.set("lock", if (on) "on" else null)
    }
}

/** Address that opened the app: return of a sign-in, link of an email, or a notification. Read once, then emptied. */
object Incoming {
    var link: String? by mutableStateOf(null)
}
