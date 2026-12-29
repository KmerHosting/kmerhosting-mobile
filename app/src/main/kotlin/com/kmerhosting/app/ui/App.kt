package com.kmerhosting.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.account.AccountGraph
import com.kmerhosting.app.ui.auth.AuthGate
import com.kmerhosting.app.ui.billing.BillingGraph
import com.kmerhosting.app.ui.common.CommonWindows
import com.kmerhosting.app.ui.components.ToastHost
import com.kmerhosting.app.ui.components.Toasts
import com.kmerhosting.app.ui.domains.DomainGraph
import com.kmerhosting.app.ui.email.EmailGraph
import com.kmerhosting.app.ui.home.HomeGraph
import com.kmerhosting.app.ui.hosting.HostingGraph
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.nav.AccountRoute
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.DomainRoute
import com.kmerhosting.app.ui.nav.EmailRoute
import com.kmerhosting.app.ui.nav.HomeRoute
import com.kmerhosting.app.ui.nav.HostingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Navigator
import com.kmerhosting.app.ui.nav.NotificationsRoute
import com.kmerhosting.app.ui.nav.Route
import com.kmerhosting.app.ui.nav.ServicesRoute
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.nav.VpsRoute
import com.kmerhosting.app.ui.notifications.LiveUpdates
import com.kmerhosting.app.ui.notifications.NotificationsGraph
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.services.ServicesGraph
import com.kmerhosting.app.ui.support.SupportGraph
import com.kmerhosting.app.ui.theme.KhFonts
import com.kmerhosting.app.ui.theme.KhTheme
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.app.ui.vps.VpsGraph
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.store.AccountState

val LocalKmer = staticCompositionLocalOf<Kmer> { error("No shared part") }
val LocalSettings = staticCompositionLocalOf<Settings> { error("No settings") }
val LocalToasts = staticCompositionLocalOf { Toasts() }

fun newNavigator() = Navigator(
    mapOf(Tab.Home to HomeRoute.Home, Tab.Services to ServicesRoute.List(), Tab.Support to SupportRoute.Tickets, Tab.Account to AccountRoute.Overview),
)

/** Account that is open, its services and their state: read by most screens. */
@Composable
fun accountState(): AccountState = LocalKmer.current.store.state.collectAsState().value

/** Colors, fonts and reading direction around any screen. */
@Composable
fun KhSurface(dark: Boolean, fonts: KhFonts, content: @Composable BoxScope.() -> Unit) = KhTheme(dark, fonts) {
    CompositionLocalProvider(LocalLayoutDirection provides if (I18n.language.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(kh.bg)) { content() }
    }
}

/** The whole app. The gate shows the opening, the sign-in and the lock; behind it are the four tabs. */
@Composable
fun KmerApp(kmer: Kmer, nav: Navigator, dark: Boolean, fonts: KhFonts) = KhSurface(dark, fonts) {
    val toasts = remember { Toasts() }
    CompositionLocalProvider(LocalKmer provides kmer, LocalNavigator provides nav, LocalToasts provides toasts) {
        AuthGate {
            LiveUpdates()
            val saved = rememberSaveableStateHolder()
            AnimatedContent(
                nav.current,
                transitionSpec = {
                    val side = if (nav.forward) 1 else -1
                    (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { side * it / 12 }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(220)) { -side * it / 24 })
                },
            ) { route -> saved.SaveableStateProvider(nameOf(route)) { Screen(route) } }
        }
        CommonWindows()
        val bars = LocalBars.current
        ToastHost(toasts, maxOf(bars.bottom + 80.dp, bars.keyboard + 16.dp))
    }
}

@Composable
private fun Screen(route: Route) = when (route) {
    is HomeRoute -> HomeGraph(route)
    is ServicesRoute -> ServicesGraph(route)
    is VpsRoute -> VpsGraph(route)
    is HostingRoute -> HostingGraph(route)
    is DomainRoute -> DomainGraph(route)
    is EmailRoute -> EmailGraph(route)
    is BillingRoute -> BillingGraph(route)
    is SupportRoute -> SupportGraph(route)
    is NotificationsRoute -> NotificationsGraph(route)
    is AccountRoute -> AccountGraph(route)
    else -> error("Unknown screen: $route")
}

/** Names a screen among all the others, also during a transition, when two are there. The area counts: several have an "Overview". */
private fun nameOf(route: Route): String = when (route) {
    is HomeRoute -> "home"
    is ServicesRoute -> "services"
    is VpsRoute -> "vps"
    is HostingRoute -> "hosting"
    is DomainRoute -> "domain"
    is EmailRoute -> "email"
    is BillingRoute -> "billing"
    is SupportRoute -> "support"
    is NotificationsRoute -> "notifications"
    is AccountRoute -> "account"
    else -> error("Unknown screen: $route")
} + "/$route"
