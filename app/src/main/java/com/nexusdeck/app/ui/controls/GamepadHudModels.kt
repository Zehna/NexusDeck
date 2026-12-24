package com.nexusdeck.app.ui.controls

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import com.nexusdeck.app.core.engine.EmulatorJsEngine
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class DirectionInputMode(val label: String) {
    DPAD("D-Pad"),
    ANALOG("Analog")
}

enum class ScreenAspectMode(val label: String, val jsModeKey: String) {
    FIT_3_2("3:2 Fit", "fit"),
    STRETCH_FULL("Full", "stretch"),
    INTEGER_PIXEL("Pixel 2x", "integer")
}

data class HudPreferences(
    val inputMode: DirectionInputMode = DirectionInputMode.DPAD,
    val opacity: Float = 0.62f,
    val scale: Float = 1.0f,
    val hapticsEnabled: Boolean = true,
    val autoHideOnPhysicalController: Boolean = true,
    val aspectMode: ScreenAspectMode = ScreenAspectMode.FIT_3_2,
    val scanlinesEnabled: Boolean = false
) {
    fun normalized(): HudPreferences = copy(
        opacity = opacity.coerceIn(MIN_OPACITY, MAX_OPACITY),
        scale = scale.coerceIn(MIN_SCALE, MAX_SCALE)
    )

    companion object {
        const val MIN_OPACITY = 0.18f
        const val MAX_OPACITY = 0.92f
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.35f
    }
}

class HudPreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): HudPreferences {
        val mode = runCatching {
            DirectionInputMode.valueOf(prefs.getString(KEY_INPUT_MODE, DirectionInputMode.DPAD.name)!!)
        }.getOrDefault(DirectionInputMode.DPAD)

        val aspect = runCatching {
            ScreenAspectMode.valueOf(prefs.getString(KEY_ASPECT_MODE, ScreenAspectMode.FIT_3_2.name)!!)
        }.getOrDefault(ScreenAspectMode.FIT_3_2)

        return HudPreferences(
            inputMode = mode,
            opacity = prefs.getFloat(KEY_OPACITY, 0.62f),
            scale = prefs.getFloat(KEY_SCALE, 1.0f),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            autoHideOnPhysicalController = prefs.getBoolean(KEY_AUTO_HIDE_GAMEPAD, true),
            aspectMode = aspect,
            scanlinesEnabled = prefs.getBoolean(KEY_SCANLINES, false)
        ).normalized()
    }

    fun save(value: HudPreferences) {
        val clean = value.normalized()
        prefs.edit()
            .putString(KEY_INPUT_MODE, clean.inputMode.name)
            .putFloat(KEY_OPACITY, clean.opacity)
            .putFloat(KEY_SCALE, clean.scale)
            .putBoolean(KEY_HAPTICS, clean.hapticsEnabled)
            .putBoolean(KEY_AUTO_HIDE_GAMEPAD, clean.autoHideOnPhysicalController)
            .putString(KEY_ASPECT_MODE, clean.aspectMode.name)
            .putBoolean(KEY_SCANLINES, clean.scanlinesEnabled)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "nexusdeck_hud_prefs_v15"
        private const val KEY_INPUT_MODE = "input_mode"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_SCALE = "scale"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_AUTO_HIDE_GAMEPAD = "auto_hide_gamepad"
        private const val KEY_ASPECT_MODE = "aspect_mode"
        private const val KEY_SCANLINES = "scanlines"
    }
}

/**
 * Pure input mapping helpers for VirtualGamepad (D-Pad, Analog, Buttons)
 * and physical Bluetooth/USB Android controllers -> IodineGBA JoyPad indices.
 */
object VirtualGamepadInputMapper {

    /**
     * Maps normalized (-1..1, -1..1) analog stick displacement to GBA directional
     * key indices using a configurable deadzone (default 0.35f).
     */
    fun mapAnalogToGbaDirections(x: Float, y: Float, deadzone: Float = 0.35f): Set<Int> {
        val result = mutableSetOf<Int>()
        if (x > deadzone) result.add(EmulatorJsEngine.gbaKeyIndex("RIGHT"))
        if (x < -deadzone) result.add(EmulatorJsEngine.gbaKeyIndex("LEFT"))
        if (y > deadzone) result.add(EmulatorJsEngine.gbaKeyIndex("DOWN"))
        if (y < -deadzone) result.add(EmulatorJsEngine.gbaKeyIndex("UP"))
        return result
    }

