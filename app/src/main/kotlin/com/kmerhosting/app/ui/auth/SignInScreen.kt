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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

/** What the sign-in page shows. The logic is in the gate; the page only draws it. */
data class SignInView(
    val email: String = "",
    val password: String = "",
    val passwordError: String? = null,
    val busy: Boolean = false,
    val canSubmit: Boolean = true,
    /** Method used last time on this phone: "google", "github" or "password". */
    val lastMethod: String? = null,
)

/** Logo and language of the pages before the sign-in. */
@Composable
fun AuthHeader(onLanguage: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Logo(52.dp)
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.height(40.dp).clip(shape).border(1.dp, kh.field, shape).tap(shape = shape, label = t("Language"), onClick = onLanguage).padding(horizontal = 13.dp),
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
    notice: (@Composable () -> Unit)? = null,
    captcha: (@Composable () -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(padding = PaddingValues(24.dp), gap = 0.dp, over = over) {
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
    Box {
        SocialButton(t("Continue with Google"), onClick = onGoogle, enabled = !view.busy) { GoogleLogo() }
        if (view.lastMethod == "google") LastUsed(Modifier.align(Alignment.TopEnd).offset((-15).dp, (-8).dp))
    }
    Spacer(Modifier.height(12.dp))
    Box {
        SocialButton(t("Continue with GitHub"), onClick = onGithub, enabled = !view.busy) { Icon(Carbon.LogoGithub, 20.dp, kh.socialText) }
        if (view.lastMethod == "github") LastUsed(Modifier.align(Alignment.TopEnd).offset((-15).dp, (-8).dp))
    }
    Divider(t("or continue with email"))
    Field(view.email, onEmail, label = t("Email address"), placeholder = "name@example.com", entry = Entry.Email)
    Spacer(Modifier.height(16.dp))
    Field(view.password, onPassword, label = t("Password"), entry = Entry.Password, error = view.passwordError)
    Spacer(Modifier.height(12.dp))
    Link(t("Forgot password?"), onClick = onForgot)
    if (captcha != null) {
        Spacer(Modifier.height(16.dp))
        captcha()
    }
    Spacer(Modifier.height(24.dp))
    KhButton(t(if (view.busy) "Signing in…" else "Sign in"), Modifier.fillMaxWidth(), enabled = view.canSubmit, busy = view.busy, onClick = onSubmit)
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
        Txt(t("New here?"), color = kh.t2)
        Link(t("Create an account"), onClick = onRegister)
    }
}
