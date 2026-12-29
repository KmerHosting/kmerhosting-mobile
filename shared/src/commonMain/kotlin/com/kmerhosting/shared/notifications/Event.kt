package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Tone
import com.kmerhosting.shared.net.str
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** One line of the notifications. */
@Serializable
data class Event(
    /** "central:<uuid>", "domain:<uuid>" or "emails:<uuid>". */
    val id: String,
    val product: String = "",
    val title: String = "",
    val message: String = "",
    val occurredAt: String = "",
    val readAt: String? = null,
    val severity: String = "info",
    val actionUrl: String? = null,
    /** "service_renewal_reminder"; null when the server did not say. */
    val type: String? = null,
    /** When it was written; null when the server did not say. */
    val createdAt: String? = null,
    val metadata: JsonObject? = null,
) {
    val unread: Boolean get() = readAt == null
    val serviceId: String? get() = metadata?.str("serviceId")
    val target: AlertTarget? get() = AlertTarget.of(this)

    /** Color of the icon when the event asks for something, else null. */
    val tone: Tone? get() = when {
        severity == "error" -> Tone.Error
        severity == "warning" -> Tone.Warn
        type in EventTypes.reminders && metadata?.str("noticeKind") != "note" -> Tone.Warn
        else -> null
    }
}

/** Switches of "On this phone". [key] is part of the name of the saved choice. */
enum class AlertCategory(val key: String) {
    Expirations("expirations"), Suspensions("suspensions"), Replies("replies"), Orders("orders"), Security("security");

    companion object {
        /** Null: only in the list, never an alert of the phone. */
        fun of(event: Event): AlertCategory? = EventTypes.categories[event.type] ?: when {
            event.target is AlertTarget.Ticket -> Replies
            event.type?.startsWith("hosting_order_") == true || event.type?.startsWith("hosting_plan_") == true -> Orders
            event.product == "billing" -> Orders
            event.severity == "warning" || event.severity == "error" -> Expirations
            else -> null
        }
    }
}

/** Part of KmerHosting an event is about, for the filters. */
enum class EventArea {
    Vps, Hosting, Domains, Email, Billing, Other;

    companion object {
        fun of(event: Event, services: List<Service>): EventArea {
            val kind = event.metadata?.str("serviceType") ?: services.firstOrNull { it.uuid == event.serviceId }?.kind?.name
            return named(kind.orEmpty().lowercase()) ?: named(event.product) ?: if (AlertCategory.of(event) == AlertCategory.Orders) Billing else Other
        }

        private fun named(word: String): EventArea? = when {
            "lxc" in word || "kvm" in word || "vps" in word -> Vps
            "mail" in word -> Email
            "hosting" in word || "reseller" in word || word == "ssl" -> Hosting
            "domain" in word -> Domains
            word == "billing" -> Billing
            else -> null
        }
    }
}

/**
 * Chips above the list. [label] is an English key. [products]: every product whose events can belong to the chip,
 * asked to the server; [accepts] then chooses, because one product also writes about the services of others.
 */
enum class EventFilter(val label: String, val products: List<String>? = null) {
    All("All"), Unread("Unread"),
    Vps("VPS", listOf("lxc", "kvm", "hosting")),
    Hosting("Hosting", listOf("hosting", "ssl")),
    Domains("Domains", listOf("domain", "hosting")),
    Billing("Billing", listOf("billing", "dashboard", "hosting", "domain"));

    fun accepts(event: Event, services: List<Service>): Boolean = when (this) {
        All -> true
        Unread -> event.unread
        Vps -> EventArea.of(event, services) == EventArea.Vps
        Hosting -> EventArea.of(event, services) == EventArea.Hosting
        Domains -> EventArea.of(event, services) == EventArea.Domains
        // Credit used for a renewal belongs to the service; credit received belongs here.
        Billing -> EventArea.of(event, services) == EventArea.Billing || AlertCategory.of(event) == AlertCategory.Orders
    }
}

internal object EventTypes {
    val reminders = setOf("service_renewal_reminder", "domain_renewal_reminder", "renewal_reminder")
    val credited = setOf("camerpay_topup_completed", "referral_welcome_credit", "campaign_topup_bonus", "spending_cashback")
    val suspended = setOf("service_suspended", "overdue_service_suspended", "service_admin_suspended")
    val cancelled = setOf("service_cancelled", "provider_instance_removed")
    val active = setOf("service_admin_unsuspended", "service_cancellation_revoked", "service_activated", "hosting_activated", "free_hosting_reactivated")
    val renewed = setOf("service_renewal_succeeded")
    val notRenewed = setOf("service_renewal_issue", "service_renewal_failed", "renewal_payment_deadline")
    val autoOn = setOf("auto_renew_enabled", "service_auto_renew_enabled")
    val autoOff = setOf("auto_renew_disabled", "service_auto_renew_disabled")

    val categories: Map<String?, AlertCategory> = buildMap {
        fun put(category: AlertCategory, types: Iterable<String>) = types.forEach { put(it, category) }
        put(AlertCategory.Expirations, reminders + renewed + notRenewed + autoOn + autoOff + setOf("domain_expired", "manual_renewal_reminder"))
        put(
            AlertCategory.Suspensions,
            suspended + cancelled + setOf(
                "service_grace_expired", "service_terminated", "service_admin_unsuspended", "service_cancellation_scheduled",
                "service_cancellation_revoked", "provider_cancellation_failed", "free_hosting_reactivated", "free_vps_unused", "service_deletion_reminder",
            ),
        )
        put(AlertCategory.Replies, setOf("support_reply"))
        put(
            AlertCategory.Orders,
            credited + setOf(
                "camerpay_topup_failed", "camerpay_topup_cancelled", "camerpay_topup_refunded", "credit_adjusted", "card_payment_reversal",
                "hosting_reseller_order_paid", "service_activated", "hosting_activated", "hosting_provisioning_refunded", "hosting_storage_added", "account_credit_required",
            ),
        )
        put(
            AlertCategory.Security,
            setOf("account_suspended", "account_reactivated", "service_password_changed", "password_changed_by_admin", "profile_updated_by_admin", "team_invitation_accepted", "new_sign_in"),
        )
    }
}
