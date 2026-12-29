package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.MessagePage
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Small
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.auth.Cooldown

/** Heading of the pages that have a back arrow and one task. */
@Composable
fun AuthTitle(title: String, text: String?) {
    Txt(title, size = 26, line = 34, weight = 600)
    if (text != null) {
        Spacer(Modifier.height(6.dp))
        Txt(text, size = 15, line = 20, color = kh.t2)
    }
    Spacer(Modifier.height(28.dp))
}

/** Same frame for a new password, a forgotten one and the six-digit code. */
@Composable
fun AuthTask(title: String, text: String?, onBack: () -> Unit, body: @Composable ColumnScope.() -> Unit) =
    Page({ TopBar(onBack = onBack) }, padding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp), gap = 0.dp) {
        AuthTitle(title, text)
        body()
    }

/** "Reset your password": asks for the address. */
@Composable
fun RecoverScreen(
    email: String,
    onEmail: (String) -> Unit = {},
    error: String? = null,
    busy: Boolean = false,
    focused: Boolean = false,
    captcha: (@Composable () -> Unit)? = null,
    onBack: () -> Unit = {},
    onSend: () -> Unit = {},
) = AuthTask(t("Reset your password"), t("Enter your account email and we will send a recovery link."), onBack) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Field(
        email, onEmail, Modifier.focusRequester(focus), label = t("Email address"), placeholder = "name@example.com", entry = Entry.Email, error = error, enabled = !busy,
        action = ImeAction.Done, onAction = { if (email.isNotBlank() && !busy) onSend() }, focused = focused,
    )
    if (captcha != null) {
        Spacer(Modifier.height(16.dp))
        captcha()
    }
    Spacer(Modifier.height(24.dp))
    KhButton(t("Send recovery link"), Modifier.fillMaxWidth(), enabled = email.isNotBlank(), busy = busy, onClick = onSend)
}

/** "Check your email", after a sign-up or a forgotten password. [wait]: seconds before another email can be sent. */
@Composable
fun CheckEmailScreen(
    text: AnnotatedString,
    wait: Int,
    other: String,
    busy: Boolean = false,
    captcha: (@Composable () -> Unit)? = null,
    onMail: () -> Unit = {},
    onResend: () -> Unit = {},
    onOther: () -> Unit = {},
) = MessagePage(Carbon.Email, t("Check your email"), text, onBack = onOther) {
    KhButton(t("Open my mail app"), Modifier.fillMaxWidth(), onClick = onMail)
    if (captcha != null) {
        Spacer(Modifier.height(16.dp))
        captcha()
    }
    Spacer(Modifier.height(20.dp))
    if (wait > 0) Small(t("Resend in {0}", Cooldown.clock(wait))) else Link(t("Send a new link"), enabled = !busy, onClick = onResend)
    Spacer(Modifier.height(16.dp))
    Link(other, onClick = onOther)
}

/** A sentence, then the address in bold on its own line, then what to do. */
@Composable
fun sentTo(before: String, email: String, after: String? = null): AnnotatedString = buildAnnotatedString {
    append(before)
    append("\n")
    withStyle(SpanStyle(color = kh.t1, fontWeight = FontWeight(600))) { append(email) }
    if (after != null) append("\n\n$after")
}
