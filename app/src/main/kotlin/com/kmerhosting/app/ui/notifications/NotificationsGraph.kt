package com.kmerhosting.app.ui.notifications

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.NotificationsRoute

/** Screens of this area. */
@Composable
fun NotificationsGraph(route: NotificationsRoute) = Page(top = { TopBar() }) { }