    /**
     * Maps a touch vector relative to the D-Pad center into crisp 4-way + calibrated
     * diagonal GBA directions (narrower diagonal sector so cardinal movement stays accurate).
     */
    fun mapDpadTouchToGbaDirections(
        dx: Float,
        dy: Float,
        radius: Float,
        deadzoneRatio: Float = 0.18f
    ): Set<Int> {
        if (radius <= 0f) return emptySet()
        val dist = hypot(dx, dy)
        if (dist < radius * deadzoneRatio) return emptySet()

        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
        // Narrower diagonal bands (±20° around ±45° / ±135°) prevent accidental diagonals
        val absAngle = abs(angleDeg)
        return when {
            absAngle <= 25.0 -> setOf(EmulatorJsEngine.gbaKeyIndex("RIGHT"))
            absAngle >= 155.0 -> setOf(EmulatorJsEngine.gbaKeyIndex("LEFT"))
            angleDeg in 65.0..115.0 -> setOf(EmulatorJsEngine.gbaKeyIndex("DOWN"))
            angleDeg in -115.0..-65.0 -> setOf(EmulatorJsEngine.gbaKeyIndex("UP"))
            angleDeg in 25.0..65.0 -> setOf(
                EmulatorJsEngine.gbaKeyIndex("RIGHT"),
                EmulatorJsEngine.gbaKeyIndex("DOWN")
            )
            angleDeg in 115.0..155.0 -> setOf(
                EmulatorJsEngine.gbaKeyIndex("LEFT"),
                EmulatorJsEngine.gbaKeyIndex("DOWN")
            )
            angleDeg in -65.0..-25.0 -> setOf(
                EmulatorJsEngine.gbaKeyIndex("RIGHT"),
                EmulatorJsEngine.gbaKeyIndex("UP")
            )
            else -> setOf(
                EmulatorJsEngine.gbaKeyIndex("LEFT"),
                EmulatorJsEngine.gbaKeyIndex("UP")
            )
        }
    }

    fun mapVirtualButtonToGbaIndex(button: VirtualGamepadButton): Int {
        return when (button) {
            VirtualGamepadButton.A -> EmulatorJsEngine.gbaKeyIndex("A")
            VirtualGamepadButton.B -> EmulatorJsEngine.gbaKeyIndex("B")
            VirtualGamepadButton.X -> EmulatorJsEngine.gbaKeyIndex("B")
            VirtualGamepadButton.Y -> EmulatorJsEngine.gbaKeyIndex("A")
            VirtualGamepadButton.L1 -> EmulatorJsEngine.gbaKeyIndex("L")
            VirtualGamepadButton.R1 -> EmulatorJsEngine.gbaKeyIndex("R")
            VirtualGamepadButton.START -> EmulatorJsEngine.gbaKeyIndex("START")
            VirtualGamepadButton.SELECT -> EmulatorJsEngine.gbaKeyIndex("SELECT")
        }
    }

    fun mapHardwareKeyCodeToGbaIndex(keyCode: Int): Int {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_Z -> EmulatorJsEngine.gbaKeyIndex("A")
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_X -> EmulatorJsEngine.gbaKeyIndex("B")
            KeyEvent.KEYCODE_BUTTON_X -> EmulatorJsEngine.gbaKeyIndex("B")
            KeyEvent.KEYCODE_BUTTON_Y -> EmulatorJsEngine.gbaKeyIndex("A")
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_Q -> EmulatorJsEngine.gbaKeyIndex("L")
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_E -> EmulatorJsEngine.gbaKeyIndex("R")
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ENTER -> EmulatorJsEngine.gbaKeyIndex("START")
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_SPACE -> EmulatorJsEngine.gbaKeyIndex("SELECT")
            KeyEvent.KEYCODE_DPAD_UP -> EmulatorJsEngine.gbaKeyIndex("UP")
            KeyEvent.KEYCODE_DPAD_DOWN -> EmulatorJsEngine.gbaKeyIndex("DOWN")
            KeyEvent.KEYCODE_DPAD_LEFT -> EmulatorJsEngine.gbaKeyIndex("LEFT")
            KeyEvent.KEYCODE_DPAD_RIGHT -> EmulatorJsEngine.gbaKeyIndex("RIGHT")
            else -> -1
        }
    }

    fun isPhysicalGamepadConnected(): Boolean {
        return runCatching {
            InputDevice.getDeviceIds().any { id ->
                val dev = InputDevice.getDevice(id) ?: return@any false
                val sources = dev.sources
                !dev.isVirtual && (
                    (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                        (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                    )
            }
        }.getOrDefault(false)
    }
}
