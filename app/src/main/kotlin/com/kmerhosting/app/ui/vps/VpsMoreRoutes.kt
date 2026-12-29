package com.kmerhosting.app.ui.vps

import com.kmerhosting.app.ui.nav.VpsRoute

/** Screens opened from the page of a server. */
data class Usage(override val id: String) : VpsRoute
data class Access(override val id: String) : VpsRoute
data class Snapshots(override val id: String) : VpsRoute
data class Terminal(override val id: String) : VpsRoute
