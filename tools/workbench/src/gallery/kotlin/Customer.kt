import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.store.Cache

/** What the servers may answer to one customer, in the shapes they really use: missing dates, empty words, negative amounts. */
enum class Customer { Busy, New, Troubled, Strange, Offline }

const val VPS = "11111111-1111-4111-8111-111111111111"
const val KVM = "22222222-2222-4222-8222-222222222222"
const val HOSTING = "33333333-3333-4333-8333-333333333333"
const val DOMAIN = "44444444-4444-4444-8444-444444444444"
const val EMAIL = "55555555-5555-4555-8555-555555555555"
const val SUSPENDED = "66666666-6666-4666-8666-666666666666"
const val INSTANCE = "77777777-7777-4777-8777-777777777777"
const val TICKET = "88888888-8888-4888-8888-888888888888"

class FakeServers(var customer: Customer) : HttpEngine {
    override suspend fun send(request: HttpRequest): HttpResponse {
        if (customer == Customer.Offline) throw NoAnswer()
        val summary = "account%2Fsummary" in request.url
        if (customer == Customer.Troubled && !summary) return answer("""{"error":{"code":"internal_error","message":"No."}}""", 500)
        if (customer == Customer.Strange && !summary) return answer(STRANGE)
        val body = if (customer == Customer.New) nothing(request, summary) else busy(request, summary)
        return if (body == null) answer("""{"error":{"code":"route_not_found","message":"No."}}""", 404) else answer(body)
    }

    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()

    /** Nothing in the expected form. */
    private val STRANGE = listOf("entries", "documents", "services", "servers", "items", "accounts", "events", "tickets", "ticket", "sessions", "mailboxes", "account", "profile", "instance", "snapshots", "records", "domains")
        .joinToString(prefix = "{", postfix = "}") { "\"$it\":[7,{\"id\":{}}]" }

    private fun answer(body: String, status: Int = 200) = HttpResponse(status, mapOf("set-cookie" to "yts_session=cookie; Path=/"), body.encodeToByteArray())

    private fun person(credit: Long, debt: Long, services: String) = """{"user":{"id":"user","email":"aicha@agence.example","fullName":null,"emailVerifiedAt":null,"createdAt":"2026-12-01T06:00:00.123456+00:00"},
        "profile":{"fullName":"Aïcha Nguemo","firstName":"Aïcha","username":"","email":"aicha@agence.example","phone":"","countryCode":"","companyName":"","country":"","preferredLanguage":"en","timezone":"","profilePhotoUrl":null,
        "notificationPreferences":{"securityAlerts":true,"newsletter":false,"marketingOffers":true}},
        "credit":{"balanceMicros":$credit,"updatedAt":null},"debt":{"balanceMicros":$debt,"status":"clear","dueDate":null},"services":[$services],"unreadNotificationCount":3,"member":null}"""

    private fun nothing(request: HttpRequest, summary: Boolean): String = when {
        summary -> person(0, 0, "")
        "deletion/status" in request.url -> """{"exists":true,"eligible":false,"minimumAgeDays":60,"reRegistrationWaitDays":90,"createdAt":"2026-12-20T06:00:00.123456+00:00","eligibleAt":"2027-02-18T06:00:00.123456+00:00","accountAgeDays":9,"creditMicros":0,"blockers":[]}"""
        else -> """{"entries":[],"total":0,"documents":[],"services":[],"servers":[],"items":[],"accounts":[],"events":[],"hasMore":false,"tickets":[],"sessions":[],"mailboxes":[],"ticket":null,"messages":[]}"""
    }

    private fun service(id: String, name: String, category: String, status: String = "active", more: String = "") =
        """{"id":"service:$id","name":"$name","plan":null,"status":"$status","category":"$category","renewsAt":${if (status == "active") "\"2027-01-11T06:00:00+00:00\"" else "null"},"autoRenew":true,"managementMode":"","billingHold":false,"instanceId":null,"sourceSystem":null,"managementId":null,"dataKeptUntil":null,"cancelAt":null,"suspensionSource":null$more}"""

    private fun movement(at: Int) = when (at % 4) {
        0 -> """{"id":"m$at","type":"service_debit","amountMicros":-4990000,"balanceAfterMicros":1,"product":"lxc","description":"","createdAt":"2026-12-11T06:00:00.123456+00:00"}"""
        1 -> """{"id":"m$at","type":"admin_credit","amountMicros":25000000,"balanceAfterMicros":1,"product":"dash","description":"Account credit top-up","createdAt":"2026-12-10T06:00:00Z"}"""
        2 -> """{"id":"m$at","type":"adjustment","amountMicros":0,"balanceAfterMicros":0,"product":"","description":"Something new","createdAt":null}"""
        else -> """{"id":"m$at","type":"renewal","amountMicros":-1,"balanceAfterMicros":-1,"product":"domain","description":"Domain renewal: agence-nguemo.com","createdAt":"2026-11-10T06:00:00+00:00"}"""
    }

