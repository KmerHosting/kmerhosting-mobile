package com.kmerhosting.app.ui.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.home.rememberRefresh
import com.kmerhosting.app.ui.i18n.formats
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.ServicesRoute
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.services.ServiceFilter
import com.kmerhosting.shared.services.ServiceSort
import com.kmerhosting.shared.services.ServiceType
import com.kmerhosting.shared.services.select
import com.kmerhosting.shared.services.serviceLines

/** Screens of this area. */
@Composable
fun ServicesGraph(route: ServicesRoute) = when (route) {
    is ServicesRoute.List -> ServicesTab(route.filter)
}

private val filterSaver = listSaver<ServiceFilter, String>(
    { listOf(it.type.name, it.query, it.sort.name) + it.groups.map(StatusGroup::name) },
    { saved -> ServiceFilter(ServiceType.valueOf(saved[0]), saved[1], ServiceSort.valueOf(saved[2]), saved.drop(3).map(StatusGroup::valueOf).toSet()) },
)

/** [type]: chip already chosen, when another screen or a notification asks for it. */
@Composable
private fun ServicesTab(type: String?) {
    val kmer = LocalKmer.current
    val nav = LocalNavigator.current
    val state = accountState()
    val refresh = rememberRefresh()
    var filter by rememberSaveable(state.open?.id, type, stateSaver = filterSaver) { mutableStateOf(ServiceFilter(ServiceType.of(type))) }
    var sorting by remember { mutableStateOf(false) }

    val lines = state.data?.let { serviceLines(it, kmer.clock.now(), formats::millis) }
    val view = when {
        lines == null -> if (state.error != null && !state.loading) ServicesView.Failed else ServicesView.Loading
        lines.isEmpty() -> if (refresh.byHand) ServicesView.Loading else ServicesView.None
        else -> ServicesView.Found(lines.select(filter))
    }
    ServicesScreen(view, filter, ServicesActions(refresh.ask, { filter = it }, { sorting = true }, { service -> serviceRoute(service)?.let(nav::open) }), refresh.byHand) {
        if (sorting && lines != null) FilterSheet(filter, { lines.select(it).size }, { sorting = false }) {
            filter = it
            sorting = false
        }
    }
}
