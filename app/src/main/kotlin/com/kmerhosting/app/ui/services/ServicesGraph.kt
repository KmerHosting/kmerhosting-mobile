package com.kmerhosting.app.ui.services

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.ServicesRoute

/** Screens of this area. */
@Composable
fun ServicesGraph(route: ServicesRoute) = Page(top = { TopBar() }) { }
