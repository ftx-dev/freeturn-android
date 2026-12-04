package com.freeturn.app.ui.screens.okauth

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freeturn.app.R
import com.freeturn.app.ui.components.InlineErrorCard
import com.freeturn.app.ui.theme.Spacing
import java.net.URI

internal const val OK_LOGIN_URL = "https://ok.ru/"

/** Куки ok.ru из WebView одной строкой заголовка Cookie. */
internal fun okCookies(cm: CookieManager): String = cm.getCookie(OK_LOGIN_URL).orEmpty()

/**
 * Вход выполнен: есть куки и WebView ушёл со страницы гостя (`st.cmd=anonym...`) и входа.
 * shortcut: признак - URL, а не имя куки сессии; если OK оставит URL прежним, вход
 * подтверждается кнопкой «Готово», а ядро всё равно проверит сессию при подключении.
 */
internal fun isOkSignedIn(url: String?, cookies: String): Boolean {
    if (cookies.isBlank() || url.isNullOrBlank()) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val host = uri.host?.lowercase() ?: return false
    if (host != "ok.ru" && !host.endsWith(".ok.ru")) return false
    val q = uri.rawQuery.orEmpty().lowercase()
    val path = uri.path.orEmpty().lowercase()
    return "anonym" !in q && "login" !in q && "login" !in path && "anonym" !in path
}

/** Полноэкранный вход в аккаунт OK; после входа отдаёт куки ok.ru и User-Agent WebView. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OkAuthWebViewDialog(
    saveError: Boolean,
    onCookiesCaptured: (cookies: String, userAgent: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var lastTried by remember { mutableStateOf("") }
    val onCaptured by rememberUpdatedState(onCookiesCaptured)

    fun capture(view: WebView, auto: Boolean) {
        val cm = CookieManager.getInstance()
        cm.flush()
        val cookies = okCookies(cm)
        if (cookies.isBlank()) return
        if (auto && (!isOkSignedIn(view.url, cookies) || cookies == lastTried)) return
        lastTried = cookies
        onCaptured(cookies, view.settings.userAgentString.orEmpty())
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onDismiss()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.ok_auth_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(R.drawable.close_24px), contentDescription = stringResource(R.string.vk_auth_close))
                        }
                    },
                    actions = {
                        TextButton(onClick = { webView?.let { capture(it, auto = false) } }) {
                            Text(stringResource(R.string.ok_auth_done))
                        }
                    }
                )
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Text(
                    stringResource(R.string.ok_auth_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                )
                if (saveError) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                        InlineErrorCard(stringResource(R.string.ok_auth_save_error))
                    }
                }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                // Только https внутри WebView: приложение OK и intent:// не открываем.
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                                    !request.url.scheme.equals("https", ignoreCase = true)

                                override fun onPageFinished(view: WebView, url: String?) = capture(view, auto = true)
                            }
                            loadUrl(OK_LOGIN_URL)
                            webView = this
                        }
                    },
                    onRelease = { it.stopLoading(); it.destroy() }
                )
            }
        }
    }
}

/** Аккаунт OK: войти (заново) или выйти. */
@Composable
fun OkAccountDialog(
    sessionActive: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ok_account_title)) },
        text = {
            Text(stringResource(if (sessionActive) R.string.vk_account_status_active else R.string.ok_banner_missing_desc))
        },
        confirmButton = {
            TextButton(onClick = onSignIn) {
                Text(stringResource(if (sessionActive) R.string.ok_account_relogin else R.string.vk_account_sign_in_short))
            }
        },
        dismissButton = {
            TextButton(onClick = if (sessionActive) onSignOut else onDismiss) {
                Text(stringResource(if (sessionActive) R.string.ok_account_sign_out else R.string.cancel))
            }
        }
    )
}
