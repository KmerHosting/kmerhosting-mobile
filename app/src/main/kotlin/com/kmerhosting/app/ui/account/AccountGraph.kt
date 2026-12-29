package com.kmerhosting.app.ui.account

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.AccountRoute

/** Screens of this area. */
@Composable
fun AccountGraph(route: AccountRoute) = Page(top = { TopBar() }) { }
