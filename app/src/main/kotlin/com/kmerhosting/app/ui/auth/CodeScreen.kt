package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.FieldError
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh

const val CODE_LENGTH = 6

/** One field drawn as six boxes, so pasting and correcting work as in any field. Digits are always left to right. */
@Composable
fun CodeField(code: String, error: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onCode: (String) -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val label = t("Enter the six-digit code from your authenticator app.")
        BasicTextField(
            code,
            { typed ->
                val digits = typed.filter { it in '0'..'9' }
                // After a refusal, the next digit starts a new code.
                val fresh = if (error && code.length == CODE_LENGTH && digits.length == CODE_LENGTH + 1 && digits.startsWith(code)) digits.takeLast(1) else digits
                if (fresh != code) onCode(fresh.take(CODE_LENGTH))
            },
            modifier.fillMaxWidth().semantics { contentDescription = label },
            enabled = enabled, singleLine = true, cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { },
            decorationBox = { field ->
                Box {
                    Box(Modifier.matchParentSize().alpha(0f)) { field() }
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        val shape = RoundedCornerShape(12.dp)
                        repeat(CODE_LENGTH) { at ->
                            val current = !error && at == code.length
                            Box(
                                Modifier.weight(1f).heightIn(min = 56.dp).background(kh.bg, shape)
                                    .border(if (current) 2.dp else 1.dp, if (error) kh.err else if (current) kh.link else kh.field, shape).padding(vertical = 8.dp),
                                Alignment.Center,
                            ) { Txt(code.getOrNull(at)?.toString().orEmpty(), size = 22, line = 31, weight = 600, maxLines = 1) }
                        }
                    }
                }
            },
        )
    }

/** Code of the authenticator app. [onBackup] is null when there is no other authenticator. */
@Composable
fun CodeScreen(
    code: String,
    error: String? = null,
    busy: Boolean = false,
    onBack: () -> Unit = {},
    onBackup: (() -> Unit)? = {},
    onOther: () -> Unit = {},
    onSubmit: () -> Unit = {},
    onCode: (String) -> Unit = {},
) = AuthTask(t("Two-factor authentication"), t("Enter the six-digit code from your authenticator app."), onBack) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    CodeField(code, error != null, !busy, Modifier.focusRequester(focus), onCode)
    if (error != null) FieldError(error, Modifier.padding(top = 10.dp))
    if (onBackup != null) {
        Spacer(Modifier.height(20.dp))
        Link(t("Use backup authenticator"), enabled = !busy, onClick = onBackup)
    }
    Spacer(Modifier.height(24.dp))
    KhButton(t("Verify and continue"), Modifier.fillMaxWidth(), enabled = code.length == CODE_LENGTH, busy = busy, onClick = onSubmit)
    Spacer(Modifier.height(20.dp))
    Link(t("Use another account"), Modifier.align(Alignment.CenterHorizontally), enabled = !busy, onClick = onOther)
}
