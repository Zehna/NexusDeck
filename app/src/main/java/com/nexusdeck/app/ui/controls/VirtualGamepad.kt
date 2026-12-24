package com.nexusdeck.app.ui.controls

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexusdeck.app.core.engine.EmulatorJsEngine
import com.nexusdeck.app.ui.theme.NexusHudTokens
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class VirtualGamepadButton(val label: String, val accentColor: Color) {
    A("A", NexusHudTokens.ButtonA),
    B("B", NexusHudTokens.ButtonB),
    X("X", NexusHudTokens.ButtonX),
    Y("Y", NexusHudTokens.ButtonY),
    L1("L", NexusHudTokens.ButtonShoulder),
    R1("R", NexusHudTokens.ButtonShoulder),
    SELECT("SELECT", NexusHudTokens.ButtonSystem),
    START("START", NexusHudTokens.ButtonSystem)
}

/**
 * Hybrid Pro Virtual Gamepad overlay (v1.5.0):
 * - Toggleable 8-way precision D-Pad or Analog Stick
 * - Slide-across multitouch A/B/X/Y diamond (supports thumb roll B -> A)
 * - Dedicated START & SELECT pill triggers
 * - Dynamic opacity, control scale, haptic toggle, and auto-hide for physical gamepads
 */
@Composable
fun VirtualGamepad(
    onJoystickMove: (x: Float, y: Float) -> Unit,
    onDirectionsChanged: (Set<Int>) -> Unit = {},
    onButtonPress: (button: VirtualGamepadButton, isPressed: Boolean) -> Unit,
    onPauseMenuClick: () -> Unit = {},
    inputMode: DirectionInputMode = DirectionInputMode.DPAD,
    overlayOpacity: Float = 0.62f,
    controlScale: Float = 1.0f,
    hapticsEnabled: Boolean = true,
    isHiddenForPhysicalController: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (isHiddenForPhysicalController) return

    val clampedScale = controlScale.coerceIn(HudPreferences.MIN_SCALE, HudPreferences.MAX_SCALE)
    val clampedAlpha = overlayOpacity.coerceIn(HudPreferences.MIN_OPACITY, HudPreferences.MAX_OPACITY)

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        // Top Corners: L & R Shoulder Triggers (shifted slightly down to clear top HUD pill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShoulderTriggerButton(
                button = VirtualGamepadButton.L1,
                baseAlpha = clampedAlpha,
                scale = clampedScale,
                hapticsEnabled = hapticsEnabled,
                onPressChanged = { pressed -> onButtonPress(VirtualGamepadButton.L1, pressed) }
            )

            ShoulderTriggerButton(
                button = VirtualGamepadButton.R1,
                baseAlpha = clampedAlpha,
                scale = clampedScale,
                hapticsEnabled = hapticsEnabled,
                onPressChanged = { pressed -> onButtonPress(VirtualGamepadButton.R1, pressed) }
            )
        }

        // Bottom Left: Precision 8-Way D-Pad OR Analog Stick
        if (inputMode == DirectionInputMode.DPAD) {
            VirtualDPad(
                baseAlpha = clampedAlpha,
                padSize = (152 * clampedScale).dp,
                hapticsEnabled = hapticsEnabled,
                onDirectionsChanged = onDirectionsChanged,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 10.dp)
            )
        } else {
            VirtualAnalogStick(
                baseAlpha = clampedAlpha,
                outerSize = (148 * clampedScale).dp,
                knobSize = (60 * clampedScale).dp,
                hapticsEnabled = hapticsEnabled,
                onJoystickMove = onJoystickMove,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 10.dp)
            )
        }

        // Bottom Center: SELECT & START Pill Buttons
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SystemPillButton(
                button = VirtualGamepadButton.SELECT,
                baseAlpha = clampedAlpha,
                scale = clampedScale,
                hapticsEnabled = hapticsEnabled,
                onPressChanged = { pressed -> onButtonPress(VirtualGamepadButton.SELECT, pressed) }
            )
            SystemPillButton(
                button = VirtualGamepadButton.START,
                baseAlpha = clampedAlpha,
                scale = clampedScale,
                hapticsEnabled = hapticsEnabled,
                onPressChanged = { pressed -> onButtonPress(VirtualGamepadButton.START, pressed) }
            )
        }

        // Bottom Right: Slide-Across Multitouch Action Button Diamond (A, B, X, Y)
        ActionButtonDiamond(
            baseAlpha = clampedAlpha,
            scale = clampedScale,
            hapticsEnabled = hapticsEnabled,
            onButtonPress = onButtonPress,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 10.dp)
        )
    }
}

