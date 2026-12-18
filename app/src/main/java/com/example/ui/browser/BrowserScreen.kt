package com.example.ui.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.BrowserDetectedMedia
import com.example.data.model.ExtractedMedia
import com.example.data.model.MediaKind
import com.example.data.model.PlaylistEntry
import com.example.data.model.StreamOption
import com.example.storage.StorageManagerHelper
import com.example.ui.downloader.ExtractionResultSheet
import com.example.ui.viewmodel.AnalysisUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SocialPortalItem(
    val name: String,
    val url: String,
    val subtitle: String,
    val accent: Color,
    val icon: ImageVector
)

private val SOCIAL_PORTALS = listOf(
    SocialPortalItem("YouTube", "https://m.youtube.com", "Videos & Playlists", Color(0xFFFF0033), Icons.Rounded.SmartDisplay),
    SocialPortalItem("Facebook", "https://m.facebook.com", "Reels & Watch", Color(0xFF1877F2), Icons.Rounded.Public),
    SocialPortalItem("Instagram", "https://www.instagram.com", "Reels, Stories & Photos", Color(0xFFE4405F), Icons.Rounded.CameraAlt),
    SocialPortalItem("TikTok", "https://www.tiktok.com", "Short Videos", Color(0xFF14B8A6), Icons.Rounded.MusicNote),
    SocialPortalItem("X / Twitter", "https://x.com", "Videos & GIFs", Color(0xFF38BDF8), Icons.Rounded.Forum),
    SocialPortalItem("Threads", "https://www.threads.net", "Posts & Clips", Color(0xFFA855F7), Icons.Rounded.Forum),
    SocialPortalItem("Vimeo", "https://vimeo.com", "HD Creator Video", Color(0xFF0EA5E9), Icons.Rounded.VideoLibrary),
    SocialPortalItem("Dailymotion", "https://www.dailymotion.com", "Shows & Clips", Color(0xFF2563EB), Icons.Rounded.PlayCircle),
    SocialPortalItem("Reddit", "https://www.reddit.com", "Communities & Video", Color(0xFFFF4500), Icons.Rounded.Public),
    SocialPortalItem("Pinterest", "https://www.pinterest.com", "Photos & Idea Pins", Color(0xFFE60023), Icons.Rounded.Image),
    SocialPortalItem("Likee", "https://likee.video", "Short Video", Color(0xFFEC4899), Icons.Rounded.PlayCircle),
    SocialPortalItem("SnackVideo", "https://www.snackvideo.com", "Trending Clips", Color(0xFFF59E0B), Icons.Rounded.Movie),
    SocialPortalItem("SoundCloud", "https://m.soundcloud.com", "Music & Audio", Color(0xFFFF5500), Icons.Rounded.AudioFile),
    SocialPortalItem("Archive.org", "https://archive.org/details/movies", "Public Cinema", Color(0xFF10B981), Icons.Rounded.VideoLibrary),
    SocialPortalItem("Google", "https://www.google.com", "Web Search", Color(0xFF3B82F6), Icons.Rounded.Language)
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    analysisState: AnalysisUiState,
    onAnalyzeUrl: (String) -> Unit,
    onAnalyzeYoutubeJson: (String, String, Boolean) -> Unit,
    onCapturedStreamsReady: (String, String, List<BrowserDetectedMedia>) -> Unit,
    onDismissAnalysis: () -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylist: (Boolean) -> Unit,
    onDownloadStream: (ExtractedMedia, StreamOption) -> Unit,
    onDownloadPlaylist: (ExtractedMedia, List<PlaylistEntry>) -> Unit,
    onDownloadDetected: (BrowserDetectedMedia) -> Unit,
    onStreamUrl: (String, String) -> Unit,
    onOpenQueue: () -> Unit,
    onExitBrowser: () -> Unit,
    activeDownloadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var showSiteHub by remember { mutableStateOf(true) }
    var hasNavigated by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf("https://m.youtube.com") }
    var addressInput by remember { mutableStateOf("") }
    var pageTitle by remember { mutableStateOf("Sites & Browser") }
    var pageProgress by remember { mutableIntStateOf(100) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewUserAgent by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val context = LocalContext.current
    val hostView = LocalView.current
    val activity = remember(context) { context.findBrowserActivity() }

    DisposableEffect(customVideoView, activity, hostView) {
        val window = activity?.window
        if (customVideoView != null && window != null) {
            val prevOrientation = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val controller = WindowCompat.getInsetsController(window, hostView)
            val prevBehavior = controller.systemBarsBehavior
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            onDispose {
                activity.requestedOrientation = prevOrientation
                controller.systemBarsBehavior = prevBehavior
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            onDispose {}
        }
    }

    val detectedStreams = remember { mutableStateListOf<BrowserDetectedMedia>() }
    val discoveredFeedVideos = remember { mutableStateListOf<PlaylistEntry>() }
    var capturedYtJson by remember { mutableStateOf<Pair<String, String>?>(null) }
    var retriedWithYtJsonForUrl by remember { mutableStateOf<String?>(null) }
    var lastRequestedAnalyzeUrl by remember { mutableStateOf("") }

    var hiddenExtractUrl by remember { mutableStateOf<String?>(null) }
    var hiddenExtractTitle by remember { mutableStateOf("YouTube Video") }
    var hiddenExtractAttemptedUrl by remember { mutableStateOf<String?>(null) }
    val hiddenCapturedStreams = remember { mutableStateListOf<BrowserDetectedMedia>() }

    var showDetectedSheet by remember { mutableStateOf(false) }
    var showFeedPlaylistSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()

    fun notifyQueued(message: String) {
        snackbarScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "View Queue",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onOpenQueue()
            }
        }
    }

    LaunchedEffect(analysisState) {
        when (analysisState) {
            is AnalysisUiState.Loading -> {
                lastRequestedAnalyzeUrl = analysisState.url
            }
            is AnalysisUiState.Ready -> {
                hiddenExtractUrl = null
            }
            is AnalysisUiState.Error -> {
                val targetUrl = lastRequestedAnalyzeUrl.ifBlank { currentUrl }
                val ytJson = capturedYtJson
                val sameVideo = ytJson != null && (
                    ytJson.first == targetUrl ||
                        (targetUrl.contains("v=") && ytJson.first.contains(targetUrl.substringAfter("v=").substringBefore('&')))
                    )
                when {
                    sameVideo && retriedWithYtJsonForUrl != targetUrl && ytJson != null -> {
                        retriedWithYtJsonForUrl = targetUrl
                        onAnalyzeYoutubeJson(ytJson.first, ytJson.second, false)
                    }
                    (targetUrl.contains("youtube.com") || targetUrl.contains("youtu.be")) &&
                        hiddenExtractAttemptedUrl != targetUrl -> {
                        hiddenExtractAttemptedUrl = targetUrl
                        hiddenCapturedStreams.clear()
                        hiddenExtractTitle = pageTitle.ifBlank { "YouTube Video" }
                        hiddenExtractUrl = targetUrl
                        onDismissAnalysis()
                    }
                    else -> {
                        snackbarHostState.showSnackbar(analysisState.message)
                        onDismissAnalysis()
                    }
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(hiddenExtractUrl) {
        val target = hiddenExtractUrl ?: return@LaunchedEffect
        var elapsed = 0L
        while (elapsed < 7000L && hiddenExtractUrl == target) {
            delay(450L)
            elapsed += 450L
            val hasVideo = hiddenCapturedStreams.any { it.mediaKind == MediaKind.VIDEO }
            val hasAudio = hiddenCapturedStreams.any { it.mediaKind == MediaKind.AUDIO }
            if (hasVideo && hasAudio) {
                delay(250L)
                break
            }
            if (hasVideo && elapsed >= 3000L) break
        }
        if (hiddenExtractUrl == target) {
            val captured = hiddenCapturedStreams.toList()
            val title = hiddenExtractTitle
            hiddenExtractUrl = null
            if (captured.isNotEmpty()) {
                onCapturedStreamsReady(target, title, captured)
            } else {
                snackbarHostState.showSnackbar("Could not extract streams directly. Open & play the video to capture live.")
            }
        }
    }

    fun stripRangeParams(rawUrl: String): String {
        return rawUrl
            .replace(Regex("[&?](range|rn|rbuf)=[^&]+"), "")
            .replace("?&", "?")
    }

    fun addDetectedStream(url: String, hintTitle: String, mime: String, kind: MediaKind, qualityHint: String = "") {
        val clean = if (url.contains("videoplayback")) stripRangeParams(url) else url
        if (!clean.startsWith("http") || detectedStreams.any { it.url == clean }) return
        val cleanTitle = hintTitle.ifBlank {
            clean.substringBefore('?').substringAfterLast('/').ifBlank { "Captured Media" }
        }
        detectedStreams.add(
            0,
            BrowserDetectedMedia(
                url = clean,
                title = cleanTitle,
                mimeType = mime,
                mediaKind = kind,
                qualityHint = qualityHint,
                userAgent = webViewUserAgent
            )
        )
    }

    fun addFeedVideo(videoUrl: String, title: String, thumbUrl: String?) {
        if (!videoUrl.startsWith("http") || discoveredFeedVideos.any { it.pageUrl == videoUrl }) return
        discoveredFeedVideos.add(
            PlaylistEntry(
                id = "feed_${discoveredFeedVideos.size}_${videoUrl.hashCode()}",
                index = discoveredFeedVideos.size + 1,
                title = title.ifBlank { "Video #${discoveredFeedVideos.size + 1}" },
                pageUrl = videoUrl,
                thumbnailUrl = thumbUrl,
                selected = true
            )
        )
    }

    fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${android.net.Uri.encode(trimmed)}"
        }
        showSiteHub = false
        hasNavigated = true
        currentUrl = target
        addressInput = target
        detectedStreams.clear()
        discoveredFeedVideos.clear()
        capturedYtJson = null
        retriedWithYtJsonForUrl = null
        webViewRef?.loadUrl(target)
        keyboard?.hide()
    }

    BackHandler {
        when {
            customVideoView != null -> {
                customViewCallback?.onCustomViewHidden()
                customVideoView = null
                customViewCallback = null
            }
            !showSiteHub && canGoBack -> webViewRef?.goBack()
            !showSiteHub -> showSiteHub = true
            else -> onExitBrowser()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Compact Browser Bar
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onExitBrowser,
                        modifier = Modifier.testTag("browser_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Back to Files")
                    }
                    IconButton(
                        onClick = { showSiteHub = !showSiteHub },
                        modifier = Modifier.testTag("browser_hub_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = "All Social Sites",
                            tint = if (showSiteHub) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (!showSiteHub) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier.testTag("browser_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }

                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        singleLine = true,
                        placeholder = { Text("Search or paste URL") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateTo(addressInput) }),
                        trailingIcon = {
                            IconButton(onClick = { navigateTo(addressInput) }) {
                                Icon(Icons.Rounded.Search, contentDescription = "Go")
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_address_bar")
                    )

                    IconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier.testTag("browser_queue_button")
                    ) {
                        if (activeDownloadCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                        Text("$activeDownloadCount")
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = "Open Download Queue")
                            }
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = "Open Download Queue")
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("browser_menu_button")
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Browser Menu")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Social Sites") },
                                leadingIcon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showSiteHub = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Reload Page") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showSiteHub = false
                                    webViewRef?.reload()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Forward") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
                                enabled = canGoForward && !showSiteHub,
                                onClick = {
                                    menuExpanded = false
                                    webViewRef?.goForward()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("YouTube Home") },
                                leadingIcon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    navigateTo("https://m.youtube.com")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Extract Video / Playlist") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onAnalyzeUrl(currentUrl)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Download Queue") },
                                leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenQueue()
                                }
                            )
                        }
                    }
                }

                if (!showSiteHub && pageProgress < 100) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }
        }

        // Social Hub OR Live WebView
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (hasNavigated) {
                AndroidView(
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webViewUserAgent = settings.userAgentString

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onMediaUrl(url: String, kindStr: String) {
                                    val kind = if (kindStr == "audio") MediaKind.AUDIO else MediaKind.VIDEO
                                    val mime = if (kind == MediaKind.AUDIO) "audio/mp4" else "video/mp4"
                                    post { addDetectedStream(url, pageTitle, mime, kind, "HTML5") }
                                }

                                @JavascriptInterface
                                fun onFeedVideoFound(videoUrl: String, title: String, thumbUrl: String) {
                                    post { addFeedVideo(videoUrl, title, thumbUrl.ifBlank { null }) }
                                }

                                @JavascriptInterface
                                fun onVideoItemDownload(videoUrl: String, title: String) {
                                    post { onAnalyzeUrl(videoUrl) }
                                }

                                @JavascriptInterface
                                fun onYoutubePlayerJson(pageUrl: String, jsonStr: String) {
                                    if (jsonStr.length > 50) {
                                        post { capturedYtJson = pageUrl to jsonStr }
                                    }
                                }
                            },
                            "FluxSniffer"
                        )

                        setDownloadListener { url, ua, _, mimetype, _ ->
                            val fileName = url.substringBefore('?').substringAfterLast('/')
                                .ifBlank { "browser_download" }
                            val resolvedMime = mimetype ?: StorageManagerHelper.guessMimeType(fileName)
                            if (!resolvedMime.contains("text/html", true)) {
                                val kind = StorageManagerHelper.classifyMediaKind(fileName, resolvedMime)
                                onDownloadDetected(
                                    BrowserDetectedMedia(
                                        url = url,
                                        title = fileName,
                                        mimeType = resolvedMime,
                                        mediaKind = kind,
                                        userAgent = ua ?: webViewUserAgent
                                    )
                                )
                                notifyQueued("Queued: $fileName")
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) pageTitle = title
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                if (customVideoView != null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                customVideoView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                customVideoView = null
                                customViewCallback?.onCustomViewHidden()
                                customViewCallback = null
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url != null) {
                                    currentUrl = url
                                    addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                view?.evaluateJavascript(SNAPTUBE_OVERLAY_JS, null)
view?.evaluateJavascript("(function(){if(window.__sm)return;window.__sm=1;var st=document.createElement('style');st.textContent='.ad-showing .ytp-ad-overlay-container,ytd-ad-slot-renderer,ytm-promoted-sparkles-web-renderer,ytm-companion-ad-renderer,.ytp-ad-module,.video-ads,ytd-promoted-sparkles-web-renderer,#masthead-ad{display:none!important}';document.head.appendChild(st);setInterval(function(){var b=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');if(b)b.click();var v=document.querySelector('video');var p=document.querySelector('.html5-video-player');if(v&&p&&p.classList.contains('ad-showing')&&isFinite(v.duration)){v.muted=true;v.currentTime=v.duration;}},400);})()", null)
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString().orEmpty()
                                val adHosts = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google", "/pagead/", "/api/stats/ads", "ad.youtube", "adsystem", "adnxs.com", "taboola.com", "outbrain.com", "popads", "propellerads", "exoclick", "adsterra")
                                if (adHosts.any { reqUrl.contains(it, true) }) {
                                    return WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                                }
                                val lower = reqUrl.lowercase()
                                val path = lower.substringBefore('?')

                                // Skip static web assets immediately for faster page load & playback
                                if (path.endsWith(".js") || path.endsWith(".css") ||
                                    path.endsWith(".png") || path.endsWith(".jpg") ||
                                    path.endsWith(".jpeg") || path.endsWith(".webp") ||
                                    path.endsWith(".svg") || path.endsWith(".woff") ||
                                    path.endsWith(".woff2") || path.endsWith(".ico") ||
                                    path.endsWith(".json") || path.endsWith(".gif")
                                ) {
                                    return null
                                }

                                val isSabrOrUmp = lower.contains("sabr=1") || lower.contains("ump=1")
                                val isYtVideoPlayback = !isSabrOrUmp && lower.contains("videoplayback") &&
                                    (lower.contains("mime=video") || lower.contains("mime%3dvideo"))
                                val isYtAudioPlayback = !isSabrOrUmp && lower.contains("videoplayback") &&
                                    (lower.contains("mime=audio") || lower.contains("mime%3daudio"))

                                when {
                                    isYtVideoPlayback -> post {
                                        addDetectedStream(reqUrl, pageTitle, "video/mp4", MediaKind.VIDEO, "Video Stream")
                                    }
                                    isYtAudioPlayback -> post {
                                        addDetectedStream(reqUrl, "$pageTitle (Audio)", "audio/mp4", MediaKind.AUDIO, "Audio Stream")
                                    }
                                    path.endsWith(".mp4") || path.endsWith(".m3u8") ||
                                        path.endsWith(".webm") || path.endsWith(".mkv") ||
                                        lower.contains(".mp4?") || lower.contains(".m3u8?") -> post {
                                        addDetectedStream(reqUrl, pageTitle, "video/mp4", MediaKind.VIDEO, "Direct Stream")
                                    }
                                    path.endsWith(".mp3") || path.endsWith(".m4a") ||
                                        path.endsWith(".aac") || lower.contains(".mp3?") || lower.contains(".m4a?") -> post {
                                        addDetectedStream(reqUrl, pageTitle, "audio/mp4", MediaKind.AUDIO, "Audio")
                                    }
                                }
                                return null
                            }
                        }

                        webViewRef = this
                        loadUrl(currentUrl)
                    }
                },
                onRelease = { wv ->
                    wv.stopLoading()
                    wv.destroy()
                    if (webViewRef === wv) webViewRef = null
                },
                modifier = Modifier.fillMaxSize()
            )
            }

            // Social Sites Hub Overlay when active
            if (showSiteHub) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Social Media & Video Sites",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tap any platform to browse and download videos, audio, photos, or playlists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(SOCIAL_PORTALS, key = { it.url }) { site ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { navigateTo(site.url) }
                                        .testTag("portal_${site.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(site.accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = site.icon,
                                                contentDescription = site.name,
                                                tint = site.accent,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Text(
                                            text = site.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = site.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Download Controls (only when browsing a page)
            if (!showSiteHub) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (discoveredFeedVideos.size > 1) {
                        SmallFloatingActionButton(
                            onClick = { showFeedPlaylistSheet = true },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("browser_playlist_fab")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.PlaylistPlay, contentDescription = "Batch Download Playlist")
                                Text(
                                    text = "Playlist (${discoveredFeedVideos.size})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    val isBusyExtracting = analysisState is AnalysisUiState.Loading || hiddenExtractUrl != null
                    androidx.compose.material3.SmallFloatingActionButton(
                        onClick = {
                            val isWatchPage = currentUrl.contains("watch?v=") ||
                                currentUrl.contains("/shorts/") ||
                                currentUrl.contains("/reel/") ||
                                currentUrl.contains("/videos/") ||
                                currentUrl.contains("vimeo.com/")
                            when {
                                isBusyExtracting -> Unit
                                isWatchPage -> onAnalyzeUrl(currentUrl)
                                detectedStreams.isNotEmpty() -> showDetectedSheet = true
                                else -> onAnalyzeUrl(currentUrl)
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("browser_detect_fab")
                    ) {
                        if (isBusyExtracting) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                            }
                    }
                }
            }

            if (hiddenExtractUrl != null) {
                val targetToLoad = hiddenExtractUrl!!
                AndroidView(
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webViewUserAgent = settings.userAgentString
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onHiddenYtJson(urlStr: String, jsonStr: String, vidTitle: String) {
                                        post {
                                            if (vidTitle.isNotBlank()) hiddenExtractTitle = vidTitle
                                            if (jsonStr.contains("\"streamingData\"") && jsonStr.contains("googlevideo.com")) {
                                                hiddenExtractUrl = null
                                                onAnalyzeYoutubeJson(targetToLoad, jsonStr, false)
                                            }
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onHiddenTitle(vidTitle: String) {
                                        if (vidTitle.isNotBlank()) post { hiddenExtractTitle = vidTitle }
                                    }
                                },
                                "FluxHiddenSniffer"
                            )
                            webChromeClient = object : WebChromeClient() {
                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) hiddenExtractTitle = title
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    view?.evaluateJavascript(HIDDEN_YT_EXTRACT_JS, null)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    val adHosts = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google", "/pagead/", "/api/stats/ads", "ad.youtube", "adsystem", "adnxs.com", "taboola.com", "outbrain.com", "popads", "propellerads", "exoclick", "adsterra")
                                if (adHosts.any { reqUrl.contains(it, true) }) {
                                    return WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                                }
                                val lower = reqUrl.lowercase()
                                    val isSabrOrUmp = lower.contains("sabr=1") || lower.contains("ump=1")
                                    if (!isSabrOrUmp && lower.contains("videoplayback")) {
                                        val clean = stripRangeParams(reqUrl)
                                        val isVideo = lower.contains("mime=video") || lower.contains("mime%3dvideo")
                                        val isAudio = lower.contains("mime=audio") || lower.contains("mime%3daudio")
                                        if (isVideo || isAudio) {
                                            post {
                                                if (hiddenCapturedStreams.none { it.url == clean }) {
                                                    hiddenCapturedStreams.add(
                                                        BrowserDetectedMedia(
                                                            url = clean,
                                                            title = hiddenExtractTitle,
                                                            mimeType = if (isAudio) "audio/mp4" else "video/mp4",
                                                            mediaKind = if (isAudio) MediaKind.AUDIO else MediaKind.VIDEO,
                                                            qualityHint = if (isAudio) "Audio Stream" else "Video Stream",
                                                            userAgent = webViewUserAgent
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    return null
                                }
                            }
                            loadUrl(targetToLoad)
                        }
                    },
                    update = { wv ->
                        if (wv.url != targetToLoad && targetToLoad.startsWith("http")) {
                            wv.loadUrl(targetToLoad)
                        }
                    },
                    onRelease = { wv ->
                        wv.stopLoading()
                        wv.destroy()
                    },
                    modifier = Modifier
                        .size(1.dp)
                        .alpha(0f)
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            customVideoView?.let { fsView ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { fsView },
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = {
                            customViewCallback?.onCustomViewHidden()
                            customVideoView = null
                            customViewCallback = null
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .testTag("browser_exit_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Exit Fullscreen",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    if (analysisState is AnalysisUiState.Ready) {
        ExtractionResultSheet(
            media = analysisState.media,
            onDismiss = onDismissAnalysis,
            onTogglePlaylistEntry = onTogglePlaylistEntry,
            onSelectAllPlaylist = onSelectAllPlaylist,
            onDownloadStream = { stream ->
                onDownloadStream(analysisState.media, stream)
                notifyQueued("Download started: ${analysisState.media.title}")
            },
            onDownloadPlaylist = { selected ->
                onDownloadPlaylist(analysisState.media, selected)
                notifyQueued("Queued ${selected.size} videos")
            },
            onPlayStream = { stream ->
                onDismissAnalysis()
                onStreamUrl(stream.videoUrl, analysisState.media.title)
            }
        )
    }

    if (showFeedPlaylistSheet && discoveredFeedVideos.isNotEmpty()) {
        val feedMedia = remember(discoveredFeedVideos.toList()) {
            ExtractedMedia(
                sourceUrl = currentUrl,
                title = pageTitle,
                siteName = "Page Videos (${discoveredFeedVideos.size})",
                thumbnailUrl = discoveredFeedVideos.firstOrNull()?.thumbnailUrl,
                playlistEntries = discoveredFeedVideos.toList(),
                isPlaylist = true
            )
        }
        ExtractionResultSheet(
            media = feedMedia,
            onDismiss = { showFeedPlaylistSheet = false },
            onTogglePlaylistEntry = { id ->
                val idx = discoveredFeedVideos.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    discoveredFeedVideos[idx] = discoveredFeedVideos[idx].copy(
                        selected = !discoveredFeedVideos[idx].selected
                    )
                }
            },
            onSelectAllPlaylist = { sel ->
                for (i in discoveredFeedVideos.indices) {
                    discoveredFeedVideos[i] = discoveredFeedVideos[i].copy(selected = sel)
                }
            },
            onDownloadStream = {},
            onDownloadPlaylist = { selected ->
                showFeedPlaylistSheet = false
                onDownloadPlaylist(feedMedia, selected)
                notifyQueued("Queued ${selected.size} playlist videos")
            }
        )
    }

    if (showDetectedSheet) {
        DetectedMediaSheet(
            items = detectedStreams,
            pageTitle = pageTitle,
            userAgent = webViewUserAgent,
            onDismiss = { showDetectedSheet = false },
            onDownloadMerged = { videoUrl, audioUrl ->
                showDetectedSheet = false
                val mergedStream = StreamOption(
                    id = "captured_merged_${System.currentTimeMillis()}",
                    label = "Captured HD • Video+Audio Merged (MP4)",
                    qualityRank = 1080,
                    extension = "mp4",
                    mimeType = "video/mp4",
                    videoUrl = videoUrl,
                    audioUrl = audioUrl,
                    userAgent = webViewUserAgent,
                    requiresMerge = true,
                    mediaKind = MediaKind.VIDEO
                )
                onDownloadStream(
                    ExtractedMedia(
                        sourceUrl = currentUrl,
                        title = pageTitle,
                        siteName = "Captured Stream",
                        streams = listOf(mergedStream)
                    ),
                    mergedStream
                )
                notifyQueued("Download started: $pageTitle")
            },
            onDownload = { item ->
                onDownloadDetected(item)
                showDetectedSheet = false
                notifyQueued("Download started: ${item.title}")
            },
            onAnalyzePage = {
                showDetectedSheet = false
                onAnalyzeUrl(currentUrl)
            },
            onStream = { item ->
                showDetectedSheet = false
                onStreamUrl(item.url, item.title)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetectedMediaSheet(
    items: List<BrowserDetectedMedia>,
    pageTitle: String,
    userAgent: String?,
    onDismiss: () -> Unit,
    onDownloadMerged: (String, String) -> Unit,
    onDownload: (BrowserDetectedMedia) -> Unit,
    onAnalyzePage: () -> Unit,
    onStream: (BrowserDetectedMedia) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val videoStream = items.firstOrNull { it.mediaKind == MediaKind.VIDEO }
    val audioStream = items.firstOrNull { it.mediaKind == MediaKind.AUDIO }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Captured Media (${items.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                AssistChip(
                    onClick = onAnalyzePage,
                    label = { Text("All Qualities") }
                )
            }

            if (videoStream != null && audioStream != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDownloadMerged(videoStream.url, audioStream.url) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Download Full Video + Audio (Merged MP4)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = pageTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.height(240.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items, key = { it.url }) { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDownload(item.copy(userAgent = item.userAgent ?: userAgent)) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (item.mediaKind == MediaKind.AUDIO) {
                                    Icons.Rounded.AudioFile
                                } else {
                                    Icons.Rounded.VideoFile
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.qualityHint.ifBlank { item.mediaKind.name }} • ${item.url}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onStream(item) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Stream now")
                            }
                            IconButton(onClick = { onDownload(item.copy(userAgent = item.userAgent ?: userAgent)) }) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = "Download",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val SNAPTUBE_OVERLAY_JS = """
(function() {
  if (window.__fluxObserverInstalled) return;
  window.__fluxObserverInstalled = true;
  window.__fluxSeenUrls = window.__fluxSeenUrls || {};

  function canonicalVideoKey(href) {
    try {
      var u = new URL(href, window.location.href);
      if (u.pathname.indexOf('/watch') >= 0 && u.searchParams.get('v')) {
        return u.origin + '/watch?v=' + u.searchParams.get('v');
      }
      return u.origin + u.pathname;
    } catch (e) {
      return href.split('&')[0];
    }
  }

  function scanMedia() {
    if (window.ytInitialPlayerResponse && window.__fluxLastYtUrl !== window.location.href) {
      try {
        window.__fluxLastYtUrl = window.location.href;
        FluxSniffer.onYoutubePlayerJson(window.location.href, JSON.stringify(window.ytInitialPlayerResponse));
      } catch (e) {}
    }

    document.querySelectorAll('video, video source').forEach(function(el) {
      var s = el.currentSrc || el.src;
      if (s && s.indexOf('http') === 0) FluxSniffer.onMediaUrl(s, 'video');
    });
    document.querySelectorAll('audio, audio source').forEach(function(el) {
      var s = el.currentSrc || el.src;
      if (s && s.indexOf('http') === 0) FluxSniffer.onMediaUrl(s, 'audio');
    });

    // Pass 1: Prefer thumbnail links containing an <img> so only ONE button attaches per video card!
    var allLinks = Array.prototype.slice.call(
      document.querySelectorAll('a[href*="/watch?v="], a[href*="/shorts/"], a[href*="/reel/"], a[href*="/videos/"], a[href*="/video/"]')
    );
    allLinks.sort(function(a, b) {
      var aImg = a.querySelector('img') ? 0 : 1;
      var bImg = b.querySelector('img') ? 0 : 1;
      return aImg - bImg;
    });

    allLinks.forEach(function(a) {
      var href = a.href;
      if (!href || a.getAttribute('data-flux-dl')) return;
      var key = canonicalVideoKey(href);
      if (window.__fluxSeenUrls[key]) return;

      var hasImg = !!a.querySelector('img');
      var rect = a.getBoundingClientRect();
      if (rect.width < 96 || rect.height < 64) return;
      if (!hasImg && rect.height < 110) return;

      window.__fluxSeenUrls[key] = true;
      a.setAttribute('data-flux-dl', '1');

      var cardTitle = (a.getAttribute('aria-label') || a.innerText || document.title || 'Video').trim().slice(0, 80);
      var img = a.querySelector('img');
      var thumb = img ? (img.src || '') : '';
      FluxSniffer.onFeedVideoFound(key, cardTitle, thumb);

      if (getComputedStyle(a).position === 'static') {
        a.style.position = 'relative';
      }
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.innerText = '⬇ Download';
      btn.style.cssText = 'position:absolute;right:6px;bottom:6px;z-index:9999;background:rgba(0,212,255,0.94);color:#06101B;border:none;border-radius:14px;padding:4px 9px;font-size:11px;font-weight:700;box-shadow:0 2px 6px rgba(0,0,0,0.45);cursor:pointer;';
      btn.addEventListener('click', function(ev) {
        ev.preventDefault();
        ev.stopPropagation();
        FluxSniffer.onVideoItemDownload(key, cardTitle);
      }, true);
      a.appendChild(btn);
    });
  }

  scanMedia();
  var __fluxTimer = null;
  function scheduleScan() {
    if (__fluxTimer) return;
    __fluxTimer = setTimeout(function() {
      __fluxTimer = null;
      scanMedia();
    }, 450);
  }
  if (typeof MutationObserver !== 'undefined' && document.body) {
    new MutationObserver(scheduleScan).observe(document.body, { childList: true, subtree: true });
  }
  setInterval(scanMedia, 5000);
})();
""".trimIndent()

private val HIDDEN_YT_EXTRACT_JS = """
(function() {
  if (window.__fluxHiddenInstalled) return;
  window.__fluxHiddenInstalled = true;
  function probe() {
    try {
      var t = (document.title || '').replace(' - YouTube', '').trim();
      if (t) FluxHiddenSniffer.onHiddenTitle(t);
      if (window.ytInitialPlayerResponse) {
        FluxHiddenSniffer.onHiddenYtJson(window.location.href, JSON.stringify(window.ytInitialPlayerResponse), t);
      }
      var v = document.querySelector('video');
      if (v) {
        v.muted = true;
        if (v.paused) {
          var p = v.play();
          if (p && p.catch) p.catch(function(){});
        }
      }
    } catch (e) {}
  }
  probe();
  setInterval(probe, 600);
})();
""".trimIndent()

private tailrec fun Context.findBrowserActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBrowserActivity()
    else -> null
}
