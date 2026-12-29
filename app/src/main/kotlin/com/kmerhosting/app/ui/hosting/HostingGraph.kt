package com.kmerhosting.app.ui.hosting

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.BillingRoute
import com.kmerhosting.app.ui.nav.HostingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.UnlockResult
import com.kmerhosting.shared.account.Permission
import com.kmerhosting.shared.hosting.HostingApi
import com.kmerhosting.shared.hosting.HostingUsage
import com.kmerhosting.shared.hosting.InvoiceCount
import com.kmerhosting.shared.hosting.PanelSignIn
import com.kmerhosting.shared.hosting.Phase
import com.kmerhosting.shared.hosting.ServiceDetails
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Address, username and password of the control panel. */
data class PanelSignInRoute(override val id: String) : HostingRoute

private const val USAGE_AGE = 5 * 60_000L
private const val PASSWORD_SHOWN = 60_000L

/** Shared and reseller hosting. */
@Composable
fun HostingGraph(route: HostingRoute) {
    val source = rememberService(route.id)
    val problem = source.problem
    when {
        problem != null -> ServiceProblem(problem)
        route is PanelSignInRoute -> PanelSignInPage(source)
        else -> HostingPage(source)
    }
}

@Composable
private fun rememberHostingApi(): HostingApi {
    val kmer = LocalKmer.current
    return remember(kmer) { HostingApi(kmer.backend, kmer.cache, kmer.clock) }
}

@Composable
private fun HostingPage(source: ServiceSource) {
    val kmer = LocalKmer.current
    val api = rememberHostingApi()
    val platform = LocalPlatform.current
    val nav = LocalNavigator.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val account = accountState()
    val now = rememberNow()
    val online = platform.isOnline()
    val shown by rememberUpdatedState(platform.inForeground())
    val service = source.details
    val uuid = service?.uuid
    val billing = account.may(Permission.ViewBilling)

    var usage by remember(uuid) { mutableStateOf<HostingUsage?>(uuid?.let(api::savedUsage)) }
    var usageFailed by remember(uuid) { mutableStateOf(false) }
    var invoices by remember(uuid) { mutableStateOf<InvoiceCount?>(null) }
    var opening by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var offlineAsked by remember { mutableStateOf(false) }

    suspend fun readUsage() {
        if (uuid == null) return
        usageFailed = false
        usageFailed = !kmer.quietly { usage = api.usage(uuid) }
    }

    LaunchedEffect(uuid, service?.phase, online, shown) {
        val age = usage?.let { kmer.clock.now() - it.at }
        if (service?.phase == Phase.Running && shown && (age == null || age > USAGE_AGE)) readUsage()
    }
    LaunchedEffect(uuid, service?.phase, billing, online) {
        if (uuid != null && service.phase == Phase.Ended && billing && invoices == null) kmer.quietly { invoices = api.invoices(uuid) }
    }

    val failure = panelText("Unable to open cPanel.", service?.panel)
    // "Try again" belongs to this page: the message leaves with it.
    DisposableEffect(failure) { onDispose { if (toasts.current?.text == failure) toasts.hide() } }

    fun open() {
        if (opening || uuid == null) return
        if (!platform.online()) {
            offlineAsked = true
            return
        }
        opening = true
        scope.launch {
            try {
                val access = api.openPanel(uuid)
                // Somebody who left the app meanwhile asks again: the address works once and briefly.
                if (shown) platform.openPage(access.url)
                if (access.reactivated) source.reload()
            } catch (error: ApiError) {
                kmer.follow(error)
                if (error.forbidden) toasts.show(Mood.Error, t("Your account is not allowed to open this page."))
                else toasts.show(Mood.Error, failure, t("Try again")) { open() }
            } finally {
                opening = false
            }
        }
    }

    HostingScreen(
        HostingView(
            service,
            usage?.let { UsageState.Known(it) } ?: if (usageFailed) UsageState.Failed else UsageState.Loading,
            now, opening, account.may(Permission.AccessServices), billing, invoices,
            offlineSince = if (online) null else account.data?.savedAt,
        ),
        HostingActions(
            open = ::open,
            signIn = { service?.let { nav.open(PanelSignInRoute(it.id)) } },
            billing = { nav.open(BillingRoute.Renewals) },
            documents = { nav.open(BillingRoute.Documents) },
            support = { nav.open(SupportRoute.New(service?.id)) },
            retryUsage = { scope.launch { readUsage() } },
        ),
        refreshing,
        onRefresh = {
            if (!refreshing) scope.launch {
                refreshing = true
                coroutineScope {
                    launch { kmer.store.refresh() }
                    launch { source.reload() }
                    if (service?.phase == Phase.Running) launch {
                        readUsage()
                        if (usageFailed && usage != null) toasts.show(Mood.Error, t("Usage is unavailable for the moment."))
                    }
                }
                refreshing = false
            }
        },
    ) { if (offlineAsked) OfflineModal({ offlineAsked = false }) { offlineAsked = false; open() } }
}

@Composable
private fun PanelSignInPage(source: ServiceSource) {
    val kmer = LocalKmer.current
    val api = rememberHostingApi()
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(platform.inForeground())
    val service: ServiceDetails? = source.details
    val uuid = service?.uuid

    var details by remember(uuid) { mutableStateOf<PanelSignIn?>(null) }
    var failed by remember(uuid) { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    // Lives as long as the page is on the screen, one minute at most.
    var password by remember(uuid) { mutableStateOf<String?>(null) }
    var revealing by remember { mutableStateOf(false) }

    LaunchedEffect(uuid, round) {
        if (uuid == null || details != null) return@LaunchedEffect
        failed = false
        failed = !kmer.quietly { details = api.signIn(uuid) }
    }
    LaunchedEffect(password) {
        if (password != null) {
            delay(PASSWORD_SHOWN)
            password = null
        }
    }
    LaunchedEffect(shown) { if (!shown) password = null }

    fun reveal() {
        if (uuid == null || revealing) return
        if (!platform.online()) {
            toasts.show(Mood.Error, t("This action needs a connection. Nothing was sent."))
            return
        }
        revealing = true
        scope.launch {
            try {
                val text = api.password(uuid)
                if (shown) password = text
            } catch (error: ApiError) {
                kmer.follow(error)
                toasts.show(Mood.Error, t("The panel password is not available. Open the panel to sign in without it."))
            } finally {
                revealing = false
            }
        }
    }

    if (password != null) platform.NoCapture()
    PanelSignInScreen(
        PanelSignInView(details, failed, password, revealing),
        onCopy = {
            platform.copy(it)
            toasts.show(Mood.Ok, t("Copied."))
        },
        onCopyPassword = {
            password?.let { platform.copy(it, secret = true) }
            toasts.show(Mood.Ok, t("Copied."))
        },
        onReveal = {
            // A phone without any lock has nothing to ask.
            if (platform.unlockAvailable()) platform.unlock(t("Sign-in details"), service?.name.orEmpty()) { if (it == UnlockResult.Unlocked) reveal() }
            else reveal()
        },
        onHide = { password = null },
        onRetry = { round++ },
    )
}