    private fun event(at: Int, type: String?, product: String, severity: String) =
        """{"id":"central:$at","product":"$product","title":"Something happened","message":"","occurredAt":"${if (at < 3) "2026-12-29T07:00:00+00:00" else "2026-12-2${at % 8}T07:00:00+00:00"}","readAt":null,"severity":"$severity","actionUrl":null,"type":${type?.let { "\"$it\"" }},"metadata":{"serviceId":"$VPS"}}"""

    private fun busy(request: HttpRequest, summary: Boolean): String? {
        val url = request.url
        val body = request.body.orEmpty()
        return when {
            summary -> person(
                18_400_000, 2_500_000,
                listOf(
                    service(VPS, "LXC VPS · vps-douala-01", "LXC VPS").replace("\"instanceId\":null", "\"instanceId\":\"$INSTANCE\""),
                    service(KVM, "KVM VPS · kvm-paris-02", "KVM VPS"), service(HOSTING, "agence-nguemo.com", "cPanel Shared Hosting"),
                    service(DOMAIN, "agence-nguemo.com", "Domain"), service(EMAIL, "agence-nguemo.com", "Email Hosting", more = ",\"mailboxCount\":2"),
                    service(SUSPENDED, "", "Reseller Hosting", "suspended"),
                ).joinToString(),
            )
            "lxc-usage" in url -> """{"servers":[{"serviceId":"service:$VPS","sampledAt":null,"status":"running","cpuPercent":null,"vcpu":2,"memoryUsedBytes":1073741824,"memoryLimitBytes":4294967296,"diskUsedBytes":null,"diskLimitBytes":53687091200,"trafficUsedBytes":0,"trafficLimitBytes":null,"periodEnd":null}]}"""
            "hosting%2Fsummary" in url -> """{"services":[
                {"id":"$HOSTING","service_type":"shared_hosting","source_system":"hosting","source_record_id":"h1","status":"active","plan_name":"Starter","activated_at":null,"created_at":"2026-03-02T00:00:00Z","renews_at":"2027-03-02T00:00:00Z","auto_renew":true,"grace_ends_at":null,"details":null},
                {"id":"$SUSPENDED","service_type":"reseller_hosting","source_system":"hosting","source_record_id":"h2","status":"suspended","plan_name":null,"grace_ends_at":"2027-01-16T06:00:00+00:00","details":{"control_panel":"cpanel"}},
                {"id":"$DOMAIN","service_type":"domain","source_system":"spaceship","source_record_id":"d1","status":"active","activated_at":"2024-03-02T00:00:00Z","renews_at":"2027-03-02T00:00:00Z"}]}"""
            "dashboard-renewals" in url -> """{"items":[${listOf(VPS to "lxc_vps", KVM to "kvm_vps", HOSTING to "shared_hosting", DOMAIN to "domain", EMAIL to "email_hosting").joinToString { (id, type) ->
                """{"key":"$id","source":"central","serviceId":"$id","serviceType":"$type","name":"agence-nguemo.com","plan":null,"status":"active","renewsAt":${if (type == "domain") "null" else "\"2027-01-11T06:00:00+00:00\""},"autoRenew":true,"canToggle":${type != "domain"},"toggleBlockedReason":null,"renewalPriceUsd":${if (type == "email_hosting") "null" else "4.99"},"billingMonths":1}"""
            }}]}"""
            "credit/history" in url -> {
                val page = Regex("\"page\":(\\d+)").find(body)!!.groupValues[1].toInt()
                """{"entries":[${(page * 25 until minOf(60, page * 25 + 25)).joinToString { movement(it) }}],"total":60,"page":$page,"limit":25}"""
            }
            "billing-documents" in url -> """{"documents":[
                {"id":"doc1","kind":"invoice","number":"INV-20261211-7F21A9C4B0","product":"lxc","status":"paid","amount_usd_micros":4990000,"description":"","issued_at":"2026-12-11T06:00:00Z","serviceId":"$VPS","billingMonths":1},
                {"id":"doc2","kind":"receipt","number":"","product":"dash","status":"","amount_usd_micros":0,"description":"","issued_at":null},
                {"id":"doc3","kind":"credit_note","number":"CN-1","product":"new","status":"void","amount_usd_micros":-4990000,"description":"x","issued_at":"2025-12-11T06:00:00+00:00","serviceId":null,"billingMonths":null}]}"""
            "account/sessions" in url -> """{"sessions":[{"id":"s1","lastSeenAt":"2026-12-29T09:00:00Z","userAgent":null,"ipAddress":null,"current":true},{"id":"s2","lastSeenAt":null,"userAgent":"Chrome/120 Windows","ipAddress":"2a02:4780:28:1::1","current":false}]}"""
            "deletion/status" in url -> """{"exists":true,"eligible":false,"minimumAgeDays":60,"reRegistrationWaitDays":90,"createdAt":"2026-12-01T06:00:00Z","eligibleAt":"2027-01-30T06:00:00Z","accountAgeDays":28,"creditMicros":18400000,"blockers":[{"source":"central","service_type":"lxc_vps","id":"$VPS","name":"LXC VPS · vps-douala-01","status":"active"}]}"""
            "notifications/list" in url -> """{"events":[${listOf(event(1, "service_renewal_reminder", "lxc", "warning"), event(2, null, "", "info"), event(3, "invoice_paid", "dash", "success"), event(4, "new_sign_in", "security", "info"), event(5, "service_suspended", "hosting", "error")).joinToString()}],"hasMore":false}"""
            "support/list" in url -> """{"tickets":[${ticket()}]}"""
            "support/view" in url -> """{"ticket":${ticket()},"messages":[{"id":"m1","author":"customer","authorName":null,"body":"Hello","createdAt":"2026-12-29T07:41:00Z","attachments":[{"id":"f1","name":"error-page.png","contentType":"image/png","size":430080}]},{"id":"m2","author":"support","authorName":"Paul","body":"","createdAt":"2026-12-29T08:41:00Z","attachments":[]}]}"""
            "dashboard-team" in url -> """{"accounts":[{"id":"other","name":"","email":"paul@example.com","role":"custom","permissions":[]}]}"""
            url.endsWith("/sso/launch") -> """{"authorizeUrl":"https://lxc.kmerhosting.com/login?kh_sso=ticket&return_to=%2Fdashboard","expiresAt":"2026-12-29T09:30:00Z"}"""
            "/metrics" in url -> """{"metrics":[{"sampledAt":"2026-12-29T09:00:00Z","cpuPercent":2.5,"memoryUsedBytes":"1","networkRxBytes":null}]}"""
            "/events" in url -> """{"events":[{"id":"9","level":"info","message":"Instance started","metadata":null,"createdAt":null}],"hasMore":false}"""
            url.endsWith("$INSTANCE/snapshots") -> """{"snapshots":[{"name":"clean","createdAt":null,"expiresAt":null}],"limit":3}"""
            url.endsWith("/api/instances/$INSTANCE") -> """{"instance":{"hostname":"web","planCode":"t4g","planName":null,"status":"running","billingStatus":"active","vcpu":2,"ramMb":"4096","diskGb":50,"snapshots":3,"sshHost":null,"sshPort":null,"extraPorts":null,"autoRenew":true,"billingMonths":1},"snapshots":[],"events":[],"eventsHasMore":false,"eventsNextBefore":null,"traffic":null}"""
            "lxc.kmerhosting.com" in url -> """{"ok":true}"""
            "kvm-provider" in url && "details" in url -> """{"service":{"id":"service:$KVM","name":"KVM VPS · kvm-paris-02","status":"active","autoRenew":true,"cancellationScheduled":false,"cancelAt":null},"instance":{"connected":false,"status":null,"hostname":null,"cpuCores":null},"actions":{"start":false,"shutdown":true,"restart":true}}"""
            "kvm-provider" in url -> """{"snapshots":[],"jobs":[]}"""
            "product-gateway" in url && "emails" in body -> """{"ok":true,"wallet":null,"services":[{"id":"$EMAIL","domain_name":"agence-nguemo.com","mailbox_limit":null}],"mailboxes":[{"id":"b1","service_id":"$EMAIL","email":"jean@agence-nguemo.com","quota_bytes":"100","used_bytes":null,"imap_enabled":true,"pop3_enabled":false}]}"""
            "service/stats" in body -> """{"account":{"diskUsedMb":"12.5","diskLimitMb":"unlimited","bandwidthUsedMb":null,"bandwidthLimitMb":0,"emailsUsed":2,"emailsLimit":"","databasesUsed":0,"databasesLimit":10}}"""
            "service/credentials" in body -> """{"panelUrl":null,"username":"","passwordAvailable":false}"""
            "service/invoices" in body -> """{"invoices":[],"nextCursor":null}"""
            "spaceship" in url && "dns" in url -> """{"total":2,"records":[{"type":"A","name":"app","ttl":1800,"address":"203.0.113.24","group":{"type":"custom"}},{"type":"SRV","name":"_sip._tcp","ttl":60,"port":5060}]}"""
            "spaceship" in url -> """{"domains":[{"id":"domain-record:d1","name":"agence-nguemo.com","status":"active","lifecycleStatus":"registered","expiresAt":null,"locked":true,"privacyLevel":"high","nameserverProvider":"basic","nameservers":[]}]}"""
            else -> null
        }
    }

    private fun ticket() = """{"id":"$TICKET","reference":"KH-7F21A9C4","department":"support@kmerhosting.com","subject":"Website","status":"answered","createdAt":"2026-12-29T07:41:00Z","updatedAt":"2026-12-29T07:41:00Z","lastReplyAt":null,"lastReplyBy":null,"closedAt":null,"rating":null,"ratingComment":null,"ratedAt":null}"""
}

/** Everything the app keeps, in memory. */
class PhoneMemory(vararg known: Pair<String, String>) : SecretStore, Prefs, Cache {
    private val files = java.util.concurrent.ConcurrentHashMap(known.toMap())
    override fun read(name: String): String? = files[name]
    override fun write(name: String, value: String?) { if (value == null) files.remove(name) else files[name] = value }
    override fun get(name: String): String? = read(name)
    override fun set(name: String, value: String?) = write(name, value)
    override fun clear() = files.clear()
}
