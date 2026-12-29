package com.kmerhosting.app.ui.services

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Status
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.DomainRoute
import com.kmerhosting.app.ui.nav.EmailRoute
import com.kmerhosting.app.ui.nav.HostingRoute
import com.kmerhosting.app.ui.nav.Route
import com.kmerhosting.app.ui.nav.VpsRoute
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Service.Kind
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.services.ServiceLine

/** A service in a list: its icon, its name, a [detail] and its state. */
@Composable
fun ServiceRow(service: Service, state: ServiceState, detail: String?, onClick: (() -> Unit)? = null) =
    Item(service.title, detail, serviceIcon(service.kind), onClick = onClick) { Status(state) }

fun serviceIcon(kind: Kind): ImageVector = when (kind) {
    Kind.Lxc, Kind.Kvm -> Carbon.VirtualMachine
    Kind.Domain -> Carbon.Earth
    Kind.Email -> Carbon.Email
    Kind.Hosting, Kind.Reseller, Kind.Other -> Carbon.Application
}

/** First screen of a service. Null for a product this version does not know. */
fun serviceRoute(service: Service): Route? = when (service.kind) {
    Kind.Lxc, Kind.Kvm -> VpsRoute.Overview(service.id)
    Kind.Hosting, Kind.Reseller -> HostingRoute.Overview(service.id)
    Kind.Domain -> DomainRoute.Overview(service.id)
    Kind.Email -> EmailRoute.Overview(service.id)
    Kind.Other -> null
}

/** "LXC VPS", "Shared hosting", "Domain". */
fun serviceType(service: Service): String = when (service.kind) {
    Kind.Lxc -> t("LXC VPS")
    Kind.Kvm -> t("KVM VPS")
    Kind.Hosting -> t("Shared hosting")
    Kind.Reseller -> t("Reseller hosting")
    Kind.Domain -> t("Domain")
    Kind.Email -> t("Email")
    Kind.Other -> service.category
}

/** On the home: what the service is. "LXC VPS, Tiny 4G", "Email, 6 mailboxes". */
fun homeDetail(service: Service): String {
    val mailboxes = service.mailboxes
    return when {
        service.kind == Kind.Domain -> t("Domain name")
        service.kind == Kind.Email && mailboxes != null -> tn(mailboxes, "Email, 1 mailbox", "Email, {0} mailboxes")
        service.plan.isNullOrBlank() -> serviceType(service)
        else -> t("{0}, {1}", serviceType(service), service.plan)
    }
}

/** In the list: when something happens next. "Domain, expires Jan 4". */
fun listDetail(line: ServiceLine): String {
    val date = line.date?.let(formats::day) ?: return serviceType(line.service)
    return t(if (line.expires) "{0}, expires {1}" else "{0}, renews {1}", serviceType(line.service), date)
}
