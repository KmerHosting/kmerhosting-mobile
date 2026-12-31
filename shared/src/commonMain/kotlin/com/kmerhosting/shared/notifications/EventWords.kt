package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.shortAddress
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.long
import com.kmerhosting.shared.net.str

/** Title and sentence of an event. [text] can be empty. */
data class Words(val title: String, val text: String)

/**
 * Says an event in the language of the app. The server writes English sentences, and some of them ask to add
 * credit: known events are written again here, and the others lose any such sentence.
 */
class EventWords(private val texts: Translator, private val formats: Formats, private val services: List<Service>) {
    private fun t(english: String, vararg parts: Any?) = texts.text(english, *parts)

    /** For the list of notifications. */
    fun list(event: Event): Words = known(event, phone = false) ?: plain(event)

    /** For the notifications of the phone, read without opening the app. */
    fun phone(event: Event): Words = known(event, phone = true) ?: plain(event)

    private fun known(event: Event, phone: Boolean): Words? {
        val target = event.target
        if (target is AlertTarget.Ticket) {
            return Words(if (phone) t("New reply from support") else t("New reply on {0}", "KH-${target.id.take(8).uppercase()}"), event.message)
        }
        val data = event.metadata
        when (event.type) {
            in EventTypes.credited -> return amount(event)?.let { Words(t("Account credit added"), it) }
            "account_suspended" -> return Words(t("Account suspended"), t("Your account is suspended. Contact support to know why and how to reactivate it."))
            "new_sign_in" -> return Words(if (phone) t("New sign-in to your account") else t("New sign-in"), signIn(event, phone) ?: neutral(event.message))
        }
        val service = services.firstOrNull { it.uuid == event.serviceId } ?: return null
        val name = service.title
        fun date(vararg names: String) = names.firstNotNullOfOrNull { formats.millis(data?.str(it)) }?.let(formats::day)
        return when (event.type) {
            in EventTypes.reminders -> reminder(event, service, date("renewsAt"), phone)
            in EventTypes.renewed -> Words(t("{0} renewed", name), charged(event)?.let { t("{0} from your account credit", it) }.orEmpty())
            in EventTypes.notRenewed -> when {
                "credit" in (data?.str("result") ?: data?.str("lastResult")).orEmpty() -> Words(t("Not enough credit for upcoming renewals"), name)
                else -> Words(t("{0} was not renewed", name), "")
            }
            in EventTypes.suspended -> {
                // A Free VPS nobody used is stopped, not suspended: its owner can start it again.
                val unused = service.kind == Service.Kind.Lxc && data?.str("reason") == "inactivity"
                Words(if (unused) t("{0} is stopped", name) else t("{0} is suspended", name), date("dataKeptUntil", "graceEndsAt")?.let { t("Its data is kept until {0}.", it) }.orEmpty())
            }
            "service_cancellation_scheduled" -> date("cancelAt", "effectiveAt", "endsAt")?.let { Words(t("Cancellation is scheduled for {0}", it), name) }
            "service_grace_expired", "domain_expired" -> Words(name, t("Expired"))
            "service_deletion_reminder" -> date("dataKeptUntil")?.let { Words(name, t("Its data is kept until {0}.", it)) }
            "service_terminated" -> Words(name, t("Terminated"))
            in EventTypes.cancelled -> Words(name, t("Cancelled"))
            in EventTypes.active -> Words(name, t("Active"))
            in EventTypes.autoOn -> Words(name, t("Automatic renewal is on."))
            in EventTypes.autoOff -> Words(name, t("Automatic renewal is off."))
            "service_password_changed" -> Words(t("Password changed"), name)
            else -> null
        }
    }

    /** "Chrome on Windows, 41.202.0.1"; null when the event does not say where. */
    private fun signIn(event: Event, phone: Boolean): String? {
        fun part(name: String) = event.metadata?.str(name)?.trim()?.ifEmpty { null }
        val browser = part("browser")
        val device = part("device")
        val address = part("ip")?.let(::shortAddress)
        val where = if (browser != null && device != null) t("{0} on {1}", browser, device) else browser ?: device ?: return null
        return when {
            address == null -> where
            phone && browser != null && device != null -> t("{0} on {1}, {2}. Was it you?", browser, device, address)
            else -> t("{0}, {1}", where, address)
        }
    }

    private fun reminder(event: Event, service: Service, day: String?, phone: Boolean): Words? {
        val data = event.metadata ?: return null
        val days = data.int("daysRemaining")
        // Billing on hold: only the server's sentence says what to do.
        if (day == null || days == null || "under review" in event.message) return null
        val name = service.title
        return when {
            data.str("noticeKind") == "note" -> Words(t("Renews automatically on {0}", day), name)
            data.str("autoRenew") == "true" -> Words(t("Not enough credit for upcoming renewals"), t("{0}, renews {1}", name, day))
            service.kind == Service.Kind.Domain && !phone -> Words(
                if (days <= 1) t("Domain renewal due in 1 day") else t("Domain renewal due in {0} days", days),
                sentences(t("{0} expires on {1}", name, day), t("Automatic renewal is off.")),
            )
            else -> Words(if (days <= 1) t("{0} expires in 1 day", name) else t("{0} expires in {1} days", name, days), t("Automatic renewal is off."))
        }
    }

    /** The server's words, for an event this version of the app does not know. */
    private fun plain(event: Event): Words {
        val title = neutral(event.title)
        val message = neutral(event.message)
        return if (title.isEmpty()) Words(message.ifEmpty { "KmerHosting" }, "") else Words(t(title), message)
    }

    /** Without any sentence that asks for money. */
    private fun neutral(text: String): String = text.trim().split(SENTENCE).filterNot(ASKS_FOR_MONEY::containsMatchIn).joinToString(" ")

    private fun charged(event: Event): String? = (event.metadata?.long("chargeMicros") ?: event.metadata?.long("amountMicros"))?.let { if (it > 0) formats.money(it) else null }

    private fun amount(event: Event): String? = event.metadata?.long("amountMicros")?.takeIf { it > 0 }?.let(formats::money)
        ?: (MONEY.find(event.title) ?: MONEY.find(event.message))?.let { found ->
            val (dollars, cents) = found.destructured
            formats.money((dollars.replace(",", "").toLong() * 100 + cents.toLong()) * 10_000)
        }

    /** Two whole sentences one after the other, with the full stop of the language. */
    private fun sentences(first: String, second: String): String = when (texts.language) {
        "zh-Hans", "zh-Hant", "ja" -> "$first。$second"
        "hi", "bn", "pa" -> "$first। $second"
        "ur" -> "$first۔ $second"
        else -> "${first.removeSuffix(".")}. $second"
    }

    private companion object {
        val SENTENCE = Regex("(?<=[.!?])\\s+")
        val ASKS_FOR_MONEY = Regex(
            "\\b(add|buy|purchase|recharge|refill|load|review)\\b[^!?]*\\b(credit|balance|funds)\\b|\\btop[ -]?up|\\bpay (now|the|this|your|it)\\b|\\bneeds more credit\\b|https?://",
            RegexOption.IGNORE_CASE,
        )
        val MONEY = Regex("\\$([0-9][0-9,]*)\\.([0-9]{2})")
    }
}
