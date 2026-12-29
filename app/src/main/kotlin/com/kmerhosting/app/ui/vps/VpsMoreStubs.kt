package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.nav.VpsRoute

// Temporary: replaced by the files of the second half of this area, then deleted.
data class Usage(override val id: String) : VpsRoute
data class Access(override val id: String) : VpsRoute
data class Snapshots(override val id: String) : VpsRoute
data class Terminal(override val id: String) : VpsRoute

@Composable
fun VpsMoreGraph(route: VpsRoute) = Page(top = { TopBar() }) { }

/** Sheet "Change root password", above the page of the server. */
@Composable
fun BoxScope.RootPasswordSheet(id: String, onClose: () -> Unit) = Unit
