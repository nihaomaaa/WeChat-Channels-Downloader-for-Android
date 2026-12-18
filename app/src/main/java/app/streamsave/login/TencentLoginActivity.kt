package app.streamsave.login

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import app.streamsave.StreamSaveApp
import app.streamsave.data.TencentSession
import app.streamsave.ui.Caption
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LiquidGlassTheme
import app.streamsave.ui.glass.LiquidProgressBar
import app.streamsave.ui.glass.LiquidSpinner
import app.streamsave.ui.glass.LocalGlassPalette

/** Official Tencent pages in an isolated app-owned browser. No JS bridge or credential form. */
class TencentLoginActivity : ComponentActivity() {
    private var browser: WebView? = null
    private var loading by mutableStateOf(true)
    private var pageReady by mutableStateOf(false)
    private var loadFailed by mutableStateOf(false)
    private var loadProgress by mutableFloatStateOf(0f)
    private var message by mutableStateOf("")
    private var broken by mutableStateOf(false)
    private var needsUpdate by mutableStateOf(false)
    private var host by mutableStateOf("yuanbao.tencent.com")
    private val graph get() = (application as StreamSaveApp).graph

    private val mainHandler = Handler(Looper.getMainLooper())
    private var loadGeneration = 0
    private var autoRetryCount = 0
    private var subresourceJsFailed = false
    private var isDarkMode = false

    private val probeRunnable = object : Runnable {
        override fun run() {
            val web = browser ?: return
            if (pageReady || broken || isFinishing || isDestroyed) return
            val gen = loadGeneration
            web.evaluateJavascript(DOM_READY_CHECK_JS) { raw ->
                if (gen != loadGeneration || isFinishing || isDestroyed) return@evaluateJavascript
                val state = raw?.trim('"') ?: "empty"
                if (state == "ready") {
                    pageReady = true
                    loading = false
                    loadFailed = false
                    loadProgress = 1f
                    autoRetryCount = 0
                    subresourceJsFailed = false
                    web.settings.cacheMode = WebSettings.LOAD_DEFAULT
                    cancelTimers()
                } else {
                    mainHandler.postDelayed(this, DOM_POLL_INTERVAL_MS)
                }
            }
        }
    }