@Composable
fun VirtualDPad(
    baseAlpha: Float,
    padSize: Dp = 152.dp,
    hapticsEnabled: Boolean = true,
    onDirectionsChanged: (Set<Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var activeDirs by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val currentOnDirectionsChanged by rememberUpdatedState(onDirectionsChanged)

    DisposableEffect(Unit) {
        onDispose {
            if (activeDirs.isNotEmpty()) {
                activeDirs = emptySet()
                currentOnDirectionsChanged(emptySet())
            }
        }
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = if (activeDirs.isNotEmpty()) (baseAlpha + 0.30f).coerceAtMost(0.95f) else baseAlpha,
        label = "DPadAlpha"
    )

    val upIdx = EmulatorJsEngine.gbaKeyIndex("UP")
    val downIdx = EmulatorJsEngine.gbaKeyIndex("DOWN")
    val leftIdx = EmulatorJsEngine.gbaKeyIndex("LEFT")
    val rightIdx = EmulatorJsEngine.gbaKeyIndex("RIGHT")

    Box(
        modifier = modifier
            .size(padSize)
            .alpha(animatedAlpha)
            .pointerInput(padSize, hapticsEnabled) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }
                            val nextDirs = if (pressedChanges.isEmpty()) {
                                emptySet()
                            } else {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val radius = size.width / 2f
                                val merged = mutableSetOf<Int>()
                                pressedChanges.forEach { change ->
                                    change.consume()
                                    merged.addAll(
                                        VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(
                                            dx = change.position.x - center.x,
                                            dy = change.position.y - center.y,
                                            radius = radius
                                        )
                                    )
                                }
                                merged
                            }
                            if (nextDirs != activeDirs) {
                                if (hapticsEnabled && (nextDirs - activeDirs).isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                activeDirs = nextDirs
                                currentOnDirectionsChanged(nextDirs)
                            }
                        }
                    }
                } finally {
                    if (activeDirs.isNotEmpty()) {
                        activeDirs = emptySet()
                        currentOnDirectionsChanged(emptySet())
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val arm = w * 0.34f
            val offset = (w - arm) / 2f
            val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())

            // Soft radial backing ring
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x440F172A), Color(0x88090D16)),
                    center = Offset(w / 2f, h / 2f),
                    radius = w / 2f
                ),
                radius = w / 2f
            )
            drawCircle(
                color = if (activeDirs.isNotEmpty()) NexusHudTokens.GlassBorderActive else NexusHudTokens.ControlBorderIdle,
                radius = w / 2f - 1.5.dp.toPx(),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Cross bars
            drawRoundRect(
                color = NexusHudTokens.ControlFillIdle,
                topLeft = Offset(offset, w * 0.08f),
                size = Size(arm, h * 0.84f),
                cornerRadius = corner
            )
            drawRoundRect(
                color = NexusHudTokens.ControlFillIdle,
                topLeft = Offset(w * 0.08f, offset),
                size = Size(w * 0.84f, arm),
                cornerRadius = corner
            )

            // Active directional highlights
            val highlight = NexusHudTokens.AccentCyan
            if (upIdx in activeDirs) {
                drawRoundRect(
                    color = highlight,
                    topLeft = Offset(offset + 3.dp.toPx(), w * 0.09f),
                    size = Size(arm - 6.dp.toPx(), h * 0.30f),
                    cornerRadius = corner
                )
            }
            if (downIdx in activeDirs) {
                drawRoundRect(
                    color = highlight,
                    topLeft = Offset(offset + 3.dp.toPx(), h * 0.61f),
                    size = Size(arm - 6.dp.toPx(), h * 0.30f),
                    cornerRadius = corner
                )
            }
            if (leftIdx in activeDirs) {
                drawRoundRect(
                    color = highlight,
                    topLeft = Offset(w * 0.09f, offset + 3.dp.toPx()),
                    size = Size(w * 0.30f, arm - 6.dp.toPx()),
                    cornerRadius = corner
                )
            }
            if (rightIdx in activeDirs) {
                drawRoundRect(
                    color = highlight,
                    topLeft = Offset(w * 0.61f, offset + 3.dp.toPx()),
                    size = Size(w * 0.30f, arm - 6.dp.toPx()),
                    cornerRadius = corner
                )
            }

            // Center pivot dimple
            drawCircle(
                color = Color(0x55FFFFFF),
                radius = arm * 0.20f,
                center = Offset(w / 2f, h / 2f),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

@Composable
fun VirtualAnalogStick(
    baseAlpha: Float,
    onJoystickMove: (x: Float, y: Float) -> Unit,
    outerSize: Dp = 148.dp,
    knobSize: Dp = 60.dp,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val maxRadiusPx = with(density) { ((outerSize - knobSize) / 2f).toPx() }

    var knobOffsetX by remember { mutableFloatStateOf(0f) }
    var knobOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val currentOnJoystickMove by rememberUpdatedState(onJoystickMove)

    DisposableEffect(Unit) {
        onDispose {
            if (isDragging || knobOffsetX != 0f || knobOffsetY != 0f) {
                isDragging = false
                knobOffsetX = 0f
                knobOffsetY = 0f
                currentOnJoystickMove(0f, 0f)
            }
        }
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.92f else baseAlpha,
        label = "AnalogStickAlpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(outerSize)
            .alpha(animatedAlpha)
            .pointerInput(maxRadiusPx, hapticsEnabled) {
                try {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            knobOffsetX = 0f
                            knobOffsetY = 0f
                            currentOnJoystickMove(0f, 0f)
                        },
                        onDragCancel = {
                            isDragging = false
                            knobOffsetX = 0f
                            knobOffsetY = 0f
                            currentOnJoystickMove(0f, 0f)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val rawX = knobOffsetX + dragAmount.x
                            val rawY = knobOffsetY + dragAmount.y
                            val distance = hypot(rawX, rawY)

                            if (distance <= maxRadiusPx) {
                                knobOffsetX = rawX
                                knobOffsetY = rawY
                            } else {
                                val angle = atan2(rawY, rawX)
                                knobOffsetX = cos(angle) * maxRadiusPx
                                knobOffsetY = sin(angle) * maxRadiusPx
                            }

                            val normalizedX = (knobOffsetX / maxRadiusPx).coerceIn(-1f, 1f)
                            val normalizedY = (knobOffsetY / maxRadiusPx).coerceIn(-1f, 1f)
                            currentOnJoystickMove(normalizedX, normalizedY)
                        }
                    )
                } finally {
                    if (isDragging || knobOffsetX != 0f || knobOffsetY != 0f) {
                        isDragging = false
                        knobOffsetX = 0f
                        knobOffsetY = 0f
                        currentOnJoystickMove(0f, 0f)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x550F172A), Color(0xAA090D16)),
                    center = center,
                    radius = outerRadius
                ),
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = if (isDragging) NexusHudTokens.AccentCyan else NexusHudTokens.ControlBorderIdle,
                radius = outerRadius - 2.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color(0x4438BDF8),
                radius = outerRadius * 0.52f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            if (isDragging) {
                drawLine(
                    color = NexusHudTokens.AccentCyan.copy(alpha = 0.7f),
                    start = center,
                    end = Offset(center.x + knobOffsetX, center.y + knobOffsetY),
                    strokeWidth = 2.5.dp.toPx()
                )
            }
        }

        Surface(
            modifier = Modifier
                .offset {
                    IntOffset(x = knobOffsetX.roundToInt(), y = knobOffsetY.roundToInt())
                }
                .size(knobSize),
            shape = CircleShape,
            color = if (isDragging) NexusHudTokens.AccentCyan else NexusHudTokens.ControlFillIdle,
            border = BorderStroke(
                width = 2.dp,
                color = if (isDragging) Color.White else NexusHudTokens.AccentCyan
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "L",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (isDragging) NexusHudTokens.ControlActiveText else NexusHudTokens.TextMuted
                )
            }
        }
    }
}

