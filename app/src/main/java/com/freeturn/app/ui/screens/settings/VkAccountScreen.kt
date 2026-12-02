package com.freeturn.app.ui.screens.settings

import android.webkit.CookieManager
import android.webkit.WebView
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
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val signedIn = login?.usable()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.vk_account)) },
                navigationIcon = {
                    SettingsBackButton {
                        if (loggingIn) loggingIn = false else onBack()
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        if (loggingIn) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                VkLoginWebView { harvested ->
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
                                onClick = {
                                    val header = signedIn
                                    scope.launch {
                                        busy = true
                                        val result = withContext(Dispatchers.IO) { VkCalls.startCall(header) }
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
                                                "rejected" -> context.getString(R.string.vk_rejected)
                                                "malformed" -> context.getString(R.string.vk_malformed)
                                                "network" -> context.getString(R.string.vk_network)
                                                else -> result.message
                                            }
                                        }
                                    }
                                },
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
private fun VkLoginWebView(onLogin: (VkLogin) -> Unit) {
    val web = remember { mutableStateOf<WebView?>(null) }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                val cookies = CookieManager.getInstance()
                cookies.setAcceptCookie(true)
                cookies.setAcceptThirdPartyCookies(this, true)
                web.value = this
            }
        },
        onRelease = { it.destroy() },
        modifier = Modifier.fillMaxSize(),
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
