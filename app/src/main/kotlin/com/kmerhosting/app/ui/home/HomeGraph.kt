package com.kmerhosting.app.ui.home

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.HomeRoute

/** Screens of this area. */
@Composable
fun HomeGraph(route: HomeRoute) = Page(top = { TopBar() }) { }
