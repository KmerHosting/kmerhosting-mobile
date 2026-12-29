package com.kmerhosting.app.ui.vps

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.VpsRoute

/** Screens of this area. */
@Composable
fun VpsGraph(route: VpsRoute) = Page(top = { TopBar() }) { }
