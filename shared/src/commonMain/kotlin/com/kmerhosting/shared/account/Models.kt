package com.kmerhosting.shared.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Answer of `/account/summary`: what the home, the services list and the account need. */
@Serializable
data class Summary(
    val user: User = User(),
    val profile: Profile = Profile(),
    val credit: Credit = Credit(),
    val debt: Debt = Debt(),
    val services: List<Service> = emptyList(),
    val unreadNotificationCount: Int = 0,
    val member: Member? = null,
) {
    @Serializable
    data class User(val id: String = "", val email: String = "", val fullName: String? = null, val emailVerifiedAt: String? = null, val createdAt: String? = null)

    @Serializable
    data class Credit(val balanceMicros: Long = 0, val updatedAt: String? = null)

    @Serializable
    data class Debt(val balanceMicros: Long = 0, val status: String = "clear", val dueDate: String? = null)

    @Serializable
    data class Member(val id: String, val email: String = "", val fullName: String = "", val permissions: List<String> = emptyList(), val role: String = "custom")
}

@Serializable
data class Profile(
    val fullName: String = "",
    val firstName: String = "",
    val username: String = "",
    val email: String = "",
    val phone: String = "",
    val countryCode: String = "",
    val companyName: String = "",
    val country: String = "",
    val preferredLanguage: String = "",
    val preferredLanguageSource: String = "default",
    val timezone: String = "",
    val profilePhotoUrl: String? = null,
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
) {
    @Serializable
    data class NotificationPreferences(val securityAlerts: Boolean = true, val newsletter: Boolean = false, val marketingOffers: Boolean = true)

    /** "Aïcha" in "Hello, Aïcha". */
    val shortName: String get() = firstName.ifBlank { fullName.trim().substringBefore(' ') }.ifBlank { username }
}

@Serializable
data class Service(
    /** "service:<uuid>". Most other calls take [uuid]. */
    val id: String,
    val name: String = "",
    val plan: String? = null,
    val status: String = "",
    val category: String = "",
    val renewsAt: String? = null,
    val autoRenew: Boolean = false,
    val managementMode: String = "",
    val billingHold: Boolean = false,
    /** LXC only: id of the server in the VPS portal. */
    val instanceId: String? = null,
    val sourceSystem: String? = null,
    val managementId: String? = null,
    /** Suspended service: day its data is deleted, when it is known. */
    val dataKeptUntil: String? = null,
    /** Day a cancellation takes effect, when one is planned. */
    val cancelAt: String? = null,
    /** Who suspended it: "billing", "admin", "cancellation", "provider" or "inactivity"; null when it is not said. */
    val suspensionSource: String? = null,
    /** Email only, when it is known. */
    @SerialName("mailboxCount") val mailboxes: Int? = null,
) {
    val uuid: String get() = id.substringAfter(':')

    /** Free VPS stopped because nobody used it: its owner can start it again, there is nothing to settle. */
    val unused: Boolean get() = kind == Kind.Lxc && status.equals("suspended", ignoreCase = true) && suspensionSource == "inactivity"

    /** "LXC VPS · vps-douala-01" is shown "vps-douala-01". */
    val title: String get() = name.substringAfterLast(" · ").trim()

    val kind: Kind get() {
        val c = category.lowercase()
        return when {
            "lxc" in c -> Kind.Lxc
            "kvm" in c || "vps" in c -> Kind.Kvm
            "reseller" in c -> Kind.Reseller
            "hosting" in c && "mail" !in c -> Kind.Hosting
            "domain" in c -> Kind.Domain
            "mail" in c -> Kind.Email
            else -> Kind.Other
        }
    }

    val free: Boolean get() = plan?.contains(Regex("\\bfree\\b", RegexOption.IGNORE_CASE)) == true

    enum class Kind { Lxc, Kvm, Hosting, Reseller, Domain, Email, Other }
}

/** Live state of an LXC server. Null values are unknown, never zero. */
@Serializable
data class LiveServer(
    val serviceId: String = "",
    val sampledAt: String? = null,
    val status: String? = null,
    val cpuPercent: Double? = null,
    val vcpu: Double? = null,
    val memoryUsedBytes: Long? = null,
    val memoryLimitBytes: Long? = null,
    val diskUsedBytes: Long? = null,
    val diskLimitBytes: Long? = null,
    val trafficUsedBytes: Long? = null,
    val trafficLimitBytes: Long? = null,
    val periodEnd: String? = null,
)

/** An account the person may open: their own, or one where they were invited. */
@Serializable
data class TeamAccount(val id: String, val name: String = "", val email: String = "", val role: String = "custom", val permissions: List<String> = emptyList())

/** One line of `/summary` of the renewals. */
@Serializable
data class Renewal(
    val key: String = "",
    val source: String = "",
    val serviceId: String = "",
    val serviceType: String = "",
    val name: String = "",
    val plan: String? = null,
    val status: String = "",
    val renewsAt: String? = null,
    val autoRenew: Boolean = false,
    val canToggle: Boolean = false,
    val toggleBlockedReason: String? = null,
    val renewalPriceUsd: Double? = null,
    val billingMonths: Int = 1,
) {
    val title: String get() = name.substringAfterLast(" · ").trim()
}
