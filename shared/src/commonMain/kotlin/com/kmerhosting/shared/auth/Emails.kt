package com.kmerhosting.shared.auth

import com.kmerhosting.shared.net.ApiError

/** Why an address cannot open an account. */
enum class EmailProblem { Invalid, Disposable, NotAccepted, Deleted }

object Emails {
    // Permanent providers that KmerHosting does not accept.
    private val notAccepted = setOf(
        "proton.me", "protonmail.com", "protonmail.ch", "pm.me", "tutamail.com", "mailfence.com", "atomicmail.io",
        "boxentra.com", "euploading.com", "fastmeo.eu.org",
    )

    // The most common throwaway services. The server knows many more.
    private val disposable = setOf(
        "mailinator.com", "yopmail.com", "yopmail.fr", "yopmail.net", "10minutemail.com", "10minutemail.net", "guerrillamail.com",
        "guerrillamail.net", "guerrillamail.org", "guerrillamailblock.com", "sharklasers.com", "grr.la", "temp-mail.org", "temp-mail.io",
        "tempmail.com", "tempmail.net", "tempmailo.com", "throwawaymail.com", "trashmail.com", "trashmail.de", "getnada.com", "nada.email",
        "dispostable.com", "maildrop.cc", "mailnesia.com", "mintemail.com", "mohmal.com", "emailondeck.com", "fakeinbox.com",
        "tempinbox.com", "spamgourmet.com", "mailcatch.com", "moakt.com", "tempr.email", "discard.email", "mail.tm", "mailpoof.com",
        "burnermail.io", "33mail.com", "mytemp.email", "emailfake.com", "inboxkitten.com", "byom.de", "spam4.me", "cock.li",
    )

    private val local = Regex("[a-z0-9!#$%&'*+/=?^_`{|}~.-]+")
    private val domain = Regex("([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+([a-z]{2,63}|xn--[a-z0-9-]{1,59})")

    /** As the server stores it. */
    fun clean(input: String): String = input.trim().lowercase()

    fun isValid(input: String): Boolean {
        val email = clean(input)
        val name = email.substringBeforeLast('@', "")
        return name.isNotEmpty() && name.length <= 64 && email.length <= 254 &&
            local.matches(name) && !name.startsWith('.') && !name.endsWith('.') && ".." !in name &&
            !(name.length > 20 && name.all { it in '0'..'9' }) && domain.matches(email.substringAfterLast('@'))
    }

    /** Null when the address may open an account. */
    fun problem(input: String): EmailProblem? {
        if (!isValid(input)) return EmailProblem.Invalid
        // "mail.yopmail.com" is refused like "yopmail.com".
        val labels = clean(input).substringAfterLast('@').split('.')
        val hosts = (0 until labels.size - 1).map { labels.drop(it).joinToString(".") }
        return when {
            hosts.any { it in notAccepted } -> EmailProblem.NotAccepted
            hosts.any { it in disposable } -> EmailProblem.Disposable
            else -> null
        }
    }

    /** The server refused the address itself: its sentence is the only sign of it. */
    fun refusal(error: ApiError): EmailProblem? = when {
        error.code == "email_address_invalid" || Regex("email address doesn.t look valid", RegexOption.IGNORE_CASE).containsMatchIn(error.text) -> EmailProblem.Invalid
        error.text.contains("temporary or disposable email", ignoreCase = true) -> EmailProblem.Disposable
        Regex("email provider aren.t accepted", RegexOption.IGNORE_CASE).containsMatchIn(error.text) -> EmailProblem.NotAccepted
        Regex("can.t be used to create a new account until", RegexOption.IGNORE_CASE).containsMatchIn(error.text) -> EmailProblem.Deleted
        else -> null
    }
}

/** Link of a KmerHosting email, opened in the app. */
data class EmailLink(val type: String, val token: String) {
    val recovery: Boolean get() = type == "recovery"

    companion object {
        private val types = setOf("email", "recovery", "email_change", "magiclink", "invite")

        /** Null for any other address. */
        fun of(link: String): EmailLink? {
            val values = link.substringAfter('?', "").substringBefore('#').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val token = values["token_hash"].orEmpty()
            val type = values["type"].orEmpty()
            return if (type in types && Regex("[A-Za-z0-9_-]+").matches(token)) EmailLink(type, token) else null
        }
    }
}
