package com.freeturn.app.ui.screens.settings

import android.annotation.SuppressLint
import android.os.Message
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.freeturn.app.R
import com.freeturn.app.data.AppPreferences
import com.freeturn.app.data.vk.VkAccountStore
import com.freeturn.app.data.vk.VkCalls
import com.freeturn.app.data.vk.VkCookies
import com.freeturn.app.data.vk.VkLogin
import com.freeturn.app.data.vk.VkOAuth
import com.freeturn.app.data.vk.VkWeb
import com.freeturn.app.ui.components.SettingsBackButton
import com.freeturn.app.ui.components.SettingsCard
import com.freeturn.app.ui.components.SettingsContentMaxWidth
import com.freeturn.app.ui.components.SettingsFieldSlot
import com.freeturn.app.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.ByteArrayInputStream
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.resume

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VkAccountScreen(onBack: () -> Unit, prefs: AppPreferences = koinInject()) {
    val context = LocalContext.current
    val store = remember { VkAccountStore(context) }
    val scope = rememberCoroutineScope()
    val privacy by prefs.privacyModeFlow.collectAsStateWithLifecycle(false)
    var login by remember { mutableStateOf(store.load()) }
    var loggingIn by remember { mutableStateOf(false) }
    var authorizing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val signedIn = login?.usable()
    val webOpen = loggingIn || (authorizing && signedIn != null)

    Scaffold(
        modifier = if (webOpen) Modifier else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.vk_account)) },
                navigationIcon = {
                    SettingsBackButton {
                        when {
                            loggingIn -> loggingIn = false
                            authorizing -> authorizing = false
                            else -> onBack()
                        }
                    }
                },
                scrollBehavior = if (webOpen) null else scrollBehavior,
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        if (loggingIn) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                VkLoginWebView(Modifier.weight(1f).fillMaxWidth()) { harvested ->
                    store.save(harvested)
                    login = harvested
                    loggingIn = false
                    message = null
                }
                Text(
                    stringResource(R.string.vk_login_hint),
                    modifier = Modifier.padding(Spacing.md),
                    textAlign = TextAlign.Center,
                )
            }
            return@Scaffold
        }
        if (authorizing && signedIn != null) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                VkOAuthWebView(Modifier.weight(1f).fillMaxWidth(), signedIn) { token ->
                    authorizing = false
                    scope.launch {
                        busy = true
                        val result = withContext(Dispatchers.IO) { VkCalls.startCall(token) }
                        busy = false
                        message = when (result) {
                            is VkCalls.Start.Link -> {
                                val saved = prefs.updateActiveServer {
                                    it.copy(client = it.client.copy(callLink = result.url))
                                }
                                if (!saved) context.getString(R.string.vk_no_server)
                                else if (privacy) context.getString(R.string.vk_link_saved)
                                else result.url
                            }
                            is VkCalls.Start.Failed -> when (result.message) {
                                "malformed" -> context.getString(R.string.vk_malformed)
                                "network" -> context.getString(R.string.vk_network)
                                else -> result.message
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.vk_confirm_account),
                    modifier = Modifier.padding(Spacing.md),
                    textAlign = TextAlign.Center,
                )
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = SettingsContentMaxWidth).fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                SettingsCard {
                    SettingsFieldSlot {
                        Text(stringResource(R.string.vk_account_desc))
                        if (signedIn != null) {
                            Text(
                                if (login!!.expiresAt == Long.MAX_VALUE) stringResource(R.string.vk_saved)
                                else stringResource(
                                    R.string.vk_valid_until,
                                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                        .format(Date(login!!.expiresAt)),
                                ),
                            )
                            Button(
                                onClick = { authorizing = true },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.vk_create_link)) }
                            OutlinedButton(
                                onClick = {
                                    store.clear()
                                    login = null
                                    message = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.vk_sign_out)) }
                        } else {
                            Button(
                                onClick = { loggingIn = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.vk_sign_in)) }
                        }
                        if (message != null) Text(message!!)
                    }
                }
            }
        }
    }
}

@Composable
private fun VkLoginWebView(modifier: Modifier = Modifier, onLogin: (VkLogin) -> Unit) {
    val web = remember { mutableStateOf<WebView?>(null) }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                stayInPage()
                val cookies = CookieManager.getInstance()
                cookies.setAcceptCookie(true)
                cookies.setAcceptThirdPartyCookies(this, true)
                web.value = this
            }
        },
        onRelease = { it.destroy() },
        modifier = modifier,
    )
    LaunchedEffect(Unit) {
        val cookies = CookieManager.getInstance()
        suspendCancellableCoroutine { cont ->
            cookies.removeAllCookies { cont.resume(Unit) }
        }
        var view = web.value
        while (view == null && isActive) {
            delay(50)
            view = web.value
        }
        view?.loadUrl("https://vk.ru/")
        while (isActive) {
            delay(1200)
            val raw = listOf("https://vk.ru", "https://login.vk.ru")
                .mapNotNull { cookies.getCookie(it) }
                .joinToString("; ")
            val harvested = VkCookies.fromCookieHeader(raw) ?: continue
            cookies.removeAllCookies(null)
            onLogin(harvested)
            break
        }
    }
}

