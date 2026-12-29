package com.kmerhosting.app.ui.domains

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.DomainRoute

/** Screens of this area. */
@Composable
fun DomainGraph(route: DomainRoute) = Page(top = { TopBar() }) { }
