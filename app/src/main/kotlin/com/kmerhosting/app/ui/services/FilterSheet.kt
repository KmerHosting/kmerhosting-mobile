package com.kmerhosting.app.ui.services

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.ButtonPair
import com.kmerhosting.app.ui.components.CheckMark
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.RadioMark
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.services.ServiceFilter
import com.kmerhosting.shared.services.ServiceSort

/** Order and states of the list. Nothing changes behind until the last button, which says how many services remain. */
@Composable
fun BoxScope.FilterSheet(filter: ServiceFilter, count: (ServiceFilter) -> Int, onClose: () -> Unit, onApply: (ServiceFilter) -> Unit) = Sheet(t("Sort and filter"), onClose) {
    var draft by remember { mutableStateOf(filter) }
    Small(t("Sort by"), Modifier.padding(top = 4.dp, bottom = 2.dp))
    SheetRows(ServiceSort.entries) { sort ->
        val on = draft.sort == sort
        Choice(t(sort.label), Role.RadioButton, { draft = draft.copy(sort = sort) }) { Box(Modifier.semantics { selected = on }) { RadioMark(on) } }
    }
    Small(t("Status"), Modifier.padding(top = 16.dp, bottom = 2.dp))
    SheetRows(StatusGroup.entries) { group ->
        val on = group in draft.groups
        Choice(t(group.label), Role.Checkbox, { draft = draft.copy(groups = if (on) draft.groups - group else draft.groups + group) }) {
            Box(Modifier.semantics { toggleableState = ToggleableState(on) }) { CheckMark(on) }
        }
    }
    ButtonPair(Modifier.padding(top = 16.dp)) {
        KhButton(t("Reset"), Modifier.weight(1f), Kind.Outline) { draft = draft.copy(sort = ServiceSort.NextDate, groups = ServiceFilter.usual) }
        KhButton(tn(count(draft), "Show 1 service", "Show {0} services"), Modifier.weight(1f)) { onApply(draft) }
    }
}

@Composable
private fun Choice(label: String, role: Role, onClick: () -> Unit, mark: @Composable () -> Unit) =
    Item(label, titleWeight = 400, inset = 0.dp, minHeight = 56.dp, role = role, onClick = onClick) { mark() }

private val ServiceSort.label: String
    get() = when (this) {
        ServiceSort.NextDate -> "Next date"
        ServiceSort.Name -> "Name"
        ServiceSort.Type -> "Type"
    }

private val StatusGroup.label: String
    get() = when (this) {
        StatusGroup.Active -> "Active or running"
        StatusGroup.Attention -> "Needs attention"
        StatusGroup.Stopped -> "Stopped"
        StatusGroup.Ended -> "Ended"
    }
