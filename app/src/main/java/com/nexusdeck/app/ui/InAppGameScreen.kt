package com.nexusdeck.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.nexusdeck.app.core.engine.EmulatorJsEngine
import com.nexusdeck.app.core.engine.InAppRomLoader
import com.nexusdeck.app.core.engine.RomLoadResult
import com.nexusdeck.app.core.model.EngineConfig
import com.nexusdeck.app.core.model.GameItem
import com.nexusdeck.app.ui.components.platformBadgeColor
import com.nexusdeck.app.ui.controls.DirectionInputMode
import com.nexusdeck.app.ui.controls.HudPreferences
import com.nexusdeck.app.ui.controls.HudPreferencesStore
import com.nexusdeck.app.ui.controls.ScreenAspectMode
import com.nexusdeck.app.ui.controls.VirtualGamepad
import com.nexusdeck.app.ui.controls.VirtualGamepadInputMapper
import com.nexusdeck.app.ui.theme.NexusHudTokens
import com.nexusdeck.app.ui.theme.NexusPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * NexusDeck v1.5.0 Hybrid Pro In-Game Screen:
 * - Single-layer WebView canvas host (eliminates v1.4.0 double-HUD/double-gamepad overlap)
 * - Transparent SAF `content://` URI & local file ROM loading via [InAppRomLoader]
 * - Auto-attaches optional user-supplied 16 KiB `gba_bios.bin` from `/NexusDeck/bios/`
 * - True Immersive Fullscreen with transient swipe system bars
 * - Compact floating HUD pill with live FPS telemetry, Fast-Forward 2x, and Quick Menu drawer
 * - Physical Bluetooth/USB gamepad key bridging + automatic touch overlay hide
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppGameScreen(
    game: GameItem,
    romPath: String,
    engineConfig: EngineConfig,
    onExitToDashboard: () -> Unit,
    onLaunchExternalEmulator: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hudPrefsStore = remember(context) { HudPreferencesStore(context) }

    var hudPrefs by remember { mutableStateOf(hudPrefsStore.load()) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showQuickMenu by remember { mutableStateOf(false) }
    var isHudVisible by remember { mutableStateOf(true) }
    var isPaused by remember { mutableStateOf(false) }
    var isFastForward by remember { mutableStateOf(false) }
    var liveFps by remember { mutableIntStateOf(0) }
    var coreStatusMessage by remember { mutableStateOf("") }
    var isCoreRunning by remember { mutableStateOf(false) }

    var romError by remember { mutableStateOf<String?>(null) }
    var romLoading by remember { mutableStateOf(true) }
    var romInjected by remember { mutableStateOf(false) }
    var injectionStarted by remember { mutableStateOf(false) }
    var isPhysicalGamepadConnected by remember {
        mutableStateOf(VirtualGamepadInputMapper.isPhysicalGamepadConnected())
    }

    val webViewHolder = remember { mutableStateOf<WebView?>(null) }
    val pressedDirections = remember { mutableStateOf<Set<Int>>(emptySet()) }

    fun updateHudPrefs(transform: (HudPreferences) -> HudPreferences): HudPreferences {
        val next = transform(hudPrefs).normalized()
        hudPrefs = next
        hudPrefsStore.save(next)
        return next
    }

    fun js(script: String) {
        webViewHolder.value?.evaluateJavascript(script, null)
    }

    fun jsKey(gbaIndex: Int, down: Boolean) {
        if (gbaIndex < 0) return
        val call = if (down) "keyDown" else "keyUp"
        js("if(window.NexusIodine){window.NexusIodine.$call($gbaIndex)}")
    }

    fun releaseAllKeys() {
        pressedDirections.value = emptySet()
        js("if(window.NexusIodine&&window.NexusIodine.releaseAllKeys){window.NexusIodine.releaseAllKeys()}")
    }

    fun applyDirections(next: Set<Int>) {
        val current = pressedDirections.value
        if (current == next) return
        (current - next).forEach { jsKey(it, down = false) }
        (next - current).forEach { jsKey(it, down = true) }
        pressedDirections.value = next
    }

    fun applyDisplayPrefsToWebView(prefs: HudPreferences) {
        js("if(window.NexusIodine){window.NexusIodine.setDisplayMode('${prefs.aspectMode.jsModeKey}');window.NexusIodine.setScanlines(${prefs.scanlinesEnabled});}")
    }

    fun injectRom(webView: WebView) {
        if (injectionStarted) return
        injectionStarted = true
        scope.launch {
            val result = InAppRomLoader.loadRom(context, romPath)
            val bytes = when (result) {
                is RomLoadResult.Error -> {
                    romError = result.message
                    romLoading = false
                    return@launch
                }
                is RomLoadResult.Success -> result.bytes
            }

            // Optional user-supplied 16 KiB GBA BIOS (never bundled)
            val optionalBios = InAppRomLoader.loadOptionalUserGbaBios(context)

            withContext(Dispatchers.Main) {
                webView.evaluateJavascript(
                    "(typeof window.NexusIodine !== 'undefined')",
                    ValueCallback { probe ->
                        if (probe != "true") {
                            romError = "Core IodineGBA gagal dimuat dari assets."
                            romLoading = false
                            return@ValueCallback
                        }

                        applyDisplayPrefsToWebView(hudPrefs)

                        if (optionalBios != null) {
                            val biosB64 = Base64.encodeToString(optionalBios, Base64.NO_WRAP)
                            webView.evaluateJavascript(
                                "window.NexusIodine.attachBiosBase64('$biosB64')",
                                null
                            )
                        }

                        val safeTitleLiteral = JSONObject.quote(game.title)
                        val chunkBytes = 256 * 1024
                        val totalChunks = (bytes.size + chunkBytes - 1) / chunkBytes

                        fun sendChunk(index: Int) {
                            if (index >= totalChunks) {
                                webView.evaluateJavascript(
                                    "window.NexusIodine.finishRomLoad($safeTitleLiteral)",
                                    null
                                )
                                romInjected = true
                                romLoading = false
                                return
                            }
                            val start = index * chunkBytes
                            val end = minOf(start + chunkBytes, bytes.size)
                            val b64 = Base64.encodeToString(bytes, start, end - start, Base64.NO_WRAP)
                            webView.evaluateJavascript(
                                "window.NexusIodine.appendRomChunk('$b64')",
                                ValueCallback { sendChunk(index + 1) }
                            )
                        }
                        sendChunk(0)
                    }
                )
            }
        }
    }

    // Immersive Fullscreen + Landscape lock + lifecycle pause/resume, cleanly restored on exit
    DisposableEffect(game, romPath) {
        val activity = context.findActivity()
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    releaseAllKeys()
                    if (romInjected) js("if(window.NexusIodine){window.NexusIodine.pause()}")
                }
                Lifecycle.Event.ON_RESUME -> {
                    insetsController?.hide(WindowInsetsCompat.Type.systemBars())
                    if (romInjected && !isPaused && !showQuickMenu && !showExitDialog) {
                        js("if(window.NexusIodine){window.NexusIodine.resume()}")
                    }
                }
                else -> Unit
            }
        }
        lifecycle?.addObserver(lifecycleObserver)

        // Dynamic physical gamepad hot-plug detection
        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                isPhysicalGamepadConnected = VirtualGamepadInputMapper.isPhysicalGamepadConnected()
            }
            override fun onInputDeviceRemoved(deviceId: Int) {
                isPhysicalGamepadConnected = VirtualGamepadInputMapper.isPhysicalGamepadConnected()
            }
            override fun onInputDeviceChanged(deviceId: Int) {
                isPhysicalGamepadConnected = VirtualGamepadInputMapper.isPhysicalGamepadConnected()
            }
        }
        inputManager?.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))

        onDispose {
            lifecycle?.removeObserver(lifecycleObserver)
            inputManager?.unregisterInputDeviceListener(listener)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = originalOrientation
        }
    }

    // Live telemetry polling (FPS + core status) every 1 second once ROM is injected
    LaunchedEffect(romInjected) {
        if (!romInjected) return@LaunchedEffect
        while (true) {
            delay(1000L)
            webViewHolder.value?.evaluateJavascript(
                "(window.NexusIodine && window.NexusIodine.getStatus) ? window.NexusIodine.getStatus() : ''",
                ValueCallback { raw ->
                    if (raw.isNullOrBlank() || raw == "null") return@ValueCallback
                    runCatching {
                        val unquoted = JSONObject("{\"v\":$raw}").getString("v")
                        if (unquoted.isNotBlank()) {
                            val obj = JSONObject(unquoted)
                            liveFps = obj.optInt("fps", 0)
                            isCoreRunning = obj.optBoolean("running", false)
                            coreStatusMessage = obj.optString("status", "")
                        }
                    }
                }
            )
        }
    }

    BackHandler {
        if (showQuickMenu) {
            showQuickMenu = false
            if (!isPaused) js("if(window.NexusIodine){window.NexusIodine.resume()}")
        } else {
            releaseAllKeys()
            js("if(window.NexusIodine){window.NexusIodine.pause()}")
            showExitDialog = true
        }
    }

    val platformAccent = platformBadgeColor(game.platform)
    val shouldHideTouchGamepad = hudPrefs.autoHideOnPhysicalController && isPhysicalGamepadConnected

    LaunchedEffect(shouldHideTouchGamepad, showQuickMenu, showExitDialog) {
        if (shouldHideTouchGamepad || showQuickMenu || showExitDialog) {
            releaseAllKeys()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (showQuickMenu || showExitDialog) return@onPreviewKeyEvent false
                val gbaIndex = VirtualGamepadInputMapper.mapHardwareKeyCodeToGbaIndex(
                    keyEvent.nativeKeyEvent.keyCode
                )
                if (gbaIndex >= 0) {
                    when (keyEvent.type) {
                        KeyEventType.KeyDown -> {
                            if (keyEvent.nativeKeyEvent.repeatCount == 0) {
                                jsKey(gbaIndex, down = true)
                            }
                            true
                        }
                        KeyEventType.KeyUp -> {
                            jsKey(gbaIndex, down = false)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        // 1. Clean single-layer IodineGBA canvas host
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = true
                        allowContentAccess = true
                        allowFileAccessFromFileURLs = true
                        allowUniversalAccessFromFileURLs = true
                        mediaPlaybackRequiresUserGesture = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    setBackgroundColor(android.graphics.Color.BLACK)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            if (!romInjected) injectRom(view)
                        }
                    }
                    webViewHolder.value = this
                    loadUrl(EmulatorJsEngine.IODINE_PLAYER_URL)
                }
            },
            onRelease = { webView ->
                webView.evaluateJavascript(
                    "if(window.NexusIodine&&window.NexusIodine.destroy){window.NexusIodine.destroy()}",
                    null
                )
                webViewHolder.value = null
                webView.stopLoading()
                webView.destroy()
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Hybrid Pro Compose VirtualGamepad (D-Pad / Analog + Start/Select + Slide-Across A/B/X/Y)
        if (romError == null && !showQuickMenu) {
            VirtualGamepad(
                inputMode = hudPrefs.inputMode,
                overlayOpacity = hudPrefs.opacity,
                controlScale = hudPrefs.scale,
                hapticsEnabled = hudPrefs.hapticsEnabled,
                isHiddenForPhysicalController = shouldHideTouchGamepad,
                onJoystickMove = { x, y ->
                    applyDirections(VirtualGamepadInputMapper.mapAnalogToGbaDirections(x, y))
                },
                onDirectionsChanged = { dirs ->
                    applyDirections(dirs)
                },
                onButtonPress = { button, isPressed ->
                    jsKey(VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(button), isPressed)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // 3. BIOS / Core Notice Pill (surfaces honest status when BIOS is missing)
        if (romInjected && !isCoreRunning && coreStatusMessage.contains("BIOS", ignoreCase = true) && !showQuickMenu) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = NexusHudTokens.GlassSurfaceElevated,
                border = BorderStroke(1.dp, NexusHudTokens.StatusWarning.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = coreStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = NexusHudTokens.StatusWarning,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onLaunchExternalEmulator,
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPalette.PrimaryViolet)
                    ) {
                        Text("Buka di Engine Eksternal", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Loading / Error Overlay
        if (romLoading || romError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD905060B)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = romError ?: "Memuat ${game.title} ke IodineGBA...",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (romError != null) NexusHudTokens.StatusDanger else Color.White,
                        textAlign = TextAlign.Center
                    )
                    if (romError == null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "NexusDeck v1.5.0 • IodineGBA • Audio off • Saves in-memory",
                            style = MaterialTheme.typography.labelSmall,
                            color = NexusHudTokens.TextMuted,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(
                                onClick = onLaunchExternalEmulator,
                                border = BorderStroke(1.dp, NexusHudTokens.AccentCyan)
                            ) {
                                Text("Buka di Engine", color = NexusHudTokens.AccentCyan)
                            }
                            Button(
                                onClick = onExitToDashboard,
                                colors = ButtonDefaults.buttonColors(containerColor = NexusHudTokens.StatusDanger)
                            ) {
                                Text("Keluar", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 5. Hybrid Pro Compact Floating Top HUD Pill
        AnimatedVisibility(
            visible = isHudVisible && !showQuickMenu,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = NexusHudTokens.GlassSurface,
                border = BorderStroke(1.dp, NexusHudTokens.GlassBorder),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Quick Exit
                    IconButton(
                        onClick = {
                            releaseAllKeys()
                            js("if(window.NexusIodine){window.NexusIodine.pause()}")
                            showExitDialog = true
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Keluar Game",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Title + Live FPS Telemetry
                    Column(modifier = Modifier.widthIn(max = 175.dp)) {
                        Text(
                            text = game.title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = NexusHudTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (liveFps > 0) "$liveFps FPS" else "-- FPS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (isCoreRunning) NexusHudTokens.StatusOk else NexusHudTokens.TextMuted
                            )
                            Text(
                                text = "• ${if (shouldHideTouchGamepad) "Gamepad" else hudPrefs.inputMode.label}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = platformAccent
                            )
                        }
                    }

                    // Pause / Resume toggle
                    IconButton(
                        onClick = {
                            isPaused = !isPaused
                            if (isPaused) {
                                js("if(window.NexusIodine){window.NexusIodine.pause()}")
                            } else {
                                js("if(window.NexusIodine){window.NexusIodine.resume()}")
                            }
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (isPaused) "Lanjutkan" else "Jeda",
                            tint = if (isPaused) NexusHudTokens.StatusWarning else Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Fast-Forward 2x toggle
                    IconButton(
                        onClick = {
                            isFastForward = !isFastForward
                            val speed = if (isFastForward) 2.0 else 1.0
                            js("if(window.NexusIodine){window.NexusIodine.setSpeed($speed)}")
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = "Fast Forward 2x",
                            tint = if (isFastForward) NexusHudTokens.AccentCyan else NexusHudTokens.TextMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Quick Menu (HUD & Display Settings)
                    IconButton(
                        onClick = {
                            releaseAllKeys()
                            js("if(window.NexusIodine){window.NexusIodine.pause()}")
                            showQuickMenu = true
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Quick Menu HUD",
                            tint = NexusHudTokens.AccentCyan,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Hide HUD
                    IconButton(
                        onClick = { isHudVisible = false },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "Sembunyikan HUD",
                            tint = NexusHudTokens.TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // 6. Micro Restore Pill when HUD is hidden (Fixed icon: Tune instead of Close)
        if (!isHudVisible && !showQuickMenu) {
            Surface(
                shape = CircleShape,
                color = NexusHudTokens.GlassSurface,
                border = BorderStroke(1.dp, NexusHudTokens.GlassBorder),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .size(32.dp)
            ) {
                IconButton(
                    onClick = { isHudVisible = true },
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Tampilkan HUD",
                        tint = NexusHudTokens.AccentCyan.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // 7. Hybrid Pro Quick Menu Drawer Overlay
        if (showQuickMenu) {
            QuickMenuOverlay(
                gameTitle = game.title,
                prefs = hudPrefs,
                isPhysicalGamepadConnected = isPhysicalGamepadConnected,
                onUpdatePrefs = { updater ->
                    val prev = hudPrefs
                    val next = updateHudPrefs(updater)
                    if (prev.aspectMode != next.aspectMode || prev.scanlinesEnabled != next.scanlinesEnabled) {
                        applyDisplayPrefsToWebView(next)
                    }
                },
                onRestartRom = {
                    js("if(window.NexusIodine){window.NexusIodine.reset()}")
                    isPaused = false
                    showQuickMenu = false
                },
                onLaunchExternal = {
                    showQuickMenu = false
                    onLaunchExternalEmulator()
                },
                onResume = {
                    showQuickMenu = false
                    if (!isPaused) js("if(window.NexusIodine){window.NexusIodine.resume()}")
                },
                onRequestExit = {
                    showQuickMenu = false
                    showExitDialog = true
                }
            )
        }

        // 8. Exit Confirmation Dialog
        if (showExitDialog) {
            AlertDialog(
                onDismissRequest = {
                    showExitDialog = false
                    if (!isPaused) js("if(window.NexusIodine){window.NexusIodine.resume()}")
                },
                containerColor = NexusPalette.SurfaceCard,
                title = {
                    Text(
                        text = "Keluar dari Game?",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = "Progress sesi IodineGBA saat ini akan dihentikan. " +
                            "Saves in-app v1.5.0 hanya tersimpan di memori selama sesi berlangsung.",
                        color = NexusPalette.TextSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showExitDialog = false
                            onExitToDashboard()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NexusHudTokens.StatusDanger)
                    ) {
                        Text("Keluar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showExitDialog = false
                        if (!isPaused) js("if(window.NexusIodine){window.NexusIodine.resume()}")
                    }) {
                        Text("Lanjutkan Main", color = Color.White)
                    }
                }
            )
        }
    }
}

@Composable
private fun QuickMenuOverlay(
    gameTitle: String,
    prefs: HudPreferences,
    isPhysicalGamepadConnected: Boolean,
    onUpdatePrefs: ((HudPreferences) -> HudPreferences) -> Unit,
    onRestartRom: () -> Unit,
    onLaunchExternal: () -> Unit,
    onResume: () -> Unit,
    onRequestExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB804050A)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = NexusHudTokens.GlassSurfaceElevated,
            border = BorderStroke(1.dp, NexusHudTokens.GlassBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(min = 320.dp, max = 460.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quick Menu • HUD Pro",
                            style = MaterialTheme.typography.titleMedium,
                            color = NexusHudTokens.AccentCyan
                        )
                        Text(
                            text = gameTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = NexusHudTokens.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onResume,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPalette.PrimaryViolet)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lanjut", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = NexusHudTokens.GlassBorder)

                // Direction Input Mode (D-Pad vs Analog)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kontrol Arah", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DirectionInputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.inputMode == mode,
                                onClick = { onUpdatePrefs { it.copy(inputMode = mode) } },
                                label = { Text(mode.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NexusHudTokens.AccentCyan.copy(alpha = 0.25f),
                                    selectedLabelColor = NexusHudTokens.AccentCyan
                                )
                            )
                        }
                    }
                }

                // Aspect Ratio
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Rasio Layar", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScreenAspectMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.aspectMode == mode,
                                onClick = { onUpdatePrefs { it.copy(aspectMode = mode) } },
                                label = { Text(mode.label, fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NexusPalette.PrimaryViolet.copy(alpha = 0.35f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                // Opacity Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Transparansi Tombol", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Text("${(prefs.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = NexusHudTokens.AccentCyan)
                    }
                    Slider(
                        value = prefs.opacity,
                        onValueChange = { v -> onUpdatePrefs { it.copy(opacity = v) } },
                        valueRange = HudPreferences.MIN_OPACITY..HudPreferences.MAX_OPACITY,
                        colors = SliderDefaults.colors(
                            thumbColor = NexusHudTokens.AccentCyan,
                            activeTrackColor = NexusHudTokens.AccentCyan
                        )
                    )
                }

                // Scale Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Skala Ukuran Kontrol", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Text("${(prefs.scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = NexusHudTokens.AccentCyan)
                    }
                    Slider(
                        value = prefs.scale,
                        onValueChange = { v -> onUpdatePrefs { it.copy(scale = v) } },
                        valueRange = HudPreferences.MIN_SCALE..HudPreferences.MAX_SCALE,
                        colors = SliderDefaults.colors(
                            thumbColor = NexusPalette.SecondaryPurple,
                            activeTrackColor = NexusPalette.SecondaryPurple
                        )
                    )
                }

                // Toggles: Scanlines, Haptics, Auto-Hide Gamepad
                QuickMenuSwitchRow(
                    title = "CRT Scanlines",
                    checked = prefs.scanlinesEnabled,
                    onCheckedChange = { checked -> onUpdatePrefs { it.copy(scanlinesEnabled = checked) } }
                )
                QuickMenuSwitchRow(
                    title = "Getaran Haptik",
                    checked = prefs.hapticsEnabled,
                    onCheckedChange = { checked -> onUpdatePrefs { it.copy(hapticsEnabled = checked) } }
                )
                QuickMenuSwitchRow(
                    title = if (isPhysicalGamepadConnected) {
                        "Auto-Hide Sentuh (Gamepad Aktif)"
                    } else {
                        "Auto-Hide saat Gamepad Fisik Tersambung"
                    },
                    checked = prefs.autoHideOnPhysicalController,
                    onCheckedChange = { checked -> onUpdatePrefs { it.copy(autoHideOnPhysicalController = checked) } }
                )

                HorizontalDivider(color = NexusHudTokens.GlassBorder)

                // Footer Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRestartRom,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, NexusHudTokens.GlassBorder)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", fontSize = 11.sp, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = onLaunchExternal,
                        modifier = Modifier.weight(1.2f),
                        border = BorderStroke(1.dp, NexusHudTokens.AccentCyan.copy(alpha = 0.6f))
                    ) {
                        Text("Engine Luar", fontSize = 11.sp, color = NexusHudTokens.AccentCyan)
                    }
                    Button(
                        onClick = onRequestExit,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = NexusHudTokens.StatusDanger)
                    ) {
                        Text("Keluar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMenuSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = NexusPalette.PrimaryViolet
            )
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
