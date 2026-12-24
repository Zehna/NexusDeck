package com.nexusdeck.app

import com.nexusdeck.app.core.engine.EmulatorJsEngine
import com.nexusdeck.app.core.engine.InAppRomLoader
import com.nexusdeck.app.core.engine.RomLoadResult
import com.nexusdeck.app.core.engine.RomSourceKind
import com.nexusdeck.app.ui.controls.HudPreferences
import com.nexusdeck.app.ui.controls.VirtualGamepadButton
import com.nexusdeck.app.ui.controls.VirtualGamepadInputMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * Unit tests for NexusDeck v1.5.0 Hybrid Pro HUD, VirtualGamepad input mapping,
 * HudPreferences clamping, and SAF/File InAppRomLoader validation.
 */
class HudAndGamepadLogicTest {

    @Test
    fun testVirtualGamepadButtonMapping_coversStartSelectAndAllGbaButtons() {
        assertEquals(0, VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(VirtualGamepadButton.A))
        assertEquals(1, VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(VirtualGamepadButton.B))
        assertEquals(2, VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(VirtualGamepadButton.SELECT))
        assertEquals(3, VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(VirtualGamepadButton.START))
        assertEquals(8, VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(VirtualGamepadButton.R1))
        assertEquals(9, VirtualGamepadInputMapper.mapVirtualButtonToGbaIndex(VirtualGamepadButton.L1))
    }

    @Test
    fun testDpadTouchMapping_cardinalAndCalibratedDiagonals() {
        val r = 100f
        // Deadzone center -> empty
        assertTrue(VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(5f, -5f, r).isEmpty())

        // Pure cardinals
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("RIGHT")),
            VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(80f, 0f, r)
        )
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("LEFT")),
            VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(-80f, 0f, r)
        )
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("DOWN")),
            VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(0f, 80f, r)
        )
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("UP")),
            VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(0f, -80f, r)
        )

        // Calibrated 45° diagonal (RIGHT + DOWN)
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("RIGHT"), EmulatorJsEngine.gbaKeyIndex("DOWN")),
            VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(70f, 70f, r)
        )
        // Calibrated -135° diagonal (LEFT + UP)
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("LEFT"), EmulatorJsEngine.gbaKeyIndex("UP")),
            VirtualGamepadInputMapper.mapDpadTouchToGbaDirections(-70f, -70f, r)
        )
    }

    @Test
    fun testAnalogDeadzoneMapping() {
        assertTrue(VirtualGamepadInputMapper.mapAnalogToGbaDirections(0.1f, -0.2f).isEmpty())
        assertEquals(
            setOf(EmulatorJsEngine.gbaKeyIndex("RIGHT"), EmulatorJsEngine.gbaKeyIndex("UP")),
            VirtualGamepadInputMapper.mapAnalogToGbaDirections(0.8f, -0.7f)
        )
    }

    @Test
    fun testHudPreferences_normalizesOutOfRangeOpacityAndScale() {
        val raw = HudPreferences(opacity = 2.5f, scale = 0.1f).normalized()
        assertEquals(HudPreferences.MAX_OPACITY, raw.opacity, 0.0001f)
        assertEquals(HudPreferences.MIN_SCALE, raw.scale, 0.0001f)
    }

    @Test
    fun testInAppRomLoader_extractsExtensionFromSafContentUri() {
        val safUri = "content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2FPokemon%20Emerald.gba"
        assertEquals("gba", InAppRomLoader.extractExtension(safUri))
        assertTrue(InAppRomLoader.isSupportedRomName(safUri))

        val pspUri = "content://com.android.externalstorage.documents/document/primary%3AROMs%2Fgow.iso"
        assertEquals("iso", InAppRomLoader.extractExtension(pspUri))
        assertFalse(InAppRomLoader.isSupportedRomName(pspUri))
    }

    @Test
    fun testInAppRomLoader_validatesBinarySizeAndRejectsHtmlRedirect() {
        val validBytes = ByteArray(EmulatorJsEngine.MIN_GBA_ROM_BYTES.toInt()) { 0x2E }
        val ok = InAppRomLoader.validateRomBytes("emerald.gba", validBytes, RomSourceKind.CONTENT_URI)
        assertTrue(ok is RomLoadResult.Success)
        assertEquals(RomSourceKind.CONTENT_URI, (ok as RomLoadResult.Success).sourceKind)

        val tooSmall = ByteArray(1024) { 0x2E }
        val smallRes = InAppRomLoader.validateRomBytes("tiny.gba", tooSmall)
        assertTrue(smallRes is RomLoadResult.Error)

        val htmlBytes = "<!DOCTYPE html><html><body>Redirect</body></html>"
            .repeat(10000)
            .toByteArray(StandardCharsets.UTF_8)
        val htmlRes = InAppRomLoader.validateRomBytes("fake.gba", htmlBytes)
        assertTrue(htmlRes is RomLoadResult.Error)

        val unsupportedRes = InAppRomLoader.validateRomBytes("ff7.chd", validBytes)
        assertTrue(unsupportedRes is RomLoadResult.Error)
    }

    @Test
    fun testInAppRomLoader_handlesPlusAndMalformedPercentInUri() {
        val plusUri = "content://com.android.externalstorage.documents/document/primary%3AROMs%2FPokemon+Unbound.gba"
        assertEquals("gba", InAppRomLoader.extractExtension(plusUri))
        assertTrue(InAppRomLoader.isSupportedRomName(plusUri))

        val percentUri = "content://com.android.externalstorage.documents/document/primary:ROMs/100%_Save.AGB?foo=1#bar"
        assertEquals("agb", InAppRomLoader.extractExtension(percentUri))
        assertTrue(InAppRomLoader.isSupportedRomName(percentUri))
    }

    @Test
    fun testInAppRomLoader_readBytesBounded_enforcesSafetyCap() {
        val smallStream = java.io.ByteArrayInputStream(ByteArray(1024) { 0x42 })
        val read = InAppRomLoader.readBytesBounded(smallStream, maxBytes = 2048)
        assertEquals(1024, read?.size)

        val oversizedStream = java.io.ByteArrayInputStream(ByteArray(4096) { 0x42 })
        val rejected = InAppRomLoader.readBytesBounded(oversizedStream, maxBytes = 2048)
        assertEquals(null, rejected)
    }
}