@Composable
private fun VkOAuthWebView(modifier: Modifier = Modifier, cookieHeader: String, onToken: (String) -> Unit) {
    val web = remember { mutableStateOf<WebView?>(null) }
    val delivered = remember { mutableStateOf(false) }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                stayInPage { url ->
                    val token = VkOAuth.token(url) ?: return@stayInPage false
                    if (!delivered.value) {
                        delivered.value = true
                        onToken(token)
                    }
                    true
                }
                val cookies = CookieManager.getInstance()
                cookies.setAcceptCookie(true)
                cookies.setAcceptThirdPartyCookies(this, true)
                web.value = this
            }
        },
        onRelease = { it.destroy() },
        modifier = modifier,
    )
    LaunchedEffect(cookieHeader) {
        var view = web.value
        while (view == null && isActive) {
            delay(50)
            view = web.value
        }
        val target = view ?: return@LaunchedEffect
        suspendCancellableCoroutine { cont -> plantCallCookies(cookieHeader) { cont.resume(Unit) } }
        target.loadUrl(VkOAuth.AUTHORIZE)
    }
}

/** Chrome without the WebView `wv` token, so VK stays on the page instead of opening its app. */
private const val BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
private fun WebView.stayInPage(onNavigate: (String) -> Boolean = { false }) {
    // The collapsing toolbar eats taps on a nested-scrolling WebView, so fields
    // never focus and the sign-in button never fires. VK then opens the next
    // step in a new window; pulling that URL back here avoids the blank page.
    isNestedScrollingEnabled = false
    isFocusable = true
    isFocusableInTouchMode = true
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    setOnTouchListener { v, event ->
        if (event.action == MotionEvent.ACTION_DOWN) {
            v.parent?.requestDisallowInterceptTouchEvent(true)
            if (!v.hasFocus()) v.requestFocus()
        }
        false
    }
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.setSupportMultipleWindows(true)
    settings.userAgentString = BROWSER_UA
    webChromeClient = object : WebChromeClient() {
        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            val hinted = view.hitTestResult.extra
            if (!hinted.isNullOrBlank() && VkWeb.loadsInPage(hinted)) {
                view.loadUrl(hinted)
                return false
            }
            val popup = WebView(view.context)
            popup.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(child: WebView, request: WebResourceRequest): Boolean {
                    val target = request.url?.toString().orEmpty()
                    if (VkWeb.loadsInPage(target)) view.loadUrl(target)
                    else if (request.url?.scheme?.equals("intent", true) == true) {
                        VkWeb.intentFallback(target)?.let { view.loadUrl(it) }
                    }
                    child.post { child.destroy() }
                    return true
                }
            }
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = popup
            resultMsg.sendToTarget()
            return true
        }
    }
    webViewClient = object : WebViewClient() {
        var skippedBlank = false

        fun take(view: WebView, url: String?) {
            if (!url.isNullOrEmpty() && onNavigate(url)) view.stopLoading()
        }

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? {
            // blank.html answers with an HTTP error. The token is only in the
            // fragment, so the document has to load locally or the error page
            // replaces it and the token is lost.
            val url = request.url?.toString().orEmpty()
            if (!request.isForMainFrame || !VkOAuth.isRedirect(url)) return null
            return WebResourceResponse(
                "text/html",
                "utf-8",
                200,
                "OK",
                emptyMap(),
                ByteArrayInputStream(ByteArray(0)),
            )
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url?.toString().orEmpty()
            if (!request.isForMainFrame) return !VkWeb.loadsInPage(url)
            if (onNavigate(url)) {
                view.stopLoading()
                return true
            }
            if (VkWeb.loadsInPage(url)) return false
            if (request.url?.scheme?.equals("intent", true) == true) {
                VkWeb.intentFallback(url)?.let { view.loadUrl(it) }
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
            take(view, url)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            take(view, url)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if ((url == null || url == "about:blank") && !skippedBlank && view.canGoBack()) {
                skippedBlank = true
                view.goBack()
                return
            }
            // The fragment (#access_token) is not always on the navigation request.
            view.evaluateJavascript("window.location.href") { raw ->
                val href = runCatching { org.json.JSONArray("[$raw]").getString(0) }.getOrNull()
                    ?: return@evaluateJavascript
                if (onNavigate(href)) view.post { view.stopLoading() }
            }
        }
    }
}

/** remixsid belongs on .vk.ru and p on .login.vk.ru, the same split the iOS OAuth flow uses. */
private fun plantCallCookies(header: String, done: () -> Unit) {
    val sid = VkCookies.value(header, "remixsid")
    val token = VkCookies.value(header, "p")
    if (sid == null || token == null) {
        done()
        return
    }
    val cookies = CookieManager.getInstance()
    cookies.setAcceptCookie(true)
    val pending = java.util.concurrent.atomic.AtomicInteger(2)
    fun one() {
        if (pending.decrementAndGet() == 0) {
            cookies.flush()
            done()
        }
    }
    cookies.setCookie("https://vk.ru/", "remixsid=$sid; Domain=.vk.ru; Path=/; Secure") { one() }
    cookies.setCookie("https://login.vk.ru/", "p=$token; Domain=.login.vk.ru; Path=/; Secure") { one() }
}
