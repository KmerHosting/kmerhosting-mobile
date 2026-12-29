package com.kmerhosting.app.ui.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chips
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.SearchField
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.TabTitle
import com.kmerhosting.app.ui.home.NoServices
import com.kmerhosting.app.ui.home.SkeletonRows
import com.kmerhosting.app.ui.home.bodyPadding
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.services.ServiceFilter
import com.kmerhosting.shared.services.ServiceLine
import com.kmerhosting.shared.services.ServiceType

sealed interface ServicesView {
    data object Loading : ServicesView
    data object Failed : ServicesView

    /** The account has no service at all. */
    data object None : ServicesView

    /** [lines]: what the filter leaves, in order. */
    data class Found(val lines: List<ServiceLine>) : ServicesView
}

class ServicesActions(
    val refresh: () -> Unit = {},
    val change: (ServiceFilter) -> Unit = {},
    /** Opens "Sort and filter". */
    val sort: () -> Unit = {},
    val open: (Service) -> Unit = {},
)

@Composable
fun ServicesScreen(
    view: ServicesView, filter: ServiceFilter = ServiceFilter(), actions: ServicesActions = ServicesActions(), refreshing: Boolean = false,
    /** Workbench only: the search has the cursor. */
    focused: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(
    top = {
        TabTitle(t("Services")) {
            if (view is ServicesView.Found || view == ServicesView.Loading) IconButton(Carbon.Filter, t("Sort and filter"), enabled = view is ServicesView.Found, onClick = actions.sort)
        }
    },
    tab = Tab.Services,
    padding = bodyPadding(view != ServicesView.Loading && (view as? ServicesView.Found)?.lines.isNullOrEmpty()),
    onRefresh = actions.refresh, refreshing = refreshing, over = over,
) {
    when (view) {
        ServicesView.Loading -> ServicesSkeleton()
        ServicesView.Failed -> Empty(
            Carbon.WarningAlt, t("Unable to load your services"), t("The service did not answer. Your servers are not affected."),
            Modifier.weight(1f), t("Try again"), Kind.Primary, actions.refresh,
        )
        ServicesView.None -> NoServices(Modifier.weight(1f), actions.refresh)
        is ServicesView.Found -> {
            SearchField(filter.query, t("Search a service"), focused = focused) { actions.change(filter.copy(query = it)) }
            // While the customer types, the results take the place of the filters.
            val bars = LocalBars.current
            if (bars.keyboard <= bars.bottom) TypeChips(filter.type) { actions.change(filter.copy(type = it)) }
            when {
                view.lines.isNotEmpty() -> ServiceList(view.lines, actions.open)
                filter.query.isNotBlank() -> Empty(
                    Carbon.Search, t("No service matches"), t("Check the spelling or clear your search."),
                    Modifier.weight(1f), t("Clear search"), onClick = { actions.change(filter.copy(query = "")) },
                )
                else -> Empty(
                    Carbon.Search, t("No service matches"), t("Try other filters."),
                    Modifier.weight(1f), t("Clear filters"), onClick = { actions.change(filter.copy(type = ServiceType.All, groups = StatusGroup.entries.toSet())) },
                )
            }
        }
    }
}

@Composable
fun TypeChips(selected: ServiceType, onSelect: (ServiceType) -> Unit) = Chips(ServiceType.entries.map { t(it.label) }, selected.ordinal) { onSelect(ServiceType.entries[it]) }

private val ServiceType.label: String
    get() = when (this) {
        ServiceType.All -> "All"
        ServiceType.Vps -> "VPS"
        ServiceType.Hosting -> "Hosting"
        ServiceType.Domains -> "Domains"
        ServiceType.Email -> "Email"
    }

@Composable
fun ServiceList(lines: List<ServiceLine>, onOpen: (Service) -> Unit) = Rows(lines) { line ->
    ServiceRow(line.service, line.state, listDetail(line), if (serviceRoute(line.service) != null) ({ onOpen(line.service) }) else null)
}

@Composable
private fun ServicesSkeleton() {
    Skeleton(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(52, 58, 88, 92).forEach { Skeleton(Modifier.size(it.dp, 36.dp), RoundedCornerShape(18.dp)) }
    }
    SkeletonRows(listOf(.52f to .58f, .44f to .52f, .62f to .60f, .64f to .48f, .60f to .50f, .60f to .46f))
}
