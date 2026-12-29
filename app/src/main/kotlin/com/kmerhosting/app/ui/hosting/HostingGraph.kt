package com.kmerhosting.app.ui.hosting

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.HostingRoute

/** Screens of this area. */
@Composable
fun HostingGraph(route: HostingRoute) = Page(top = { TopBar() }) { }
