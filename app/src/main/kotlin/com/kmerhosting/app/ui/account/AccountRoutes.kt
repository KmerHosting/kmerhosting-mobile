package com.kmerhosting.app.ui.account

import com.kmerhosting.app.ui.nav.AccountRoute

internal data object LanguageRoute : AccountRoute
internal data object DevicesRoute : AccountRoute
internal data object HelpRoute : AccountRoute
internal data object LicensesRoute : AccountRoute
internal data object DeletionRoute : AccountRoute

/** [confirmedTo]: address that received the confirmation, null when no email could be sent. */
internal data class DeletedRoute(val confirmedTo: String?) : AccountRoute
