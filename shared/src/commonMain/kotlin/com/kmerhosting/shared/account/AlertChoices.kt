package com.kmerhosting.shared.account

import com.kmerhosting.shared.auth.Prefs

/** Kinds of alerts shown by the phone. [standard]: before the customer chooses. */
enum class Alert(val standard: Boolean) {
    Expirations(true),
    Suspensions(true),
    Replies(true),
    Orders(false),

    /** New sign-ins: cannot be turned off. */
    Security(true),
}

/** Alerts wanted on this phone by one customer ([userId] of the session). Read before each alert. */
class AlertChoices(private val prefs: Prefs, private val userId: String) {
    private fun key(alert: Alert) = "alerts.$userId.${alert.name}"

    fun wants(alert: Alert): Boolean = alert == Alert.Security || when (prefs.get(key(alert))) {
        "on" -> true
        "off" -> false
        else -> alert.standard
    }

    fun choose(alert: Alert, on: Boolean) {
        if (alert != Alert.Security) prefs.set(key(alert), if (on) "on" else "off")
    }

    /** The account no longer exists. */
    fun forget() = Alert.entries.forEach { prefs.set(key(it), null) }
}
