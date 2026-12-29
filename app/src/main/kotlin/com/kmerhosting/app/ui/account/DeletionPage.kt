package com.kmerhosting.app.ui.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalSettings
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.nav.DomainRoute
import com.kmerhosting.app.ui.nav.EmailRoute
import com.kmerhosting.app.ui.nav.HostingRoute
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Navigator
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.nav.ServicesRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.nav.VpsRoute
import com.kmerhosting.shared.account.AlertChoices
import com.kmerhosting.shared.account.DeletionApi
import com.kmerhosting.shared.account.DeletionResult
import com.kmerhosting.shared.account.DeletionStatus
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.store.AccountData
import kotlinx.coroutines.launch

@Composable
internal fun DeletionPage() {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val focus = LocalFocusManager.current
    val gate = rememberGate()
    val state = accountState()
    val api = remember(kmer) { DeletionApi(kmer.backend) }
    var status by remember { mutableStateOf<DeletionStatus?>(null) }
    var trouble by remember { mutableStateOf<DeletionTrouble?>(null) }
    var round by remember { mutableStateOf(0) }
    var word by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(round) {
        try {
            val read = api.status()
            status = read
            if (!read.eligible && !read.tooNew && read.services.isEmpty()) trouble = DeletionTrouble.Refused
        } catch (_: ApiError) {
            trouble = DeletionTrouble.Unknown
        }
    }

    fun delete() = gate.run {
        busy = true
        focus.clearFocus()
        val session = kmer.sessions.session
        // Goes on without this screen: the account must not be deleted on the server and still open here.
        background.launch {
            try {
                when (val done = api.delete()) {
                    is DeletionResult.Done -> {
                        session?.let { AlertChoices(kmer.prefs, it.userId).forget() }
                        kmer.store.clear()
                        nav.openIn(Tab.Account, DeletedRoute(session?.email?.takeIf { done.emailSent }))
                    }
                    DeletionResult.Waiting -> {
                        status = api.status()
                        word = null
                    }
                }
            } catch (error: ApiError) {
                word = null
                trouble = if (error.offline) DeletionTrouble.NoAnswer else DeletionTrouble.Refused
                // The page then says which service, or which day.
                if (error.code == "active_services" || error.code == "account_too_new") {
                    trouble = null
                    round++
                }
            } finally {
                busy = false
            }
        }
    }

    fun cancel() = gate.run {
        busy = true
        background.launch {
            try {
                api.cancel()
                status = api.status()
            } catch (error: ApiError) {
                trouble = if (error.offline) DeletionTrouble.NoAnswer else DeletionTrouble.Refused
            } finally {
                busy = false
            }
        }
    }

    val known = state.data?.summary?.credit?.balanceMicros?.takeIf { state.open == null } ?: 0
    DeletionScreen(
        DeletionView(
            status?.creditMicros ?: known, status?.services.orEmpty(), status?.takeIf { it.tooNew }?.wait(), trouble,
            canContinue = status?.let { it.eligible || (it.tooNew && it.exists) } == true, busy = busy,
        ),
        onContinue = { trouble = null; word = "" },
        onService = { nav.openService(it, state.data.takeIf { state.open == null }) },
        onCancel = { trouble = null; cancel() },
        onRetry = { trouble = null; round++ },
        onSupport = { nav.contactSupport() },
    ) {
        word?.let { typed -> DeletionSheet(typed, busy, { word = it }, ::delete, { word = null }, wait = status?.takeIf { it.tooNew }?.wait()) }
        OfflineWindow(gate)
    }
}

@Composable
private fun DeletionStatus.wait() = DeletionWait(minimumAgeDays, formats.millis(createdAt), formats.millis(scheduledFor ?: eligibleAt), asked = scheduledFor != null)

/** Opens the service that prevents the deletion; the list of services when the app does not know it. */
private fun Navigator.openService(blocker: DeletionStatus.Blocker, data: AccountData?) {
    val service = data?.service(blocker.id) ?: data?.summary?.services?.firstOrNull { it.kind == blocker.kind && it.title.equals(blocker.title, true) }
    when (service?.kind) {
        Service.Kind.Lxc, Service.Kind.Kvm -> open(VpsRoute.Overview(service.id))
        Service.Kind.Hosting, Service.Kind.Reseller -> open(HostingRoute.Overview(service.id))
        Service.Kind.Domain -> open(DomainRoute.Overview(service.id))
        Service.Kind.Email -> open(EmailRoute.Overview(service.id))
        else -> openIn(Tab.Services, ServicesRoute.List())
    }
}

@Composable
internal fun DeletedPage(route: DeletedRoute) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val close = { leave(kmer, settings, nav) }
    OnBack(action = close)
    DeletedScreen(route.confirmedTo, close)
}