/**
 * Slide-across multitouch Action Button Diamond:
 * Tracks all active pointers across the diamond bounds so the player can
 * slide their thumb seamlessly between B and A (or hold both simultaneously).
 */
@Composable
private fun ActionButtonDiamond(
    baseAlpha: Float,
    scale: Float,
    hapticsEnabled: Boolean,
    onButtonPress: (button: VirtualGamepadButton, isPressed: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val buttonSize = (54 * scale).dp
    val containerSize = (164 * scale).dp
    var pressedButtons by remember { mutableStateOf<Set<VirtualGamepadButton>>(emptySet()) }
    val currentOnButtonPress by rememberUpdatedState(onButtonPress)

    DisposableEffect(Unit) {
        onDispose {
            if (pressedButtons.isNotEmpty()) {
                pressedButtons.forEach { currentOnButtonPress(it, false) }
                pressedButtons = emptySet()
            }
        }
    }

    Box(
        modifier = modifier
            .size(containerSize)
            .pointerInput(scale, hapticsEnabled) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val btnRadius = (w * 0.34f) * 0.58f
                            val hitRadius = btnRadius * 1.25f

                            val centers = mapOf(
                                VirtualGamepadButton.Y to Offset(w * 0.5f, h * 0.17f),
                                VirtualGamepadButton.X to Offset(w * 0.17f, h * 0.5f),
                                VirtualGamepadButton.B to Offset(w * 0.83f, h * 0.5f),
                                VirtualGamepadButton.A to Offset(w * 0.5f, h * 0.83f)
                            )

                            val nextPressed = mutableSetOf<VirtualGamepadButton>()
                            event.changes.filter { it.pressed }.forEach { change ->
                                change.consume()
                                val pos = change.position
                                centers.forEach { (btn, center) ->
                                    if (hypot(pos.x - center.x, pos.y - center.y) <= hitRadius) {
                                        nextPressed.add(btn)
                                    }
                                }
                            }

                            if (nextPressed != pressedButtons) {
                                val newlyPressed = nextPressed - pressedButtons
                                val newlyReleased = pressedButtons - nextPressed
                                if (hapticsEnabled && newlyPressed.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                newlyReleased.forEach { currentOnButtonPress(it, false) }
                                newlyPressed.forEach { currentOnButtonPress(it, true) }
                                pressedButtons = nextPressed
                            }
                        }
                    }
                } finally {
                    if (pressedButtons.isNotEmpty()) {
                        pressedButtons.forEach { currentOnButtonPress(it, false) }
                        pressedButtons = emptySet()
                    }
                }
            }
    ) {
        RoundActionButtonVisual(
            button = VirtualGamepadButton.Y,
            buttonSize = buttonSize,
            baseAlpha = baseAlpha,
            isPressed = VirtualGamepadButton.Y in pressedButtons,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        RoundActionButtonVisual(
            button = VirtualGamepadButton.X,
            buttonSize = buttonSize,
            baseAlpha = baseAlpha,
            isPressed = VirtualGamepadButton.X in pressedButtons,
            modifier = Modifier.align(Alignment.CenterStart)
        )
        RoundActionButtonVisual(
            button = VirtualGamepadButton.B,
            buttonSize = buttonSize,
            baseAlpha = baseAlpha,
            isPressed = VirtualGamepadButton.B in pressedButtons,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
        RoundActionButtonVisual(
            button = VirtualGamepadButton.A,
            buttonSize = buttonSize,
            baseAlpha = baseAlpha,
            isPressed = VirtualGamepadButton.A in pressedButtons,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun RoundActionButtonVisual(
    button: VirtualGamepadButton,
    buttonSize: Dp,
    baseAlpha: Float,
    isPressed: Boolean,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 1.14f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ActionButtonScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else baseAlpha,
        label = "ActionButtonAlpha"
    )

    Surface(
        modifier = modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(alpha),
        shape = CircleShape,
        color = if (isPressed) button.accentColor else NexusHudTokens.ControlFillIdle,
        border = BorderStroke(
            width = if (isPressed) 2.5.dp else 1.8.dp,
            color = button.accentColor
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = button.label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                ),
                color = if (isPressed) NexusHudTokens.ControlActiveText else button.accentColor
            )
        }
    }
}

@Composable
private fun ShoulderTriggerButton(
    button: VirtualGamepadButton,
    baseAlpha: Float,
    scale: Float,
    hapticsEnabled: Boolean,
    onPressChanged: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }
    val currentOnPressChanged by rememberUpdatedState(onPressChanged)

    DisposableEffect(Unit) {
        onDispose {
            if (isPressed) {
                isPressed = false
                currentOnPressChanged(false)
            }
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else baseAlpha,
        label = "ShoulderAlpha"
    )

    Surface(
        modifier = Modifier
            .width((90 * scale).dp)
            .height((38 * scale).dp)
            .alpha(alpha)
            .pointerInput(button, hapticsEnabled) {
                try {
                    detectTapGestures(
                        onPress = {
                            isPressed = true
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            currentOnPressChanged(true)
                            tryAwaitRelease()
                            isPressed = false
                            currentOnPressChanged(false)
                        }
                    )
                } finally {
                    if (isPressed) {
                        isPressed = false
                        currentOnPressChanged(false)
                    }
                }
            },
        shape = RoundedCornerShape(14.dp),
        color = if (isPressed) button.accentColor else NexusHudTokens.ControlFillIdle,
        border = BorderStroke(1.5.dp, button.accentColor.copy(alpha = 0.85f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = button.label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                ),
                color = if (isPressed) NexusHudTokens.ControlActiveText else button.accentColor
            )
        }
    }
}