    private val watchdogRunnable = Runnable {
        if (pageReady || broken || isFinishing || isDestroyed) return@Runnable
        val web = browser ?: return@Runnable
        if (autoRetryCount < MAX_AUTO_RETRIES) {
            autoRetryCount++
            reloadFresh(web, clearCache = true, statusHint = "页面加载缓慢，正在自动刷新（第 $autoRetryCount 次）…")
        } else {
            loading = false
            loadFailed = true
            message = "腾讯页面响应较慢，请点击下方「重新加载」重试"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )
        }
        enableEdgeToEdge()
        setContent {
            val setting = graph.preferences.state.collectAsState().value
            val dark = setting.theme == 2 || (setting.theme == 0 && isSystemInDarkTheme())
            isDarkMode = dark
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            LiquidGlassTheme(dark = dark) {
                val palette = LocalGlassPalette.current
                BackHandler { if (browser?.canGoBack() == true) browser?.goBack() else finish() }
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(palette.background)
                        .systemBarsPadding()
                        .imePadding(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiquidButton(
                            text = "返回",
                            onClick = { finish() },
                            style = GlassButtonStyle.SECONDARY,
                            icon = Icons.Rounded.ArrowBackIosNew,
                            minHeight = 40.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            GlassText("腾讯官方网页登录", style = GlassTypography.headline, color = palette.onSurface)
                            GlassText(host, style = GlassTypography.caption, color = palette.onSurfaceSecondary)
                        }
                    }
                    Caption(
                        "在下方官方页面登录。无需复制 Cookie，登录信息仅留在本机。",
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    // Fixed-size WebView container: NEVER resize WebView with animated siblings above it!
                    // Loading progress & waiting veil sit as overlays inside this Box so Chromium surface stays rock-solid.
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (!broken) {
                            AndroidView(
                                factory = { createBrowser() },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // Subtle translucent overlay while Next.js SPA hydrates (eliminates blank white/gray wait!)
                        OverlayFade(
                            visible = !pageReady && !broken && !loadFailed,
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(240, easing = LiquidGlassEasings.OutQuint)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(palette.background.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    LiquidSpinner(color = palette.primary, size = 26.dp)
                                    GlassText(
                                        text = if (autoRetryCount > 0) "正在重新连接腾讯元宝…" else "正在加载腾讯元宝登录页…",
                                        style = GlassTypography.subheadlineMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                            }
                        }

                        // Slim top progress bar overlaid cleanly without pushing WebView layout
                        OverlayFade(
                            visible = (loading || !pageReady) && !broken && !loadFailed,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(200, easing = LiquidGlassEasings.OutQuint)),
                            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                        ) {
                            LiquidProgressBar(
                                progress = if (loadProgress in 0.05f..0.95f) loadProgress else null,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (message.isNotBlank()) {
                        Caption(message, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                    if (needsUpdate) {
                        LiquidButton(
                            text = "打开应用商店更新",
                            onClick = { updateBrowser() },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                            style = GlassButtonStyle.SECONDARY,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidButton(
                            text = "重新加载",
                            onClick = {
                                autoRetryCount = 0
                                loadFailed = false
                                if (broken) {
                                    message = ""
                                    loading = true
                                    pageReady = false
                                    broken = false
                                } else {
                                    browser?.let { reloadFresh(it, clearCache = true) }
                                }
                            },
                            style = GlassButtonStyle.SECONDARY,
                            icon = Icons.Rounded.Refresh,
                            minHeight = 46.dp,
                        )
                        LiquidButton(
                            text = "完成登录，返回",
                            onClick = { complete() },
                            modifier = Modifier.weight(1f),
                            style = GlassButtonStyle.PRIMARY,
                            icon = Icons.Rounded.Check,
                            enabled = !broken,
                            minHeight = 46.dp,
                        )
                    }
                }
            }
        }
    }

    /**
     * Derives a clean Chrome mobile User-Agent matching the device's real Android & Chromium version
     * (so Sec-CH-UA / navigator.userAgentData match 100% and never trigger Tencent anti-bot blank pages).
     */
    private fun resolveCompatibleUserAgent(): String {
        val base = try {
            WebSettings.getDefaultUserAgent(this)
        } catch (_: Exception) {
            ""
        }
        if (base.isBlank() || !base.contains("Chrome/")) {
            return TencentSession.DEFAULT_AGENT
        }
        return base
            .replace("; wv)", ")")
            .replace(Regex("""Version/\d+(?:\.\d+)*\s*"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .ifBlank { TencentSession.DEFAULT_AGENT }
    }

    private fun startLoadWatchers() {
        cancelTimers()
        loadGeneration++
        subresourceJsFailed = false
        mainHandler.postDelayed(probeRunnable, DOM_POLL_INITIAL_DELAY_MS)
        mainHandler.postDelayed(watchdogRunnable, SPA_WATCHDOG_TIMEOUT_MS)
    }

    private fun cancelTimers() {
        mainHandler.removeCallbacks(probeRunnable)
        mainHandler.removeCallbacks(watchdogRunnable)
    }

    /**
     * Clean cache-busting reload that clears corrupted JS chunks/ServiceWorker cache
     * while preserving all Cookies (so existing login sessions are never lost).
     */
    private fun reloadFresh(web: WebView, clearCache: Boolean, statusHint: String = "") {
        message = statusHint
        loading = true
        loadFailed = false
        pageReady = false
        loadProgress = 0.08f
        web.stopLoading()
        if (clearCache) {
            web.clearCache(true)
            web.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        }
        startLoadWatchers()
        val current = web.url
        val target = if (!current.isNullOrBlank() && TencentPagePolicy.allows(current) && current != "about:blank") {
            current
        } else {
            TencentSession.ORIGIN
        }
        web.loadUrl(target)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createBrowser(): android.view.View {
        return try {
            val major = WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull()
            if (major != null && major < 100) {
                loading = false; broken = true; needsUpdate = true
                message = "手机的网页组件版本过旧，请在应用商店更新 Android System WebView 后再登录。"
                return android.widget.TextView(this)
            }
            WebView(this).apply web@{
                browser = this
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(if (isDarkMode) 0xFF141416.toInt() else 0xFFFFFFFF.toInt())

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                @Suppress("DEPRECATION")
                settings.databaseEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(false)
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.mediaPlaybackRequiresUserGesture = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.userAgentString = resolveCompatibleUserAgent()

                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(this@web, true)
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val uri = request.url
                        val raw = uri.toString()
                        if (raw == "about:blank" || TencentPagePolicy.allows(raw)) return false
                        val scheme = uri.scheme?.lowercase().orEmpty()
                        if (request.hasGesture() && scheme == "weixin") {
                            try { startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.tencent.mm")) }
                            catch (_: ActivityNotFoundException) { message = "本机没有微信，请使用网页提供的其他登录方式" }
                            catch (_: SecurityException) { message = "系统未允许打开微信，请使用网页登录" }
                        } else if (request.hasGesture() && scheme in setOf("wtloginmqq", "mqq", "mqqapi", "mqqwpa")) {
                            try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            catch (_: ActivityNotFoundException) { message = "本机未安装 QQ，请使用手机号或网页登录" }
                            catch (_: SecurityException) { message = "系统未允许打开 QQ，请使用网页登录" }
                        } else {
                            message = "该跳转无法在此打开，请使用当前腾讯网页中的登录方式"
                        }
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        if (url == "about:blank") return
                        if (!TencentPagePolicy.allows(url)) {
                            view.stopLoading()
                            message = "已停止打开非腾讯登录页面"
                            return
                        }
                        host = Uri.parse(url).host.orEmpty()
                        loading = true
                        startLoadWatchers()
                    }

                    override fun onPageCommitVisible(view: WebView, url: String) {
                        // Trigger an immediate DOM readiness probe as soon as Chromium commits pixels
                        mainHandler.removeCallbacks(probeRunnable)
                        mainHandler.postDelayed(probeRunnable, 200L)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        if (url == "about:blank") return
                        loading = false
                        // Do NOT mark pageReady blindly here — Next.js SPA may still be hydrating chunks!
                        // Schedule fast DOM check; if a critical JS chunk failed earlier, self-heal immediately.
                        if (subresourceJsFailed && !pageReady && autoRetryCount < MAX_AUTO_RETRIES) {
                            autoRetryCount++
                            reloadFresh(view, clearCache = true, statusHint = "检测到页面脚本加载异常，正在自动恢复…")
                            return
                        }
                        mainHandler.removeCallbacks(probeRunnable)
                        mainHandler.postDelayed(probeRunnable, 150L)
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        val reqUrl = request.url?.toString().orEmpty()
                        if (request.isForMainFrame) {
                            loading = false
                            if (autoRetryCount < MAX_AUTO_RETRIES) {
                                autoRetryCount++
                                mainHandler.postDelayed({
                                    if (!isFinishing && !isDestroyed && !pageReady) {
                                        reloadFresh(view, clearCache = true, statusHint = "连接波动，正在自动重试（第 $autoRetryCount 次）…")
                                    }
                                }, 600L)
                            } else {
                                loadFailed = true
                                message = "腾讯网页加载失败，请检查网络后点击「重新加载」"
                            }
                        } else if (reqUrl.contains(".js") && reqUrl.contains("yuanbao")) {
                            subresourceJsFailed = true
                        }
                    }

                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                        val reqUrl = request.url?.toString().orEmpty()
                        if (request.isForMainFrame) {
                            loading = false
                            if (errorResponse.statusCode >= 500 && autoRetryCount < MAX_AUTO_RETRIES) {
                                autoRetryCount++
                                reloadFresh(view, clearCache = true, statusHint = "腾讯服务响应异常，正在自动重试…")
                            } else {
                                loadFailed = true
                                message = "腾讯网页暂不可用（HTTP ${errorResponse.statusCode}）"
                            }
                        } else if (errorResponse.statusCode >= 400 && reqUrl.contains(".js") && reqUrl.contains("yuanbao")) {
                            subresourceJsFailed = true
                        }
                    }

                    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                        handler.cancel()
                        loading = false
                        loadFailed = true
                        cancelTimers()
                        message = "网页证书校验失败，已停止连接，请检查手机时间和网络"
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        cancelTimers()
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.destroy()
                        browser = null
                        broken = true
                        loading = false
                        pageReady = false
                        message = "系统网页进程已退出，请点击「重新加载」"
                        return true
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        loadProgress = (newProgress / 100f).coerceIn(0f, 1f)
                        if (newProgress >= 90 && !pageReady) {
                            mainHandler.removeCallbacks(probeRunnable)
                            mainHandler.postDelayed(probeRunnable, 150L)
                        }
                    }
                }

                // Clear stale HTTP cache on initial open if previous run left corrupt Next.js chunk cache
                // (never touches Cookies or login session!)
                clearCache(false)
                startLoadWatchers()
                loadUrl(TencentSession.ORIGIN)
            }
        } catch (_: android.util.AndroidRuntimeException) {
            loading = false; broken = true; message = "系统网页组件不可用，请更新 Android System WebView 后重试"
            android.widget.TextView(this)
        }
    }

    private fun complete() {
        val view = browser ?: return
        val cookies = CookieManager.getInstance().getCookie(TencentSession.ORIGIN)
        if (cookies.isNullOrBlank()) {
            message = "尚未取得网页会话，请先在腾讯页面完成登录"
            return
        }
        CookieManager.getInstance().flush()
        graph.tencentSession.enable(view.settings.userAgentString)
        setResult(RESULT_OK)
        finish()
    }

    private fun updateBrowser() {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.webview"))) }
        catch (_: ActivityNotFoundException) { message = "请在手机应用商店搜索 Android System WebView，或检查系统更新" }
        catch (_: SecurityException) { message = "系统未允许打开应用商店，请手动检查网页组件更新" }
    }

    override fun onResume() {
        super.onResume()
        browser?.onResume()
        if (!pageReady && !broken && browser != null) {
            mainHandler.removeCallbacks(probeRunnable)
            mainHandler.postDelayed(probeRunnable, 250L)
        }
    }

    override fun onPause() {
        super.onPause()
        browser?.onPause()
    }

    override fun onDestroy() {
        cancelTimers()
        browser?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.destroy()
        }
        browser = null
        super.onDestroy()
    }

    companion object {
        private const val DOM_POLL_INITIAL_DELAY_MS = 450L
        private const val DOM_POLL_INTERVAL_MS = 350L
        private const val SPA_WATCHDOG_TIMEOUT_MS = 7500L
        private const val MAX_AUTO_RETRIES = 2

        // Read-only DOM hydration check (never reads cookies, credentials, or user input).
        // Verifies visible non-empty text AND at least one visible interactive element (prevents
        // dismissing the loading veil on an empty white shell or empty dark modal backdrop).
        private const val DOM_READY_CHECK_JS =
            "(function(){try{var b=document.body;if(!b)return'empty';var t=(b.innerText||'').replace(/\\s+/g,'').length;if(t<8)return'waiting';var els=document.querySelectorAll('input,button,textarea,a[href],iframe');var vis=0;for(var i=0;i<els.length;i++){var el=els[i];var r=el.getBoundingClientRect();if(r.width>24&&r.height>16){var s=window.getComputedStyle(el);if(s.visibility!=='hidden'&&s.display!=='none'&&parseFloat(s.opacity||'1')>0.1){vis++;break;}}}return vis>0?'ready':'waiting';}catch(e){return'waiting';}})()"
    }
}

@Composable
private fun OverlayFade(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        content = content,
    )
}
