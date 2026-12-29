package com.kmerhosting.app.ui.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import com.kmerhosting.app.ui.Incoming
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Navigator
import com.kmerhosting.app.ui.nav.NotificationsRoute
import com.kmerhosting.app.ui.nav.ServicesRoute
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.notifications.AlertCheck
import com.kmerhosting.shared.notifications.AlertTarget
import com.kmerhosting.shared.notifications.NotificationsApi
import com.kmerhosting.shared.notifications.RealtimeClient
import com.kmerhosting.shared.notifications.notifications
import com.kmerhosting.shared.support.support
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * To put once behind the sign-in. While the app is on the screen, shows what KmerHosting announces, reads the data again, and opens the screen of a notification that was touched.
 */
@Composable
fun LiveUpdates() {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val user = kmer.sessions.session?.userId ?: return
    val platform = LocalPlatform.current
    val shown = platform.inForeground()
    LaunchedEffect(kmer, user, shown) {
        if (!shown) return@LaunchedEffect
        val news = Channel<Unit>(Channel.CONFLATED)
        launch {
            for (one in news) {
                // Several events often come together: one reading is enough.
                delay(400)
                kmer.notifications.follow(user)
                launch { kmer.store.refresh() }
                launch { kmer.notifications.refresh(keepOlder = true) }
                launch { kmer.support.changed() }
            }
        }
        val check = AlertCheck(NotificationsApi(kmer.backend), kmer.prefs, user)
        RealtimeClient(kmer.http, kmer.sessions).listen { signal ->
            (signal as? RealtimeClient.Signal.New)?.event?.let { event ->
                val alert = check.announced(event, I18n.translator, I18n.formats ?: return@let, kmer.store.state.value.data?.summary?.services.orEmpty())
                // The conversation on the screen shows the reply by itself.
                val open = nav.current as? SupportRoute.Ticket
                if (alert != null && (open == null || alert.target != AlertTarget.Ticket(open.id))) platform.showAlert(alert)
            }
            news.trySend(Unit)
        }
    }
    val scope = rememberCoroutineScope()
    val link = Incoming.link
    LaunchedEffect(link) {
        val target = link?.let(AlertTarget::ofLink) ?: return@LaunchedEffect
        Incoming.link = null
        // Alerts are about the person's own account.
        if (kmer.store.state.value.open != null) {
            kmer.store.openAccount(null)
            scope.launch { kmer.store.refresh() }
        }
        nav.openTarget(target)
    }
}

/** Opens the screen in its own tab, so Back returns where the customer expects. */
fun Navigator.openTarget(target: AlertTarget) = when (target) {
    is AlertTarget.Ticket -> openIn(Tab.Support, SupportRoute.Ticket(target.id))
    AlertTarget.Tickets -> openIn(Tab.Support)
    AlertTarget.Billing -> openIn(Tab.Account, BillingRoute.Overview)
    AlertTarget.Renewals -> openIn(Tab.Account, BillingRoute.Overview, BillingRoute.Renewals)
    AlertTarget.Documents -> openIn(Tab.Account, BillingRoute.Overview, BillingRoute.Documents)
    is AlertTarget.Services -> if (target.filter == null) openIn(Tab.Services) else openIn(Tab.Services, ServicesRoute.List(target.filter))
    AlertTarget.Notifications -> openIn(Tab.Home, NotificationsRoute.List)
}