@Composable
private fun SystemPillButton(
    button: VirtualGamepadButton,
    baseAlpha: Float,
    scale: Float,
    hapticsEnabled: Boolean,
    onPressChanged: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }
    val currentOnPressChanged by rememberUpdatedState(onPressChanged)

    DisposableEffect(Unit) {
        onDispose {
            if (isPressed) {
                isPressed = false
                currentOnPressChanged(false)
            }
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else baseAlpha,
        label = "SystemPillAlpha"
    )

    Surface(
        modifier = Modifier
            .width((68 * scale).dp)
            .height((26 * scale).dp)
            .alpha(alpha)
            .pointerInput(button, hapticsEnabled) {
                try {
                    detectTapGestures(
                        onPress = {
                            isPressed = true
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            currentOnPressChanged(true)
                            tryAwaitRelease()
                            isPressed = false
                            currentOnPressChanged(false)
                        }
                    )
                } finally {
                    if (isPressed) {
                        isPressed = false
                        currentOnPressChanged(false)
                    }
                }
            },
        shape = RoundedCornerShape(50),
        color = if (isPressed) NexusHudTokens.AccentCyan else NexusHudTokens.ControlFillIdle,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPressed) Color.White else NexusHudTokens.ControlBorderIdle
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = button.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp
                ),
                color = if (isPressed) NexusHudTokens.ControlActiveText else NexusHudTokens.ButtonSystem
            )
        }
    }
}
