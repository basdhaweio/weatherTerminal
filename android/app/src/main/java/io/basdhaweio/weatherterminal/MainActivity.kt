package io.basdhaweio.weatherterminal

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader

// The dashboard is loaded live from GitHub Pages so pushes to the repo reach
// the app without an APK update; the copy bundled in assets is the offline
// fallback.
private const val LIVE_HOST = "basdhaweio.github.io"
private const val LIVE_URL = "https://$LIVE_HOST/weatherTerminal/"
private const val FALLBACK_URL =
    "https://appassets.androidplatform.net/assets/index.html"

private val IN_APP_HOSTS = setOf(LIVE_HOST, "appassets.androidplatform.net")

class MainActivity : ComponentActivity() {

    private lateinit var webView: WebView

    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        pendingGeoCallback?.invoke(pendingGeoOrigin, granted, granted)
        pendingGeoCallback = null
        pendingGeoOrigin = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.parseColor("#090B0F")
        window.navigationBarColor = Color.parseColor("#090B0F")

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#090B0F"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.setGeolocationEnabled(true)
            settings.mediaPlaybackRequiresUserGesture = true

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? =
                    assetLoader.shouldInterceptRequest(request.url)

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    if (!request.isForMainFrame) return false
                    val url = request.url
                    if (url.host in IN_APP_HOSTS) return false
                    return openExternally(url)
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    fallBackIfLiveFailed(view, request)
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    fallBackIfLiveFailed(view, request)
                }

                private fun fallBackIfLiveFailed(
                    view: WebView,
                    request: WebResourceRequest
                ) {
                    if (request.isForMainFrame && request.url.host == LIVE_HOST) {
                        view.loadUrl(FALLBACK_URL)
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onGeolocationPermissionsShowPrompt(
                    origin: String,
                    callback: GeolocationPermissions.Callback
                ) {
                    if (hasLocationPermission()) {
                        callback.invoke(origin, true, true)
                    } else {
                        pendingGeoOrigin = origin
                        pendingGeoCallback = callback
                        locationPermissionRequest.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }
            }
        }

        // WebView ignores its own padding, so wrap it in a container and pad
        // that instead. Target SDK 35 draws edge-to-edge; keep the page clear
        // of the status bar / camera cutout and the gesture bar, with a
        // generous extra top margin and floors in case insets under-report.
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#090B0F"))
            addView(
                webView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        setContentView(root)

        val density = resources.displayMetrics.density
        val extraTopPx = (16 * density).toInt()
        val minTopPx = (56 * density).toInt()
        val minBottomPx = (16 * density).toInt()
        root.setPadding(0, minTopPx, 0, minBottomPx)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout()
            )
            val top = maxOf(bars.top + extraTopPx, minTopPx)
            view.setPadding(bars.left, top, bars.right, maxOf(bars.bottom, minBottomPx))
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(root)

        onBackPressedDispatcher.addCallback(this) {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                finish()
            }
        }

        if (savedInstanceState == null) {
            webView.loadUrl(LIVE_URL)
            // Surface the running version so sideload updates are verifiable.
            val info = packageManager.getPackageInfo(packageName, 0)
            Toast.makeText(
                this,
                "Weather Terminal v${info.versionName} (build ${info.longVersionCode})",
                Toast.LENGTH_LONG
            ).show()
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    private fun openExternally(url: Uri): Boolean = try {
        startActivity(Intent(Intent.ACTION_VIEW, url))
        true
    } catch (_: Exception) {
        false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        pendingGeoCallback?.invoke(pendingGeoOrigin, false, false)
        pendingGeoCallback = null
        webView.destroy()
        super.onDestroy()
    }
}
