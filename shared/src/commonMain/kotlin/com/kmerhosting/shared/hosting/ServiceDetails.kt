package com.kmerhosting.shared.hosting

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.ServiceState

/** What a page can offer, whatever the exact status is. */
enum class Phase { Running, Preparing, Suspended, Ended }

/** Control panel of a hosting service. [label] is a product name, the same in every language. */
enum class ControlPanel(val label: String) {
    CPanel("cPanel"), DirectAdmin("DirectAdmin");

    companion object {
        fun of(text: String?): ControlPanel? = entries.firstOrNull { it.label.equals(text?.trim(), ignoreCase = true) }
    }
}

/** A service of the list completed by its [record], which is more recent; without it the list is enough. */
data class ServiceDetails(private val service: Service, private val record: ServiceRecord? = null) {
    private val current = service.copy(status = record?.status?.ifBlank { null } ?: service.status)
    private val status = current.status.lowercase()

    val id: String get() = service.id
    val uuid: String get() = service.uuid
    val name: String get() = service.title
    val state: ServiceState get() = ServiceState.of(current)
    val plan: String? get() = (record?.plan ?: service.plan)?.takeIf { it.isNotBlank() }
    val free: Boolean get() = service.copy(plan = plan).free
    val reseller: Boolean get() = service.kind == Service.Kind.Reseller
    val panel: ControlPanel? get() = ControlPanel.of(record?.details?.controlPanel) ?: ControlPanel.entries.firstOrNull { service.category.contains(it.label, ignoreCase = true) }
    val productId: String? get() = record?.productId

    val createdAt: String? get() = record?.activatedAt ?: record?.createdAt
    val renewsAt: String? get() = if (record != null) record.renewsAt else service.renewsAt
    val autoRenew: Boolean get() = record?.autoRenew ?: service.autoRenew
    val keptUntil: String? get() = record?.graceEndsAt ?: service.dataKeptUntil

    /** Day a planned cancellation takes effect. */
    val cancelAt: String? get() = record?.cancelAt ?: service.cancelAt

    /** The suspension comes from an unpaid renewal; null when the server does not say why. */
    val unpaid: Boolean? get() = (record?.suspensionSource ?: service.suspensionSource)?.let { it == "billing" }

    val phase: Phase get() = when {
        status in setOf("pending", "provisioning", "processing") -> Phase.Preparing
        status == "suspended" -> Phase.Suspended
        status == "expired" || ServiceState.ended(current) -> Phase.Ended
        else -> Phase.Running
    }

    val active: Boolean get() = status == "active"
    val cancelled: Boolean get() = status == "cancelled" || status == "canceled"
    val pastDue: Boolean get() = status == "past_due" || phase == Phase.Suspended

    /** Opening the panel of a free hosting that sleeps wakes it up. */
    val panelOpens: Boolean get() = active || (phase == Phase.Suspended && free)
}
