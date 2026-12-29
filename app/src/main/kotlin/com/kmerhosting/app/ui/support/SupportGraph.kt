package com.kmerhosting.app.ui.support

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.SupportRoute

/** Screens of this area. */
@Composable
fun SupportGraph(route: SupportRoute) = Page(top = { TopBar() }) { }
