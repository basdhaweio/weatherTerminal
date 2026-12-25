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
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.basdhaweio.weatherterminal.data.Place
import io.basdhaweio.weatherterminal.data.Prefs
import io.basdhaweio.weatherterminal.data.WeatherRepo
import io.basdhaweio.weatherterminal.widget.Refresh
import io.basdhaweio.weatherterminal.widget.Widgets
import org.json.JSONObject

// Release builds from `main` load the dashboard live from GitHub Pages so pushes
// reach the app without an APK update; the copy bundled in assets is the offline
// fallback. Branch and local builds open the bundled copy directly.
private const val LIVE_HOST = "basdhaweio.github.io"
private const val LIVE_URL = "https://$LIVE_HOST/weatherTerminal/"
private const val ASSET_HOST = "appassets.androidplatform.net"
private const val FALLBACK_URL = "https://$ASSET_HOST/assets/index.html"

private val IN_APP_HOSTS = setOf(LIVE_HOST, ASSET_HOST)

// Public NASA/NOAA feeds that send no CORS header, so a web page cannot read
// them. The app fetches them natively and hands them to the dashboard.
private val CORS_PROXY_HOSTS = setOf("ssd-api.jpl.nasa.gov", "www.nhc.noaa.gov")

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TAB = "tab"
        private val TABS = setOf("local", "regional", "events", "space", "sky")
    }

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

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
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
                    assetLoader.shouldInterceptRequest(request.url) ?: corsProxy(request)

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

        // The dashboard reports its location and units here so the home-screen
        // widgets follow it. Only our own pages may talk to this channel —
        // embedded third-party frames cannot.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(
                webView, "WeatherTerminalNative",
                setOf("https://$LIVE_HOST", "https://$ASSET_HOST")
            ) { _, message, _, isMainFrame, _ ->
                if (isMainFrame) onDashboardMessage(message.data)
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
            webView.loadUrl(startUrl(intent))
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

    /** A widget row can open a specific tab (the dashboard reads `#tab=`). */
    private fun startUrl(intent: Intent?): String {
        val base = if (BuildConfig.BUNDLED_DASHBOARD) FALLBACK_URL else LIVE_URL
        val tab = intent?.getStringExtra(EXTRA_TAB)?.takeIf { it in TABS }
        return if (tab != null) "$base#tab=$tab" else base
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tab = intent.getStringExtra(EXTRA_TAB)?.takeIf { it in TABS } ?: return
        webView.evaluateJavascript(
            "window.setScaleTab && setScaleTab(${JSONObject.quote(tab)})", null)
    }

    override fun onResume() {
        super.onResume()
        if (Widgets.anyPlaced(this)) Refresh.ifStale(this)
        UpdateCheck.onOpen(this)   // a newer build of the app itself? offers Install / Later
    }

    private fun onDashboardMessage(data: String?) {
        try {
            val o = JSONObject(data ?: return)
            // the footer's "Check for app update"
            if (o.optString("type") == "checkUpdate") { runOnUiThread { UpdateCheck.manual(this) }; return }
            if (o.optString("type") != "prefs") return
            val lat = o.getDouble("lat")
            val lng = o.getDouble("lng")
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return
            val changed = Prefs.savePlace(
                this,
                Place(
                    lat = lat, lng = lng,
                    name = o.optString("name").take(80),
                    useFahrenheit = o.optBoolean("useFahrenheit", true),
                    tideStation = o.optString("tideStation").takeIf { it.matches(Regex("[0-9A-Za-z]{5,10}")) },
                    tideStationName = o.optString("tideStationName").take(80).ifBlank { null },
                )
            )
            if (changed && Widgets.anyPlaced(this)) Refresh.now(this)
        } catch (_: Exception) {
            // Malformed message: ignore
        }
    }

    /** Fetch a CORS-less public feed natively and return it with the header a page needs. */
    private fun corsProxy(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        if (request.method != "GET" || url.scheme != "https" || url.host !in CORS_PROXY_HOSTS) return null
        val cors = mapOf("Access-Control-Allow-Origin" to "*")
        return try {
            val body = WeatherRepo.httpGet(url.toString(), 20000)
            WebResourceResponse("application/json", "utf-8", 200, "OK", cors, body.byteInputStream())
        } catch (e: Exception) {
            WebResourceResponse("application/json", "utf-8", 502, "Bad Gateway", cors,
                """{"message":"upstream request failed"}""".byteInputStream())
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
