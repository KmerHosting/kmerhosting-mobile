package com.kmerhosting.app.ui.nav

/**
 * Doors between the areas. Each area adds its own inner screens in its own package, with its own sealed
 * interface; what is here is what other areas may open.
 */
sealed interface HomeRoute : Route { data object Home : HomeRoute }
sealed interface ServicesRoute : Route { data class List(val filter: String? = null) : ServicesRoute }

/** Any LXC or KVM server, by the id of the summary ("service:<uuid>"). */
interface VpsRoute : Route { val id: String; data class Overview(override val id: String) : VpsRoute }
interface HostingRoute : Route { val id: String; data class Overview(override val id: String) : HostingRoute }
interface DomainRoute : Route { val id: String; data class Overview(override val id: String) : DomainRoute }
interface EmailRoute : Route { val id: String; data class Overview(override val id: String) : EmailRoute }

interface BillingRoute : Route {
    data object Overview : BillingRoute
    data object Renewals : BillingRoute
    data object Documents : BillingRoute
}
interface SupportRoute : Route {
    data object Tickets : SupportRoute
    data class Ticket(val id: String) : SupportRoute
    /** [serviceId]: the service the question is about, already chosen. */
    data class New(val serviceId: String? = null) : SupportRoute
}
interface NotificationsRoute : Route { data object List : NotificationsRoute }
interface AccountRoute : Route {
    data object Overview : AccountRoute
    data object Profile : AccountRoute
    data object Preferences : AccountRoute
}
