package com.kmerhosting.shared.vps

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.long
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject

/** A KVM server. Changes are accepted first and happen a little later. */
class KvmApi(private val backend: Backend, private val serviceUuid: String) : VpsApi {
    override val kind = VpsKind.Kvm

    private suspend fun call(route: String, vararg fields: Pair<String, Any?>, repeat: Repeat = Repeat.Never) =
        backend.call("dashboard-kvm-provider", "?path=" + route.replace("/", "%2F"), body("serviceId" to serviceUuid, *fields), repeat, timeoutMillis = 60_000)

    override suspend fun detail(): VpsDetail = coroutineScope {
        val main = async { call("/details", repeat = Repeat.Read) }
        // The page stays useful without its snapshots.
        val snapshots = async { try { snapshots().items } catch (_: ApiError) { null } }
        parseDetail(main.await()).copy(snapshots = snapshots.await())
    }

    override suspend fun metrics(range: UsageRange): List<VpsSample> = emptyList()

    /** Stop asks the system to shut down; it does not cut the power. */
    override suspend fun power(action: PowerAction): String? {
        val word = when (action) {
            PowerAction.Start -> "start"
            PowerAction.Restart -> "restart"
            PowerAction.Stop -> "shutdown"
            PowerAction.Freeze -> throw ApiError("invalid_action", status = 400)
        }
        call("/action", "action" to word)
        return null
    }

    override suspend fun changePassword(password: String) {
        call("/reset-password", "password" to password)
    }

    override suspend fun snapshots(): VpsSnapshots =
        VpsSnapshots(call("/snapshots/list", repeat = Repeat.Read).list("snapshots").mapNotNull(::snapshotOf), limit = null)

    override suspend fun createSnapshot(name: String) {
        call("/snapshots/create", "name" to name)
    }

    override suspend fun restoreSnapshot(snapshot: VpsSnapshot) {
        call("/snapshots/rollback", "snapshotId" to snapshot.id)
    }

    override suspend fun deleteSnapshot(snapshot: VpsSnapshot) {
        call("/snapshots/delete", "snapshotId" to snapshot.id)
    }

    override suspend fun history(before: String?): VpsEvents =
        VpsEvents(call("/jobs", repeat = Repeat.Read).list("jobs").mapNotNull(::jobOf), next = null)

    override suspend fun setAutoRenew(enabled: Boolean) {
        call("/auto-renew", "enabled" to enabled, repeat = Repeat.Write)
    }

    override suspend fun keep() = throw ApiError("provider_cancellation_reversal_unavailable", status = 409)
    override suspend fun reactivate() = throw ApiError("invalid_action", status = 400)
    override suspend fun terminalTicket(user: String) = throw ApiError("invalid_action", status = 400)

    internal companion object {
        fun parseDetail(answer: JsonObject): VpsDetail {
            val service = answer.obj("service") ?: throw ApiError("unreadable_answer", status = 200)
            val server = answer.obj("instance")
            val actions = answer.obj("actions")
            val status = service.str("status").orEmpty().lowercase()
            val cancelling = service.bool("cancellationScheduled")
            return VpsDetail(
                kind = VpsKind.Kvm,
                hostname = server?.str("hostname") ?: server?.str("displayName") ?: service.str("name").orEmpty().substringAfterLast(" · ").trim(),
                plan = service.str("plan").orEmpty(),
                status = server?.str("status").orEmpty().lowercase(),
                billing = if (cancelling && status == "active") "cancellation_scheduled" else status.ifEmpty { "active" },
                order = if (status == "pending") "provisioning" else "active",
                vcpu = server?.int("cpuCores"),
                ramMb = server?.long("ramGb")?.let { it * 1024 },
                diskGb = server?.long("diskGb"),
                os = server?.str("osType"),
                region = server?.str("region") ?: server?.str("dataCenter"),
                ipv4 = server?.str("ipv4"),
                ipv6 = server?.str("ipv6"),
                user = server?.str("defaultUser") ?: "root",
                autoRenew = service.bool("autoRenew"),
                canChangeRenewal = actions?.bool("autoRenew") ?: false,
                months = service.int("billingMonths") ?: 1,
                renewsAt = service.str("renewsAt"),
                createdAt = server?.str("createdAt"),
                cancelAt = service.str("cancelAt") ?: service.str("providerCancelAt"),
                accepted = buildSet {
                    if (actions?.bool("start") == true) add(PowerAction.Start)
                    if (actions?.bool("restart") == true) add(PowerAction.Restart)
                    if (actions?.bool("shutdown") == true) add(PowerAction.Stop)
                },
                acceptsPassword = actions?.bool("resetPassword") ?: false,
            )
        }

        fun snapshotOf(row: JsonObject): VpsSnapshot? {
            val id = row.str("snapshotId") ?: return null
            return VpsSnapshot(row.str("name") ?: id, row.str("createdDate"), id, row.str("description"), row.str("autoDeleteDate"))
        }

        fun jobOf(row: JsonObject): VpsEvent? = VpsEvent(
            id = row.str("id") ?: return null,
            message = row.str("action") ?: return null,
            createdAt = row.str("finishedAt") ?: row.str("createdAt"),
            source = row.str("source") ?: "",
            outcome = if (row.bool("failed")) "failed" else row.str("status"),
        )
    }
}
