package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.app.ui.theme.textStyle
import com.kmerhosting.shared.Config

/** Sentence with two links. Each language puts them where it wants. */
@Composable
fun RegisterTerms() {
    val platform = LocalPlatform.current
    val links = listOf(t("Terms") to Config.TERMS_URL, t("Privacy Policy") to Config.PRIVACY_URL)
    val style = SpanStyle(color = kh.link, fontWeight = FontWeight(500))
    val sentence = t("By continuing, I accept the {0} and acknowledge that I have read the {1}.")
    val text = buildAnnotatedString {
        var at = 0
        Regex("\\{([01])\\}").findAll(sentence).forEach { place ->
            append(sentence.substring(at, place.range.first))
            val (name, url) = links[place.groupValues[1].toInt()]
            pushStringAnnotation(LINK, url)
            pushStyle(style)
            append(name)
            pop()
            pop()
            at = place.range.last + 1
        }
        append(sentence.substring(at))
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(
        text,
        Modifier.fillMaxWidth()
            .semantics { customActions = links.map { (name, url) -> CustomAccessibilityAction(name) { platform.openPage(url); true } } }
            .pointerInput(text) {
                detectTapGestures { touch ->
                    val letter = layout?.getOffsetForPosition(touch) ?: return@detectTapGestures
                    text.getStringAnnotations(LINK, letter, letter).firstOrNull()?.let { platform.openPage(it.item) }
                }
            },
        style = textStyle(13, 18, color = kh.t2, align = TextAlign.Center),
        onTextLayout = { layout = it },
    )
}

private const val LINK = "link"
