package com.kmerhosting.app.ui.hosting

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.hosting.Phase
import com.kmerhosting.shared.hosting.ServiceDetails
import com.kmerhosting.shared.hosting.ServiceRecord
import com.kmerhosting.shared.hosting.ServiceRecords
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SETUP_CHECK = 15_000L
private const val SETUP_CHECKS = 40

/** One service of the account, from the list and from its record. */
class ServiceSource(
    /** Null while nothing is known yet. */
    val details: ServiceDetails?,
    /** Not in the account, or the account could not be read. */
    val problem: Problem?,
    val reload: suspend () -> Unit,
) {
    enum class Problem { NotFound, Unreachable }
}

/** Shows what the phone knows, reads it again, and follows a service that is being prepared for ten minutes. */
@Composable
fun rememberService(id: String): ServiceSource {
    val kmer = LocalKmer.current
    val account = accountState()
    val online = LocalPlatform.current.isOnline()
    val shown = LocalPlatform.current.inForeground()
    val source = remember(kmer) { ServiceRecords(kmer.backend, kmer.cache) }
    var records by remember(id, account.open?.id) { mutableStateOf(source.saved()) }
    var asked by remember(id, account.open?.id) { mutableStateOf(false) }
    var listed by remember(id, account.open?.id) { mutableStateOf(false) }

    val service = account.data?.service(id)
    val record: ServiceRecord? = records.firstOrNull { it.id == service?.uuid }
    val details = if (service == null || (record == null && !asked)) null else ServiceDetails(service, record)

    val reload: suspend () -> Unit = {
        kmer.quietly { records = source.load() }
        asked = true
    }
    LaunchedEffect(id, account.open?.id, online) { reload() }
    LaunchedEffect(id, account.open?.id, service == null) {
        if (service == null) kmer.store.refresh()
        listed = true
    }
    val preparing = details?.phase == Phase.Preparing
    LaunchedEffect(preparing, shown) {
        if (preparing && shown) repeat(SETUP_CHECKS) {
            delay(SETUP_CHECK)
            reload()
        }
    }
    // The lists of the other screens learn about the end of the setup too.
    var wasPreparing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(details?.phase) {
        if (wasPreparing && details != null && !preparing) kmer.store.refresh()
        wasPreparing = preparing
    }

    val problem = when {
        service != null || !listed || account.loading -> null
        account.data != null -> ServiceSource.Problem.NotFound
        else -> ServiceSource.Problem.Unreachable
    }
    return ServiceSource(details, problem, reload)
}

/** Runs a read whose failure changes nothing on the page. True when it worked. */
suspend fun Kmer.quietly(read: suspend () -> Unit): Boolean = try {
    read()
    true
} catch (error: ApiError) {
    follow(error)
    false
}

/** The rights of the person changed on somebody else's account: the shared state must know at once. */
suspend fun Kmer.follow(error: ApiError) {
    if (error.code == "member_permission_required" || error.code == "member_access_ended") store.refresh()
}

/** Page shown instead of a service that cannot be shown. */
@Composable
fun ServiceProblem(problem: ServiceSource.Problem) {
    val nav = LocalNavigator.current
    val store = LocalKmer.current.store
    val scope = rememberCoroutineScope()
    Page({ TopBar() }, Tab.Services) {
        if (problem == ServiceSource.Problem.NotFound) Empty(Carbon.Search, t("Service not found"), t("It was removed, or it belongs to another account."), Modifier.weight(1f), t("Back to services")) { nav.openIn(Tab.Services) }
        else Empty(Carbon.WarningAlt, t("Unable to load your services"), t("The service did not answer. Your servers are not affected."), Modifier.weight(1f), t("Try again"), Kind.Primary) { scope.launch { store.refresh() } }
    }
}

/** Time of the phone, renewed often enough for "5 min ago". */
@Composable
fun rememberNow(): Long {
    val clock = LocalKmer.current.clock
    var now by remember { mutableStateOf(clock.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = clock.now()
        }
    }
    return now
}
