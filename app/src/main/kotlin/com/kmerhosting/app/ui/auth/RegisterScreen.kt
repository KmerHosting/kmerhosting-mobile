package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.CheckRow
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.FieldError
import com.kmerhosting.app.ui.components.Flag
import com.kmerhosting.app.ui.components.GoogleLogo
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Picker
import com.kmerhosting.app.ui.components.SocialButton
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

/** Everything typed to open an account, with what must be corrected. */
data class RegisterView(
    val email: String = "",
    val emailError: String? = null,
    val name: String = "",
    /** ISO code in lowercase, empty until a country is chosen. */
    val country: String = "",
    val countryName: String = "",
    val calling: String = "",
    val callingWrong: Boolean = false,
    val phone: String = "",
    val password: String = "",
    val passwordError: String? = null,
    val confirm: String = "",
    val confirmError: String? = null,
    val newsletter: Boolean = false,
    val busy: Boolean = false,
) {
    val complete: Boolean get() = name.isNotBlank() && country.isNotEmpty() && password.isNotEmpty() && confirm.isNotEmpty()
}

/** First page: Google, GitHub or an email address. */
@Composable
fun RegisterScreen(
    view: RegisterView,
    onChange: (RegisterView) -> Unit = {},
    onLanguage: () -> Unit = {},
    onGoogle: () -> Unit = {},
    onGithub: () -> Unit = {},
    onContinue: () -> Unit = {},
    onSignIn: () -> Unit = {},
    over: @Composable BoxScope.() -> Unit = {},
) = Page(padding = PaddingValues(24.dp), gap = 0.dp, over = over) {
    AuthHeader(onLanguage)
    Spacer(Modifier.height(24.dp))
    Txt(t("Create your account"), size = 26, line = 34, weight = 600)
    Spacer(Modifier.height(6.dp))
    Txt(t("Create one identity for your KmerHosting services."), size = 15, line = 20, color = kh.t2)
    Spacer(Modifier.height(28.dp))
    SocialButton(t("Sign up with Google"), onClick = onGoogle) { GoogleLogo() }
    Spacer(Modifier.height(12.dp))
    SocialButton(t("Sign up with GitHub"), onClick = onGithub) { Icon(Carbon.LogoGithub, 20.dp, kh.socialText) }
    Divider(t("or sign up with email"))
    Field(
        view.email, { onChange(view.copy(email = it, emailError = null)) }, label = t("Email address"), placeholder = "name@example.com",
        entry = Entry.Email, error = view.emailError, action = ImeAction.Next, onAction = { if (view.email.isNotBlank()) onContinue() },
    )
    Spacer(Modifier.height(24.dp))
    KhButton(t("Continue"), Modifier.fillMaxWidth(), enabled = view.email.isNotBlank(), onClick = onContinue)
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
        Txt(t("Already have an account?"), color = kh.t2)
        Link(t("Sign in"), onClick = onSignIn)
    }
}

/** Second page: who the customer is, and the password. */
@Composable
fun RegisterFormScreen(
    view: RegisterView,
    onChange: (RegisterView) -> Unit = {},
    onBack: () -> Unit = {},
    onCountry: () -> Unit = {},
    onSubmit: () -> Unit = {},
    captcha: (@Composable () -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit = {},
) = Page({ TopBar(t("Create your account"), onBack) }, padding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp), gap = 0.dp, over = over) {
    val focus = LocalFocusManager.current
    val next = { focus.moveFocus(FocusDirection.Next); Unit }
    val open = !view.busy
    Field(
        view.name, { onChange(view.copy(name = it)) }, label = t("Full name"), entry = Entry.Name, help = t("Used only for billing and support."),
        enabled = open, action = ImeAction.Next, onAction = next,
    )
    Spacer(Modifier.height(16.dp))
    Picker(
        view.countryName, label = t("Country"),
        prefix = if (view.country.isEmpty()) null else ({ Flag(view.country, 22.dp) }), onClick = { if (open) onCountry() },
    )
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        Field(
            view.calling, { onChange(view.copy(calling = it.filter { c -> c in '0'..'9' || c == '+' }.take(6))) }, Modifier.width(104.dp), label = t("Code"),
            entry = Entry.Phone, error = if (view.callingWrong) "" else null, enabled = open, action = ImeAction.Next, onAction = next,
        )
        Field(
            view.phone, { onChange(view.copy(phone = it)) }, Modifier.weight(1f), label = t("Phone number (optional)"), placeholder = "\u200E6 70 00 00 00",
            entry = Entry.Phone, enabled = open, action = ImeAction.Next, onAction = next,
        )
    }
    if (view.callingWrong) FieldError(t("This calling code does not match the selected country."))
    Spacer(Modifier.height(16.dp))
    Field(
        view.password, { onChange(view.copy(password = it, passwordError = null)) }, label = t("Password"), entry = Entry.NewPassword,
        help = passwordRule(), error = view.passwordError, enabled = open, action = ImeAction.Next, onAction = next,
    )
    Spacer(Modifier.height(16.dp))
    Field(
        view.confirm, { onChange(view.copy(confirm = it, confirmError = null)) }, label = t("Confirm password"), entry = Entry.NewPassword,
        error = view.confirmError, enabled = open, action = ImeAction.Done, onAction = { focus.clearFocus() },
    )
    Spacer(Modifier.height(16.dp))
    CheckRow(t("Send me the KmerHosting newsletter and offers by email (optional)."), view.newsletter, small = true) { if (open) onChange(view.copy(newsletter = it)) }
    if (captcha != null) {
        Spacer(Modifier.height(16.dp))
        captcha()
    }
    Spacer(Modifier.height(20.dp))
    KhButton(t("Create account"), Modifier.fillMaxWidth(), enabled = view.complete, busy = view.busy, onClick = onSubmit)
    Spacer(Modifier.height(14.dp))
    RegisterTerms()
}
