package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.Flag
import com.kmerhosting.app.ui.components.GoogleLogo
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Logo
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.SocialButton
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.I18n
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.H1
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

/** What the sign-in page shows. The logic is in [SignInFlow]; the page only draws it. */
data class SignInView(
    val email: String = "",
    val password: String = "",
    /** The address is missing or cannot exist: its field turns red. */
    val emailWrong: Boolean = false,
    /** Shown under the password. An empty text only turns the field red. */
    val passwordError: String? = null,
    val busy: Boolean = false,
    /** The robot check is on the screen and the sign-in waits for it. */
    val checking: Boolean = false,
    /** The check gave nothing for a long time: it stays visible, and the button can be used again. */
    val checkStuck: Boolean = false,
    /** Method used last time on this phone: "google", "github" or "password". */
    val lastMethod: String? = null,
)

/** Logo and language of the pages before the sign-in. */
@Composable
fun AuthHeader(onLanguage: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Logo(52.dp)
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.heightIn(min = 40.dp).clip(shape).border(1.dp, kh.field, shape).tap(shape = shape, label = t("Language"), onClick = onLanguage).padding(horizontal = 13.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Flag(I18n.language.flag, 20.dp)
        Txt(I18n.language.native, size = 14, line = 20, maxLines = 1)
        Icon(Carbon.ChevronDown, 16.dp)
    }
}

/** A sentence between two lines. */
@Composable
fun Divider(text: String) = Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Box(Modifier.weight(1f).height(1.dp).background(kh.line))
    Txt(text, size = 13, line = 18, color = kh.t3, maxLines = 1)
    Box(Modifier.weight(1f).height(1.dp).background(kh.line))
}

@Composable
fun LastUsed(modifier: Modifier = Modifier) = Txt(
    t("Last used"), modifier.clip(RoundedCornerShape(9.dp)).background(kh.brand).padding(horizontal = 8.dp), 11, 18, color = Color.White, maxLines = 1,
)

/** Where the cursor goes when something is missing. */
class SignInFocus(val email: FocusRequester = FocusRequester(), val password: FocusRequester = FocusRequester())

/**
 * [compact]: the keyboard is open, only the form is left. The fields stay the same ones in both layouts,
 * otherwise they would lose the cursor and the keyboard would close.
 */
@Composable
fun SignInScreen(
    view: SignInView,
    onEmail: (String) -> Unit = {},
    onPassword: (String) -> Unit = {},
    onGoogle: () -> Unit = {},
    onGithub: () -> Unit = {},
    onForgot: () -> Unit = {},
    onSubmit: () -> Unit = {},
    onRegister: () -> Unit = {},
    onLanguage: () -> Unit = {},
    focus: SignInFocus = remember { SignInFocus() },
    compact: Boolean = LocalBars.current.keyboard > 0.dp,
    /** Workbench only: draws the password as if it had the cursor. */
    passwordFocused: Boolean = false,
    notice: (@Composable () -> Unit)? = null,
    captcha: (@Composable () -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(padding = PaddingValues(start = 24.dp, end = 24.dp, top = if (compact) 20.dp else 24.dp, bottom = 24.dp), gap = 0.dp, over = over) {
    if (compact) {
        H1(t("Sign in"))
        Spacer(Modifier.height(16.dp))
    } else {
        AuthHeader(onLanguage)
        Spacer(Modifier.height(24.dp))
        Txt(t("Sign in"), size = 26, line = 34, weight = 600)
        Spacer(Modifier.height(6.dp))
        Txt(t("Use one account to access all your services."), size = 15, line = 20, color = kh.t2)
        Spacer(Modifier.height(if (notice != null) 20.dp else 28.dp))
        if (notice != null) {
            notice()
            Spacer(Modifier.height(20.dp))
        }
        SocialRow(view.lastMethod == "google") { SocialButton(t("Continue with Google"), onClick = { if (!view.busy) onGoogle() }) { GoogleLogo() } }
        Spacer(Modifier.height(12.dp))
        SocialRow(view.lastMethod == "github") {
            SocialButton(t("Continue with GitHub"), onClick = { if (!view.busy) onGithub() }) { Icon(Carbon.LogoGithub, 20.dp, kh.socialText) }
        }
        Divider(t("or continue with email"))
    }
    Field(
        view.email, onEmail, Modifier.focusRequester(focus.email), label = t("Email address"), placeholder = "name@example.com", entry = Entry.Email,
        error = if (view.emailWrong) "" else null, action = ImeAction.Next, onAction = { focus.password.requestFocus() },
    )
    Spacer(Modifier.height(16.dp))
    Field(
        view.password, onPassword, Modifier.focusRequester(focus.password), label = t("Password"), entry = Entry.Password,
        error = view.passwordError, action = ImeAction.Done, onAction = onSubmit, focused = passwordFocused,
    )
    Spacer(Modifier.height(12.dp))
    Link(t("Forgot password?"), onClick = { if (!view.busy) onForgot() })
    if (captcha != null) Box(if (view.checking || view.checkStuck) Modifier.padding(top = 16.dp) else Modifier.outOfSight()) { captcha() }
    Spacer(Modifier.height(if (compact) 20.dp else 24.dp))
    KhButton(t(if (view.busy) "Signing in…" else "Sign in"), Modifier.fillMaxWidth(), enabled = !view.checking, busy = view.busy, onClick = onSubmit)
    if (!compact) {
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            Txt(t("New here?"), Modifier.weight(1f, fill = false), color = kh.t2)
            Link(t("Create an account"), Modifier.weight(1f, fill = false), onClick = { if (!view.busy) onRegister() })
        }
    }
}

@Composable
private fun SocialRow(last: Boolean, button: @Composable () -> Unit) = Box {
    button()
    // Its bottom stays 10 dp under the edge of the button: with large letters it grows upward, off the text.
    if (last) LastUsed(Modifier.align(Alignment.TopEnd).layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, 0) { placeable.placeRelative(-15.dp.roundToPx(), 10.dp.roundToPx() - placeable.height) }
    })
}

/** The robot check works ahead of the button, without a place on the page: far above it, it cannot be touched either. */
private fun Modifier.outOfSight() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, 0) { placeable.place(0, -10_000) }
}
