package com.kmerhosting.shared.account

/** Color of the dot beside a status. */
enum class Tone { Ok, Info, Warn, Error, Off }

/** Filter of the services list. */
enum class StatusGroup { Active, Attention, Stopped, Ended }

/** One word and one dot, the same everywhere. [word] is the English key of the translations. */
data class ServiceState(val word: String, val tone: Tone, val group: StatusGroup) {
    companion object {
        private val ended = setOf("cancelled", "canceled", "terminated", "deleted")

        /** Billing first, then the live state of the server, then the plain status. */
        fun of(service: Service, live: LiveServer? = null, nowMillis: Long = 0, renewsAtMillis: Long? = null): ServiceState {
            val status = service.status.lowercase()
            val state = live?.status?.lowercase()
            val lxc = service.kind == Service.Kind.Lxc
            return when {
                status == "expired" -> ServiceState("Expired", Tone.Error, if (lxc) StatusGroup.Ended else StatusGroup.Attention)
                status == "cancelled" || status == "canceled" -> ServiceState("Cancelled", Tone.Off, StatusGroup.Ended)
                status == "terminated" || status == "deleted" -> ServiceState("Terminated", Tone.Off, StatusGroup.Ended)
                service.unused -> ServiceState("Stopped", Tone.Off, StatusGroup.Stopped)
                status == "suspended" || state == "suspended" -> ServiceState("Suspended", Tone.Error, StatusGroup.Attention)
                status == "past_due" -> ServiceState("Payment due", Tone.Warn, StatusGroup.Attention)
                state == "running" -> ServiceState("Running", Tone.Ok, StatusGroup.Active)
                state == "stopped" -> ServiceState("Stopped", Tone.Off, StatusGroup.Stopped)
                state == "frozen" -> ServiceState("Frozen", Tone.Info, StatusGroup.Stopped)
                state == "deploying" || (lxc && (status == "pending" || status == "provisioning")) -> ServiceState("Deploying", Tone.Info, StatusGroup.Active)
                state == "failed" || status == "failed" -> ServiceState("Failed", Tone.Error, StatusGroup.Attention)
                status == "pending" || status == "provisioning" || status == "processing" -> ServiceState("Pending", Tone.Info, StatusGroup.Active)
                expiresSoon(service, nowMillis, renewsAtMillis) -> ServiceState("Expires soon", Tone.Warn, StatusGroup.Attention)
                status in setOf("active", "running", "paid", "registered", "provisioned") -> ServiceState("Active", Tone.Ok, StatusGroup.Active)
                else -> ServiceState(service.status.replace('_', ' ').replaceFirstChar { it.uppercase() }, Tone.Off, StatusGroup.Attention)
            }
        }

        fun ended(service: Service): Boolean =
            service.status.lowercase() in ended || (service.status.lowercase() == "expired" && service.kind == Service.Kind.Lxc)

        /** A domain with automatic renewal off, in its last 30 days. */
        fun expiresSoon(service: Service, nowMillis: Long, renewsAtMillis: Long?): Boolean =
            service.kind == Service.Kind.Domain && !service.autoRenew && renewsAtMillis != null && nowMillis > 0 &&
                renewsAtMillis - nowMillis in 0..30 * DAY

        const val DAY = 86_400_000L
    }
}
