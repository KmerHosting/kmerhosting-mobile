package com.kmerhosting.app.ui.billing

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.BillingRoute

/** Screens of this area. */
@Composable
fun BillingGraph(route: BillingRoute) = Page(top = { TopBar() }) { }
