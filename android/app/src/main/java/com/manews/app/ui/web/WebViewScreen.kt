package com.manews.app.ui.web

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import com.manews.app.ui.theme.RedPrimary

/** Shows the original article inside the app. System back walks the page history first, then closes. */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    url: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var loading by remember { mutableStateOf(true) }
    var title by remember { mutableStateOf("") }
    var canGoBack by remember { mutableStateOf(false) }

    BackHandler(enabled = canGoBack) { webView?.goBack() }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                destroy()
            }
            webView = null
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = title.ifBlank { Uri.parse(url).host ?: url },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            val current = webView?.url ?: url
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current)))
                            }
                        }) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = "Mở bằng trình duyệt")
                        }
                    }
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (loading) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = RedPrimary
                        )
                    }
                }
            }
        }
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val scheme = request.url.scheme
                            // Stay in-app for web pages; hand other schemes (mailto:, tel:, app links) to the system
                            if (scheme == "http" || scheme == "https") return false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                            return true
                        }

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            loading = true
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            loading = false
                            canGoBack = view.canGoBack()
                            // Banners often appear a moment after load, so retry a couple of times
                            dismissCookieBanners(view)
                            view.postDelayed({ dismissCookieBanners(view) }, 1500)
                            view.postDelayed({ dismissCookieBanners(view) }, 4000)
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress / 100f
                            loading = newProgress < 100
                        }

                        override fun onReceivedTitle(view: WebView, t: String?) {
                            title = t.orEmpty()
                        }
                    }
                    loadUrl(url)
                    webView = this
                }
            }
        )
    }
}

private fun dismissCookieBanners(view: WebView) {
    if (!view.isAttachedToWindow) return
    runCatching { view.evaluateJavascript(COOKIE_BANNER_JS, null) }
}

/**
 * Prefers the privacy-friendly route: click a "reject / necessary only" button when one exists,
 * otherwise just hide the banner (known consent widgets, then any fixed/sticky box that is mostly a cookie notice).
 * It never clicks "accept".
 */
private const val COOKIE_BANNER_JS = """
(function () {
  try {
    var rejectRe = /^(reject all|reject|decline|deny|refuse|only necessary|necessary only|essential only|disagree|từ chối|только необходимые|отклонить)/i;
    document.querySelectorAll('button, a[role=button], [role=button]').forEach(function (b) {
      var t = (b.innerText || '').trim();
      if (t && t.length < 40 && rejectRe.test(t)) { try { b.click(); } catch (e) {} }
    });
    var sels = ['#onetrust-banner-sdk', '#onetrust-consent-sdk', '#CybotCookiebotDialog', '.cc-window',
      '.cookie-banner', '.cookie-notice', '#cookie-banner', '#cookieconsent', '.fc-consent-root',
      '#didomi-host', '#qc-cmp2-container', '[id^=sp_message_container]', '.truste_box_overlay',
      '[id*="cookie-banner" i]', '[class*="cookie-banner" i]', '[id*="cookie-consent" i]',
      '[class*="cookie-consent" i]', '[class*="cookie-notice" i]', '[class*="cookies-notice" i]'];
    var hidden = false;
    function hide(e) { e.style.setProperty('display', 'none', 'important'); hidden = true; }
    sels.forEach(function (s) { document.querySelectorAll(s).forEach(hide); });
    var re = /cookie|cookies|куки/i;
    document.querySelectorAll('div, section, aside, footer, dialog').forEach(function (e) {
      var txt = e.innerText || '';
      if (txt.length < 20 || txt.length > 500 || !re.test(txt)) return;
      var pos = getComputedStyle(e).position;
      if (pos === 'fixed' || pos === 'sticky') hide(e);
    });
    if (hidden) {
      document.body.style.setProperty('overflow', 'auto', 'important');
      document.documentElement.style.setProperty('overflow', 'auto', 'important');
    }
  } catch (e) {}
})();
"""
