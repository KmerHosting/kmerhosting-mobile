package com.kmerhosting.app.ui.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.common.MessagePadding
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.billing.Movement

/** Around a list that scrolls by itself: the page gives no margin, the list has its own. */
internal val NoPadding = PaddingValues(0.dp)

/** One row of a panel in a long list: only the first and the last ones are rounded. */
@Composable
internal fun PanelRow(first: Boolean, last: Boolean, row: @Composable () -> Unit) {
    val top = if (first) 16.dp else 0.dp
    val bottom = if (last) 16.dp else 0.dp
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(kh.l1)) {
        row()
        if (!first) Line(Modifier.padding(horizontal = 16.dp))
    }
}

internal fun movementText(movement: Movement): String = when (movement) {
    is Movement.Renewal -> t("Renewal, {0}", movement.name)
    is Movement.Refund -> t("Refund, {0}", movement.name)
    Movement.CreditAdded -> t("Credit added")
    is Movement.Other -> t(movement.text)
}

/** [account]: the person or company whose account is open. */
@Composable
fun PrivateBillingScreen(account: String) = Page({ TopBar(t("Billing")) }, Tab.Account, MessagePadding) {
    Empty(Carbon.Locked, t("Billing is private"), t("Your role on {0} does not include billing. Ask the owner for more access.", account), Modifier.weight(1f))
}
