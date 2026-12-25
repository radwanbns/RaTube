package com.ycngmn.notubetv.ui.screens

import android.app.Activity
import android.content.pm.PackageManager
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.multiplatform.webview.web.LoadingState
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewState
import com.ycngmn.notubetv.R
import com.ycngmn.notubetv.ui.YoutubeVM
import com.ycngmn.notubetv.ui.components.UpdateDialog
import com.ycngmn.notubetv.utils.ExitBridge
import com.ycngmn.notubetv.utils.NetworkBridge
import com.ycngmn.notubetv.utils.fetchScripts
import com.ycngmn.notubetv.utils.getUpdate
import com.ycngmn.notubetv.utils.permHandler
import com.ycngmn.notubetv.utils.readRaw

@Composable
fun YoutubeWV(
    forceTvMode: Boolean = false,
    youtubeVM: YoutubeVM = viewModel()
) {

    val context = LocalContext.current
    val activity = context as Activity
    // Keep the TV interface on Leanback devices and use the normal responsive
    // YouTube website on phones and tablets.
    val isTv = remember(forceTvMode) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || forceTvMode
    }

    val state = rememberWebViewState(
        if (isTv) "https://www.youtube.com/tv" else "https://www.youtube.com/"
    )
    val navigator = rememberWebViewNavigator()

    val jsScript = youtubeVM.scriptData
    val updateData = youtubeVM.updateData

    val loadingState = state.loadingState
    val exitTrigger = remember { mutableStateOf(false) }

    // Translate native back-presses to 'escape' button press
    BackHandler {
        when {
            navigator.canGoBack -> navigator.navigateBack()
            isTv && state.loadingState is LoadingState.Finished ->
                navigator.evaluateJavaScript(readRaw(context, R.raw.back_bridge))
            else -> exitTrigger.value = true
        }
    }

    // Fetch scripts and updates at launch
    LaunchedEffect(Unit) {
        if (isTv) {
            youtubeVM.setScript(fetchScripts())
        }
        getUpdate(context, navigator) { update ->
            if (update != null) youtubeVM.setUpdate(update)
        }
    }

    if (isTv && loadingState == LoadingState.Finished && jsScript != null)
        navigator.evaluateJavaScript(jsScript)
    // On phones, keep navigation inside RaTube, hide the app promo, and
    // replace YouTube's header mark with RaTube branding. TV remains untouched.
    LaunchedEffect(loadingState, isTv) {
        if (!isTv && loadingState == LoadingState.Finished) {
            navigator.evaluateJavaScript(
                """
                (function() {
                  if (window.__ratubeMobileBranding) return;
                  window.__ratubeMobileBranding = true;

                  const style = document.createElement('style');
                  style.textContent = [
                    'ytmobile-topbar-logo-renderer img, ytmobile-topbar-logo-renderer yt-icon,',
                    'ytd-topbar-logo-renderer #logo-icon, ytd-topbar-logo-renderer #logo img {',
                    '  visibility: hidden !important;',
                    '}',
                    '.ratube-mobile-brand {',
                    '  display: inline-flex !important; align-items: center; gap: 5px;',
                    '  color: #e62117 !important; font-size: 20px !important;',
                    '  font-weight: 700 !important; letter-spacing: -0.5px;',
                    '  white-space: nowrap !important; visibility: visible !important;',
                    '}'
                  ].join('');
                  (document.head || document.documentElement).appendChild(style);

                  function applyRaTubeBrand() {
                    const logo = document.querySelector(
                      'ytmobile-topbar-logo-renderer a, ytd-topbar-logo-renderer #logo'
                    );
                    if (logo && !logo.querySelector('.ratube-mobile-brand')) {
                      const brand = document.createElement('span');
                      brand.className = 'ratube-mobile-brand';
                      brand.textContent = 'RaTube';
                      logo.appendChild(brand);
                    }

                    const labels = ['open in app', 'افتح التطبيق', 'فتح التطبيق'];
                    document.querySelectorAll('a, button, [role="button"]').forEach(function(el) {
                      const label = (el.innerText || el.getAttribute('aria-label') || '').trim().toLowerCase();
                      const href = (el.getAttribute('href') || '').toLowerCase();
                      const isAppLink = href.startsWith('intent://') || href.startsWith('vnd.youtube:');
                      const isPrompt = labels.some(function(value) {
                        return label === value || label.includes(value);
                      });
                      if (isAppLink || isPrompt) {
                        const target = el.closest('ytd-button-renderer, ytm-button-renderer, ytm-promo, [role="dialog"]') || el;
                        target.style.setProperty('display', 'none', 'important');
                      }
                    });
                  }

                  applyRaTubeBrand();
                  new MutationObserver(applyRaTubeBrand).observe(document.documentElement, {
                    childList: true, subtree: true, attributes: true, attributeFilter: ['href']
                  });
                })();
                """.trimIndent()
            )
        }
    }

    // If any update found, show the dialog.
    if (updateData != null) UpdateDialog(updateData, navigator)
    // If exit button is pressed, 'finish the activity' aka 'exit the app'.
    if (exitTrigger.value) activity.finish()

    // This is the loading screen
    val loading = state.loadingState as? LoadingState.Loading
    if (loading != null) SplashLoading(loading.progress)

    WebView(
        modifier = Modifier.fillMaxSize(),
        state = state,
        navigator = navigator,
        platformWebViewParams = permHandler(context),
        captureBackPresses = false,
        onCreated = { webView ->

            (activity.window).setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )

            // Set up cookies
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
            cookieManager.flush()

            state.webSettings.apply {
                // This user agent provides native like experience.
                // "PS4" for 4K. "Wired" for previews.
                if (isTv) {
                    customUserAgentString = "Mozilla/5.0 Cobalt/25 (Sony, PS4, Wired)"
                }
                isJavaScriptEnabled = true

                androidWebSettings.apply {
                    //isDebugInspectorInfoEnabled = true
                    useWideViewPort = true
                    domStorageEnabled = true
                    hideDefaultVideoPoster = true
                    mediaPlaybackRequiresUserGesture = false
                }
            }

            webView.apply {

                // Bridges the exit button click on the website to handle it natively.
                addJavascriptInterface(ExitBridge(exitTrigger), "ExitBridge")

                /*
                Youtube's content security policy doesn't allow calling fetch on
                3rd party websites (eg. SponsorBlock api). This bridge counters that
                handling the requests on the native side. */
                addJavascriptInterface(NetworkBridge(navigator), "NetworkBridge")

                // Enables hardware acceleration
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                // Set the zoom to 25% to fit the screen. Side-effect of viewport spoofing.
                if (isTv) {
                    setInitialScale(25)
                }

                // Hide scrollbars
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
            }
        }
    )
}