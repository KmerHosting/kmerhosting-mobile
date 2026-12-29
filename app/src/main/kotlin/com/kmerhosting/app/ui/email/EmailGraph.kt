package com.kmerhosting.app.ui.email

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.EmailRoute

/** Screens of this area. */
@Composable
fun EmailGraph(route: EmailRoute) = Page(top = { TopBar() }) { }
