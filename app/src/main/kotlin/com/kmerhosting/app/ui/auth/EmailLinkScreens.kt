package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.MessagePage
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.kh

@Composable
fun EmailConfirmedScreen(onContinue: () -> Unit = {}) =
    MessagePage(Carbon.CheckmarkFilled, t("Your email is confirmed"), t("Your account is ready."), kh.ok, onBack = onContinue) {
        KhButton(t("Continue"), Modifier.fillMaxWidth(), onClick = onContinue)
    }

@Composable
fun PasswordChangedScreen(onContinue: () -> Unit = {}) =
    MessagePage(Carbon.CheckmarkFilled, t("Password changed"), t("Use your new password next time you sign in."), kh.ok, onBack = onContinue) {
        KhButton(t("Continue"), Modifier.fillMaxWidth(), onClick = onContinue)
    }

@Composable
fun LinkExpiredScreen(onClose: () -> Unit = {}, onNewLink: () -> Unit = {}) =
    MessagePage(Carbon.Time, t("This link has expired"), t("Recovery links work for a short time and only once."), onBack = onClose) {
        KhButton(t("Send a new link"), Modifier.fillMaxWidth(), onClick = onNewLink)
    }

/** The link could not be used now, but it is still good. */
@Composable
fun LinkFailedScreen(onClose: () -> Unit = {}, onRetry: () -> Unit = {}) =
    MessagePage(Carbon.WarningAlt, t("Something went wrong"), t("Try again in a moment."), onBack = onClose) {
        KhButton(t("Try again"), Modifier.fillMaxWidth(), onClick = onRetry)
    }

@Composable
fun LinkWorkingScreen() = Page { Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Spinner(28.dp) } }

/** "Choose a new password". [email] is known only when the link was asked from this phone. */
@Composable
fun NewPasswordScreen(
    email: String?,
    password: String,
    confirm: String,
    passwordError: String? = null,
    confirmError: String? = null,
    busy: Boolean = false,
    onPassword: (String) -> Unit = {},
    onConfirm: (String) -> Unit = {},
    onBack: () -> Unit = {},
    onSubmit: () -> Unit = {},
) = AuthTask(t("Choose a new password"), email?.let { t("For {0}", it) }, onBack) {
    val focus = LocalFocusManager.current
    Field(
        password, onPassword, label = t("New password"), entry = Entry.NewPassword, help = passwordRule(), error = passwordError, enabled = !busy,
        action = ImeAction.Next, onAction = { focus.moveFocus(FocusDirection.Next) },
    )
    Spacer(Modifier.height(16.dp))
    Field(
        confirm, onConfirm, label = t("Confirm password"), entry = Entry.NewPassword, error = confirmError, enabled = !busy,
        action = ImeAction.Done, onAction = { focus.clearFocus() },
    )
    Spacer(Modifier.height(24.dp))
    KhButton(t("Update password"), Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && confirm.isNotEmpty(), busy = busy, onClick = onSubmit)
}
