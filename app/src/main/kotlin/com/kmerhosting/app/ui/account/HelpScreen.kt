package com.kmerhosting.app.ui.account

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Chevron
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.Value
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Navigator
import com.kmerhosting.app.ui.nav.SupportRoute
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.Config

private const val DOCS_URL = "${Config.SITE_URL}/docs"

@Composable
fun HelpScreen(version: String, onSupport: () -> Unit = {}, onPage: (String) -> Unit = {}, onLicenses: () -> Unit = {}, onDelete: () -> Unit = {}) =
    Page(top = { TopBar(t("Help and legal")) }, tab = Tab.Account) {
        Rows(
            { Item(t("Contact support"), icon = Carbon.Chat, onClick = onSupport) { Chevron() } },
            { Outside(t("Documentation"), icon = Carbon.Document) { onPage(DOCS_URL) } },
        )
        Rows(
            { Outside(t("Terms")) { onPage(Config.TERMS_URL) } },
            { Outside(t("Privacy Policy")) { onPage(Config.PRIVACY_URL) } },
            { Item(t("Open source licenses"), onClick = onLicenses) { Chevron() } },
        )
        Rows({ Item(t("Version")) { Value(version) } })
        Rows({ Item(t("Delete my account"), icon = Carbon.TrashCan, onClick = onDelete) { Chevron() } })
    }

/** Row that opens a page in the browser. */
@Composable
private fun Outside(title: String, detail: String? = null, icon: ImageVector? = null, onClick: () -> Unit) =
    Item(title, detail, icon, onClick = onClick) { Icon(Carbon.Launch, 18.dp) }

@Composable
internal fun HelpPage() {
    val nav = LocalNavigator.current
    val platform = LocalPlatform.current
    HelpScreen(platform.version, { nav.contactSupport() }, platform::openPage, { nav.open(LicensesRoute) }, { nav.open(DeletionRoute) })
}

internal fun Navigator.contactSupport() = openIn(Tab.Support, SupportRoute.New())

private class Work(val name: String, val license: String, val url: String)

private const val APACHE = "Apache License 2.0"
private const val OFL = "SIL Open Font License 1.1"
private val works = listOf(
    Work("KmerHosting", "AGPL-3.0", "https://github.com/KmerHosting/kmerhosting-mobile"),
    Work("Android Jetpack, Compose", APACHE, "https://github.com/androidx/androidx"),
    Work("Carbon", APACHE, "https://github.com/carbon-design-system/carbon"),
    Work("flag-icons", "MIT License", "https://github.com/lipis/flag-icons"),
    Work("Google Sans Flex", OFL, "https://github.com/googlefonts/googlesans-flex"),
    Work("Kotlin", APACHE, "https://github.com/JetBrains/kotlin"),
    Work("kotlinx.coroutines", APACHE, "https://github.com/Kotlin/kotlinx.coroutines"),
    Work("kotlinx.serialization", APACHE, "https://github.com/Kotlin/kotlinx.serialization"),
    Work("Ktor", APACHE, "https://github.com/ktorio/ktor"),
    Work("OkHttp", APACHE, "https://github.com/square/okhttp"),
    Work("Roboto Mono", OFL, "https://github.com/googlefonts/robotomono"),
)

/** Names of works and licenses: the same in every language. */
@Composable
fun LicensesScreen() {
    val platform = LocalPlatform.current
    Page(top = { TopBar(t("Open source licenses")) }, tab = Tab.Account) {
        Rows(works) { work -> Outside(work.name, work.license) { platform.openPage(work.url) } }
    }
}
