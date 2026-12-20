package dev.oleghikaro.kilovex.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import org.json.JSONObject

data class TappedMuscle3D(
    val partId: Int,
    val groupId: String,
    val nameRu: String,
    val funcRu: String
)

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Body3DView(
    intensities: Map<String, MuscleIntensity>,
    selectedGroupId: String?,
    isolateMode: Boolean,
    selectWholeGroup: Boolean = false,
    allowParentVerticalScroll: Boolean = false,
    initialView: String = "front",
    cameraCommand: Pair<String, Int>?, // (preset: "front"|"back"|"flip"|"reset", nonce)
    onMuscleTapped: (TappedMuscle3D) -> Unit,
    onMuscleCleared: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var isReady by remember { mutableStateOf(false) }

    val currentOnTapped by rememberUpdatedState(onMuscleTapped)
    val currentOnCleared by rememberUpdatedState(onMuscleCleared)
    val currentAllowParentVScroll by rememberUpdatedState(allowParentVerticalScroll)

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(AndroidColor.parseColor("#070A11"))
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                allowFileAccess = false
                allowContentAccess = false
                mediaPlaybackRequiresUserGesture = false
            }

            // Prevent parent ScrollView / LazyColumn from stealing 360° orbit drags.
            // When allowParentVerticalScroll is true (e.g. inside WorkoutResultsScreen), let vertical swipes scroll the page!
            var touchStartX = 0f
            var touchStartY = 0f
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        touchStartX = event.x
                        touchStartY = event.y
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (currentAllowParentVScroll) {
                            val dx = kotlin.math.abs(event.x - touchStartX)
                            val dy = kotlin.math.abs(event.y - touchStartY)
                            if (dy > dx && dy > 12f) {
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                            } else {
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            }
                        } else {
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                    val tag = "KiloVex3D"
                    when (msg.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> Log.e(tag, "${msg.message()} (${msg.lineNumber()})")
                        ConsoleMessage.MessageLevel.WARNING -> Log.w(tag, msg.message())
                        else -> Log.i(tag, msg.message())
                    }
                    return true
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
            }

            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onReady() {
                        mainHandler.post { isReady = true }
                    }

                    @JavascriptInterface
                    fun onMuscleTapped(partId: Int, groupId: String, nameRu: String, funcRu: String) {
                        mainHandler.post {
                            currentOnTapped(TappedMuscle3D(partId, groupId, nameRu, funcRu))
                        }
                    }

                    @JavascriptInterface
                    fun onMuscleCleared() {
                        mainHandler.post { currentOnCleared() }
                    }
                },
                "AndroidBridge"
            )

            loadUrl("https://appassets.androidplatform.net/assets/viewer3d/index.html")
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.destroy()
        }
    }

    // Sync heatmap intensities into GLSL uniforms
    LaunchedEffect(isReady, intensities) {
        if (!isReady) return@LaunchedEffect
        val json = JSONObject()
        for ((k, v) in intensities) {
            val level = when (v) {
                MuscleIntensity.HIGH -> 3
                MuscleIntensity.MEDIUM -> 2
                MuscleIntensity.LOW -> 1
                MuscleIntensity.NONE -> 0
            }
            json.put(k, level)
        }
        webView.evaluateJavascript("window.Kilo3D && window.Kilo3D.setHeatmap($json);", null)
    }

    // Sync clear/select state from Kotlin
    LaunchedEffect(isReady, selectedGroupId) {
        if (!isReady) return@LaunchedEffect
        if (selectedGroupId == null) {
            webView.evaluateJavascript("window.Kilo3D && window.Kilo3D.clearSelection();", null)
        }
    }

    // Sync isolate toggle
    LaunchedEffect(isReady, isolateMode) {
        if (!isReady) return@LaunchedEffect
        webView.evaluateJavascript("window.Kilo3D && window.Kilo3D.setIsolate($isolateMode);", null)
    }

    // Sync selection scope toggle (exact paired muscle vs whole group)
    LaunchedEffect(isReady, selectWholeGroup) {
        if (!isReady) return@LaunchedEffect
        webView.evaluateJavascript("window.Kilo3D && window.Kilo3D.setSelectScope($selectWholeGroup);", null)
    }

    // Trigger smooth camera preset transitions
    LaunchedEffect(isReady, initialView) {
        if (!isReady) return@LaunchedEffect
        if (initialView == "back") {
            webView.evaluateJavascript("window.Kilo3D && window.Kilo3D.setView('back');", null)
        }
    }

    LaunchedEffect(isReady, cameraCommand) {
        val cmd = cameraCommand ?: return@LaunchedEffect
        if (!isReady) return@LaunchedEffect
        webView.evaluateJavascript("window.Kilo3D && window.Kilo3D.setView('${cmd.first}');", null)
    }

    Box(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(Color(0xFF131B2B), Color(0xFF090D16), Color(0xFF04060A))
            )
        )
    ) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = !isReady,
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF131B2B), Color(0xFF05070B))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = KiloColors.Crimson
                    )
                    Text("Загрузка 3D-атласа...", color = KiloColors.TextMuted, fontSize = 12.sp)
                }
            }
        }
    }
}
