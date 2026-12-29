package com.kmerhosting.shared.vps

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.long
import com.kmerhosting.shared.net.num
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlinx.serialization.json.JsonObject

/** An LXC server, through the VPS portal. [serviceUuid] is its id in the account, [instanceId] its id in the portal. */
class LxcApi(private val session: VpsSession, private val account: AccountApi, private val serviceUuid: String, instanceId: String) : VpsApi {
    override val kind = VpsKind.Lxc
    private val root = "/api/instances/$instanceId"

    override suspend fun detail(): VpsDetail = parseDetail(session.call("GET", root))

    override suspend fun metrics(range: UsageRange): List<VpsSample> =
        session.call("GET", "$root/metrics?range=${range.key}").list("metrics").mapNotNull(::sampleOf)

    override suspend fun power(action: PowerAction): String? =
        session.call("POST", "$root/actions", body("action" to action.key), timeoutMillis = 90_000).str("status")

    override suspend fun changePassword(password: String) {
        session.call("PATCH", "$root/root-password", body("password" to password), timeoutMillis = 60_000)
    }

    override suspend fun snapshots(): VpsSnapshots =
        session.call("GET", "$root/snapshots").let { answer -> VpsSnapshots(answer.list("snapshots").mapNotNull(::snapshotOf), answer.int("limit")) }

    override suspend fun createSnapshot(name: String) {
        session.call("POST", "$root/snapshots", body("name" to name), timeoutMillis = 180_000)
    }

    override suspend fun restoreSnapshot(snapshot: VpsSnapshot) {
        session.call("PUT", "$root/snapshots", body("name" to snapshot.name), timeoutMillis = 60_000)
    }

    override suspend fun deleteSnapshot(snapshot: VpsSnapshot) {
        session.call("DELETE", "$root/snapshots", body("name" to snapshot.name), timeoutMillis = 90_000)
    }

    override suspend fun history(before: String?): VpsEvents {
        val answer = session.call("GET", "$root/events?limit=$PAGE" + before?.let { "&before=$it" }.orEmpty())
        return VpsEvents(answer.list("events").mapNotNull(::eventOf), answer.str("nextBefore")?.takeIf { answer.bool("hasMore") })
    }

    override suspend fun setAutoRenew(enabled: Boolean) = account.setAutoRenew(serviceUuid, enabled)

    override suspend fun keep() {
        session.call("PATCH", "$root/subscription", body("action" to "resume"))
    }

    override suspend fun reactivate() {
        session.call("PATCH", "$root/subscription", body("action" to "reactivate_free"), timeoutMillis = 90_000)
    }

    override suspend fun terminalTicket(user: String): String =
        session.call("POST", "$root/terminal-ticket", if (user == "root") body() else body("user" to user)).str("ticket") ?: throw ApiError("unreadable_answer", status = 200)

    internal companion object {
        const val PAGE = 20
        private const val STORAGE_BLOCK_GB = 30
        private val UUID = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")

        /** Only a real id goes into an address. */
        fun known(instanceId: String) = UUID.matches(instanceId)

        fun parseDetail(answer: JsonObject): VpsDetail {
            val row = answer.obj("instance") ?: throw ApiError("unreadable_answer", status = 200)
            val traffic = answer.obj("traffic")
            return VpsDetail(
                kind = VpsKind.Lxc,
                hostname = row.str("hostname").orEmpty(),
                plan = row.str("planName").orEmpty(),
                free = row.str("planCode") == "free",
                status = row.str("status").orEmpty().lowercase(),
                billing = row.str("billingStatus") ?: "active",
                order = row.str("orderStatus") ?: "active",
                refunded = row.str("compensatedAt") != null,
                trafficBlocked = row.str("trafficStatus") == "blocked",
                vcpu = row.int("vcpu"),
                ramMb = row.long("ramMb"),
                diskGb = row.long("diskGb")?.let { it + STORAGE_BLOCK_GB * (row.long("storageAddonBlocks") ?: 0) },
                trafficTb = row.num("trafficTb"),
                os = row.str("distribution"),
                country = row.str("hostCountry"),
                continent = row.str("hostContinent"),
                region = row.str("region"),
                sshHost = row.str("sshHost"),
                sshPort = row.int("sshPort"),
                extraPorts = row.obj("extraPorts")?.let { VpsPorts(it.int("start") ?: return@let null, it.int("end") ?: return@let null, it.int("count") ?: 0) },
                ipv6 = row.str("ipv6"),
                snapshots = answer.list("snapshots").mapNotNull(::snapshotOf),
                snapshotLimit = row.int("snapshots"),
                autoRenew = row.bool("autoRenew"),
                canChangeRenewal = row.str("planCode") != "free" && row.str("billingStatus").let { it == null || it == "active" || it == "past_due" },
                months = row.int("billingMonths") ?: 1,
                renewsAt = row.str("renewsAt"),
                createdAt = row.str("createdAt"),
                lastUsedAt = row.str("lastUsedAt"),
                graceEndsAt = row.str("graceEndsAt"),
                suspendedAt = row.str("suspendedAt"),
                cancelAt = row.str("cancelAt"),
                deleteAt = row.str("deleteAt"),
                traffic = traffic?.let { VpsTraffic((it.long("rxBytes") ?: 0) + (it.long("txBytes") ?: 0), it.long("quotaBytes") ?: 0, it.str("periodEnd")) },
                events = answer.list("events").mapNotNull(::eventOf),
                eventsNext = answer.str("eventsNextBefore")?.takeIf { answer.bool("eventsHasMore") },
            )
        }

        fun snapshotOf(row: JsonObject): VpsSnapshot? =
            row.str("name")?.let { VpsSnapshot(it, row.str("createdAt"), description = row.str("description"), expiresAt = row.str("expiresAt")) }

        fun eventOf(row: JsonObject): VpsEvent? {
            val more = row.obj("metadata")
            return VpsEvent(
                id = row.str("id") ?: return null,
                message = row.str("message") ?: return null,
                createdAt = row.str("createdAt"),
                level = row.str("level") ?: "info",
                snapshot = more?.str("snapshot"),
                domain = more?.str("domain"),
                from = more?.str("from"),
                to = more?.str("to"),
                memberEmail = more?.takeIf { it.str("kind") == "team.member.write" }?.str("memberEmail"),
            )
        }
    }
}
