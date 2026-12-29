package com.kmerhosting.app.ui.account

import androidx.compose.runtime.Composable
import com.kmerhosting.app.ui.nav.AccountRoute

/** Screens of this area. */
@Composable
fun AccountGraph(route: AccountRoute) = when (route) {
    AccountRoute.Profile -> ProfilePage()
    AccountRoute.Preferences -> PreferencesPage()
    LanguageRoute -> LanguagePage()
    DevicesRoute -> DevicesPage()
    HelpRoute -> HelpPage()
    LicensesRoute -> LicensesScreen()
    DeletionRoute -> DeletionPage()
    is DeletedRoute -> DeletedPage(route)
    else -> AccountPage()
}
