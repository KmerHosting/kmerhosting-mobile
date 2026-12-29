import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.KmerApp
import com.kmerhosting.app.ui.LocalSettings
import com.kmerhosting.app.ui.Settings
import com.kmerhosting.app.ui.account.DeletedRoute
import com.kmerhosting.app.ui.account.DeletionRoute
import com.kmerhosting.app.ui.account.DevicesRoute
import com.kmerhosting.app.ui.account.HelpRoute
import com.kmerhosting.app.ui.account.LanguageRoute
import com.kmerhosting.app.ui.account.LicensesRoute
import com.kmerhosting.app.ui.billing.DocumentDetail
import com.kmerhosting.app.ui.domains.DnsRecords
import com.kmerhosting.app.ui.domains.Nameservers
import com.kmerhosting.app.ui.domains.RecordForm
import com.kmerhosting.app.ui.email.MailboxRoute
import com.kmerhosting.app.ui.hosting.PanelSignInRoute
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.nav.AccountRoute
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.DomainRoute
import com.kmerhosting.app.ui.nav.EmailRoute
import com.kmerhosting.app.ui.nav.HomeRoute
import com.kmerhosting.app.ui.nav.HostingRoute
import com.kmerhosting.app.ui.nav.NotificationsRoute
import com.kmerhosting.app.ui.nav.Route
import com.kmerhosting.app.ui.nav.ServicesRoute
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.nav.VpsRoute
import com.kmerhosting.app.ui.newNavigator
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.WindowBars
import com.kmerhosting.app.ui.support.Submitted
import com.kmerhosting.app.ui.theme.KhFonts
import com.kmerhosting.app.ui.vps.Access
import com.kmerhosting.app.ui.vps.Snapshots
import com.kmerhosting.app.ui.vps.Terminal
import com.kmerhosting.app.ui.vps.Usage
import com.kmerhosting.app.ui.vps.VpsBillingRoute
import com.kmerhosting.app.ui.vps.VpsHistoryRoute
import com.kmerhosting.shared.JvmCrypto
import com.kmerhosting.shared.JvmFormats
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.format.Translator
import java.io.File
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlinx.coroutines.CoroutineExceptionHandler

/** Opens the real app as a signed-in customer and goes from every screen to every other one, with the real transitions. */
class WalkTest {
    private val routes: List<Route> = listOf(
        HomeRoute.Home, NotificationsRoute.List, ServicesRoute.List(), ServicesRoute.List("vps"),
        VpsRoute.Overview("service:$VPS"), VpsHistoryRoute("service:$VPS"), VpsBillingRoute("service:$VPS"), Usage("service:$VPS"), Access("service:$VPS"), Snapshots("service:$VPS"), Terminal("service:$VPS"),
        VpsRoute.Overview("service:$KVM"), Snapshots("service:$KVM"),
        HostingRoute.Overview("service:$HOSTING"), PanelSignInRoute("service:$HOSTING"), HostingRoute.Overview("service:$SUSPENDED"),
        DomainRoute.Overview("service:$DOMAIN"), DnsRecords("service:$DOMAIN"), Nameservers("service:$DOMAIN"), RecordForm("service:$DOMAIN"),
        EmailRoute.Overview("service:$EMAIL"), MailboxRoute("service:$EMAIL", "b1"),
        BillingRoute.Overview, BillingRoute.Renewals, BillingRoute.Documents, DocumentDetail("doc1"), DocumentDetail("doc2"), DocumentDetail("doc3"),
        SupportRoute.Tickets, SupportRoute.Ticket(TICKET), SupportRoute.New(), Submitted(TICKET, "KH-7F21A9C4"),
        AccountRoute.Overview, AccountRoute.Profile, AccountRoute.Preferences, LanguageRoute, DevicesRoute, HelpRoute, LicensesRoute, DeletionRoute, DeletedRoute(null),
    )

    private class Phone(customer: Customer) : AutoCloseable {
        init {
            I18n.formats = JvmFormats(Locale.ENGLISH, ZoneId.of("Africa/Douala"), now = { NOW }, pattern = ::pattern)
            I18n.translator = Translator("en", emptyMap())
        }

        val servers = FakeServers(customer)
        val broken = java.util.concurrent.ConcurrentLinkedQueue<Throwable>()
        val nav = newNavigator()
        private val prefs = PhoneMemory("first-steps" to "done")
        val kmer = Kmer(servers, PhoneMemory(), prefs, PhoneMemory(), object : Clock { override fun now() = NOW }, JvmCrypto, "KmerHosting/1.0.0")
            .apply { sessions.save(Session("token", "refresh", 9_999_999_999, "user", "aicha@agence.example")) }
        private var time = 0L
        private val view = ImageComposeScene(390, 844, Density(1f), CoroutineExceptionHandler { _, error -> broken += error }) {
            CompositionLocalProvider(LocalPlatform provides DeskPlatform(File("../../app/src/main")), LocalSettings provides Settings(prefs), LocalBars provides WindowBars(44.dp, 22.dp, 0.dp)) {
                KmerApp(kmer, nav, false, KhFonts(FontFamily.Default, FontFamily.Default))
            }
        }

        fun frames(count: Int, step: Long = 40) = repeat(count) {
            time += step * 1_000_000
            view.render(time).close()
            broken.firstOrNull()?.let { throw it }
        }

        fun open(route: Route, frames: Int) = try {
            nav.openIn(nav.tab, route)
            frames(frames)
        } catch (error: Throwable) {
            throw AssertionError("The app stops when it opens $route: ${error.message}", error)
        }

        fun picture(): ByteArray = view.render(time).encodeToData()!!.bytes

        override fun close() = view.close()
    }

    private fun walk(customer: Customer, path: List<Route>, frames: Int, pause: Long = 0) = Phone(if (customer == Customer.Offline) Customer.Busy else customer).use { phone ->
        phone.frames(20)
        phone.servers.customer = customer
        for (route in path) {
            phone.open(route, frames)
            if (pause > 0) {
                Thread.sleep(pause)
                phone.frames(3)
            }
            assertEquals(route, phone.nav.current)
        }
    }

    @Test fun fromEveryScreenToEveryOther() = walk(Customer.Busy, routes.flatMap { from -> routes.filter { it != from }.flatMap { to -> listOf(from, to) } }, 2)

    @Test fun everyScreenOfABusyCustomer() = walk(Customer.Busy, routes, 9, 60)
    @Test fun everyScreenOfANewCustomer() = walk(Customer.New, routes, 9, 60)
    @Test fun everyScreenWhenTheServersFail() = walk(Customer.Troubled, routes, 9, 60)
    @Test fun everyScreenWithUnreadableAnswers() = walk(Customer.Strange, routes, 9, 60)
    @Test fun everyScreenWithoutANetwork() = walk(Customer.Offline, routes, 9, 60)

    /** The way a customer goes: tabs, then back. */
    @Test fun billingFromTheAccountTabAndBack() = Phone(Customer.Busy).use { phone ->
        phone.frames(20)
        phone.nav.select(Tab.Account)
        phone.frames(10)
        phone.nav.open(BillingRoute.Overview)
        phone.frames(10)
        System.getenv("KH_WALK")?.let { File(it).writeBytes(phone.picture()) }
        phone.nav.back()
        phone.frames(10)
        assertEquals<Route>(AccountRoute.Overview, phone.nav.current)
        if (phone.kmer.store.state.value.data == null) fail("The customer was not read")
    }
}
