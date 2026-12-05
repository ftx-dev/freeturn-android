package com.freeturn.app.ui.screens.captcha

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.freeturn.app.R
import com.freeturn.app.ui.theme.Spacing
import java.net.URI

/** Страница капчи VK: только https и только домены VK. */
internal fun isVkCaptchaUrl(url: String?): Boolean = runCatching {
    val uri = URI(url ?: return false)
    val host = uri.host?.lowercase() ?: return false
    uri.scheme.equals("https", ignoreCase = true) && uri.rawUserInfo == null &&
        listOf("vk.com", "vk.ru", "myteam.mail.ru", "vkteams.com").any { host == it || host.endsWith(".$it") }
}.getOrDefault(false)

/** success_token из ответа проверки VK (JSON) или из адреса перехода. */
internal fun extractSuccessToken(text: String?): String? {
    if (text.isNullOrBlank()) return null
    Regex("\"success_token\"\\s*:\\s*\"([^\"]+)\"").find(text)?.let { return it.groupValues[1] }
    return Regex("[?&#]success_token=([^&#]+)").find(text)?.groupValues?.get(1)
}

// Читает ответы страницы (fetch/XHR) и отдаёт приложению токен, который VK выдал
// после того, как человек прошёл проверку. Саму проверку скрипт не трогает.
private const val TOKEN_HOOK = """
(function () {
  if (window.__ftCaptchaHook) return; window.__ftCaptchaHook = true;
  function scan(t) { try { var m = /"success_token"\s*:\s*"([^"]+)"/.exec(t); if (m) FreeTurnCaptcha.onToken(m[1]); } catch (e) {} }
  var f = window.fetch;
  if (f) window.fetch = function () {
    return f.apply(this, arguments).then(function (r) { try { r.clone().text().then(scan); } catch (e) {} return r; });
  };
  var send = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.send = function () {
    this.addEventListener('load', function () {
      try { scan(this.responseType === 'json' ? JSON.stringify(this.response) : this.responseText); } catch (e) {}
    });
    return send.apply(this, arguments);
  };
})();
"""

private val HOOK_ORIGINS = setOf(
    "https://vk.com", "https://*.vk.com", "https://vk.ru", "https://*.vk.ru",
    "https://*.myteam.mail.ru", "https://*.vkteams.com"
)

/**
 * Капча VK (гостевой вход VK WorkSpace): решает человек на настоящей странице VK.
 * Токен подтверждения уходит в ядро, закрытие окна - отказ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun VkCaptchaDialog(
    url: String,
    onToken: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val tokenCb by rememberUpdatedState(onToken)
    val main = remember { Handler(Looper.getMainLooper()) }
    val done = remember { booleanArrayOf(false) }
    fun deliver(token: String) = main.post {
        if (!done[0]) { done[0] = true; tokenCb(token) }
    }
    BackHandler(onBack = onCancel)
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.captcha_title)) },
                    navigationIcon = {
                        IconButton(onClick = onCancel) {
                            Icon(painterResource(R.drawable.close_24px), contentDescription = stringResource(R.string.vk_auth_close))
                        }
                    }
                )
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Text(
                    stringResource(R.string.captcha_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                )
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun onToken(token: String) {
                                    if (token.isNotBlank()) deliver(token.trim())
                                }
                            }, "FreeTurnCaptcha")
                            val early = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                            if (early) WebViewCompat.addDocumentStartJavaScript(this, TOKEN_HOOK, HOOK_ORIGINS)
                            webViewClient = object : WebViewClient() {
                                // Только страницы VK; токен в адресе перехода - тоже ответ.
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val next = request.url.toString()
                                    extractSuccessToken(next)?.let { deliver(it); return true }
                                    return !isVkCaptchaUrl(next)
                                }

                                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                    if (!early && isVkCaptchaUrl(url)) view.evaluateJavascript(TOKEN_HOOK, null)
                                }
                            }
                            if (isVkCaptchaUrl(url)) loadUrl(url)
                        }
                    },
                    onRelease = { it.stopLoading(); it.destroy() }
                )
            }
        }
    }
}
