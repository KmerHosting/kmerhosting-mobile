package com.kmerhosting.app.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kmerhosting.app.ui.components.Spinner
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.Config
import kotlinx.coroutines.delay

/** Time given to Cloudflare to answer or to ask for a touch: beyond it, the network is blocking the check. */
private const val PATIENCE_MILLIS = 45_000L

/**
 * Cloudflare Turnstile, which exists only as a web page. Our own row hides it while it works alone; the
 * widget itself appears, at its natural size, only when it asks for a touch. [onToken] is called with null
 * when the check failed or expired.
 */
@Composable
fun CaptchaView(round: Int, modifier: Modifier, dark: Boolean, language: String, onTouch: (Boolean) -> Unit, onToken: (String?) -> Unit) = key(round, dark) {
    val touch by rememberUpdatedState(onTouch)
    val answer by rememberUpdatedState(onToken)
    var asksTouch by remember { mutableStateOf(false) }
    var answered by remember { mutableStateOf(false) }
    LaunchedEffect(asksTouch, answered) {
        if (asksTouch || answered) return@LaunchedEffect
        delay(PATIENCE_MILLIS)
        answer(null)
    }
    // The narrow form of the widget, for a screen that cannot hold 300 dp between its margins.
    val compact = LocalConfiguration.current.screenWidthDp < 340
    Box(modifier.fillMaxWidth(), Alignment.Center) {
        AndroidView(
            factory = { context ->
                captchaWebView(
                    context, captchaPage(dark, language, compact),
                    onTouch = {
                        asksTouch = it
                        touch(it)
                    },
                    onToken = {
                        answered = true
                        answer(it)
                    },
                )
            },
            // Almost transparent and not fully: Android does not run the animations of a page it does not draw.
            modifier = (if (asksTouch) Modifier else Modifier.behind().alpha(.01f)).size(if (compact) DpSize(150.dp, 140.dp) else DpSize(300.dp, 65.dp)),
            onRelease = {
                touch(false)
                it.destroy()
            },
        )
        if (!asksTouch) {
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).background(kh.bg, shape).border(1.dp, kh.field, shape).padding(horizontal = 16.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Spinner(22.dp)
                Box(Modifier.weight(1f)) { Txt(t("Checking that you are human")) }
            }
        }
    }
}

/** Keeps its size but takes no room: the row above it gives the height. */
private fun Modifier.behind() = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints())
    layout(0, 0) { placeable.place(-placeable.width / 2, -placeable.height / 2) }
}

/** The only door between the page and the app. Called on a thread of the WebView, answered on the main one. */
private class CaptchaDoor(private val view: WebView, private val onTouch: (Boolean) -> Unit, private val onToken: (String?) -> Unit) {
    @JavascriptInterface
    fun token(value: String?) {
        view.post { onToken(value?.takeIf { it.isNotEmpty() }) }
    }

    @JavascriptInterface
    fun touch(needed: Boolean) {
        view.post { onTouch(needed) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun captchaWebView(context: Context, page: String, onTouch: (Boolean) -> Unit, onToken: (String?) -> Unit) = WebView(context).apply {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(Color.TRANSPARENT)
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        setGeolocationEnabled(false)
    }
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    webViewClient = object : WebViewClient() {
        /** The page never goes anywhere; only the frames of the widget load. */
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            val widget = url.scheme == "about" || (url.scheme == "https" && url.host == "challenges.cloudflare.com")
            return request.isForMainFrame || !widget
        }

        /** Android stopped the page to free memory: without this answer it would stop the app too. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            onToken(null)
            return true
        }
    }
    addJavascriptInterface(CaptchaDoor(this, onTouch, onToken), "KmerHosting")
    loadDataWithBaseURL("${Config.DASH_URL}/", page, "text/html", "utf-8", null)
}

private fun captchaPage(dark: Boolean, language: String, compact: Boolean): String {
    val speech = when (language) {
        "zh-Hans" -> "zh-CN"
        "zh-Hant" -> "zh-TW"
        else -> language.filter { it.isLetter() || it == '-' }
    }
    return """
        <!doctype html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}</style>
        <script>
        function start() {
          turnstile.render('#check', {
            sitekey: '${Config.TURNSTILE_SITE_KEY}',
            theme: '${if (dark) "dark" else "light"}',
            language: '$speech',
            size: '${if (compact) "compact" else "normal"}',
            'refresh-expired': 'never',
            'refresh-timeout': 'auto',
            callback: function (token) { KmerHosting.token(token); },
            'expired-callback': function () { KmerHosting.token(''); },
            'unsupported-callback': function () { KmerHosting.token(''); },
            'error-callback': function () { KmerHosting.token(''); return true; },
            'before-interactive-callback': function () { KmerHosting.touch(true); },
            'after-interactive-callback': function () { KmerHosting.touch(false); }
          });
        }
        </script>
        <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit&onload=start" async defer onerror="KmerHosting.token('')"></script>
        </head>
        <body><div id="check"></div></body>
        </html>
    """.trimIndent()
}
