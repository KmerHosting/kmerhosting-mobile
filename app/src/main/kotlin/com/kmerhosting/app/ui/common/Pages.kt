package com.kmerhosting.app.ui.common

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.MessagePage
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.nav.Tab

/** `padding` of a [Page] whose body is one centered message: without the margin under a list, the message sits where it was drawn. */
val MessagePadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp)

/** "Something went wrong", in the body of a [Page] that keeps its own title. Give this page [MessagePadding]. */
@Composable
fun ColumnScope.ErrorBody(onRetry: () -> Unit) = Empty(
    Carbon.WarningAlt, t("Something went wrong"), t("The page could not be displayed. Try again in a moment."),
    Modifier.weight(1f), t("Try again"), Kind.Primary, onRetry,
)

/** The whole screen failed, and there is nothing older to show. */
@Composable
fun ErrorPage(tab: Tab, title: String = "", onRetry: () -> Unit) = Page({ TopBar(title) }, tab, MessagePadding) { ErrorBody(onRetry) }

/** The service is not in the account any more: an old notification, or a link of another account. */
@Composable
fun NotFoundPage(tab: Tab = Tab.Services) {
    val nav = LocalNavigator.current
    Page({ TopBar() }, tab, MessagePadding) {
        Empty(Carbon.Search, t("Service not found"), t("It was removed, or it belongs to another account."), Modifier.weight(1f), t("Back to services")) { nav.openIn(Tab.Services) }
    }
}

/** The server refused this page to this person: `ApiError.forbidden`. */
@Composable
fun ForbiddenPage(tab: Tab = Tab.Services) {
    val nav = LocalNavigator.current
    Page({ TopBar() }, tab, MessagePadding) {
        Empty(Carbon.Locked, t("Access denied"), t("Your account is not allowed to open this page."), Modifier.weight(1f), t("Back to home")) { nav.openIn(Tab.Home) }
    }
}

/** Too many sign-in attempts. [minutes]: what is left to wait, rounded up. */
@Composable
fun TooManyAttemptsPage(minutes: Int, onBack: () -> Unit) = MessagePage(
    Carbon.Time, t("Too many attempts"),
    if (minutes <= 1) t("For your security, wait 1 minute before you try again.") else t("For your security, wait {0} minutes before you try again.", minutes),
    onBack = onBack,
) { KhButton(t("Back to sign in"), Modifier.defaultMinSize(minWidth = 168.dp), Kind.Outline, onClick = onBack) }
