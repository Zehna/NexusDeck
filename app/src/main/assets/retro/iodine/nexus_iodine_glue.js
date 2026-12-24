/**
 * NexusIodine — NexusDeck v1.5.0 glue between the Android WebView and the real
 * IodineGBA core (MIT, Grant Galitz 2010-2017), vendored under
 * file:///android_asset/retro/iodine/.
 *
 * v1.5.0 upgrades:
 * - Structured telemetry bridge: getFps(), getStatus() JSON payload for the
 *   native Jetpack Compose Hybrid Pro HUD.
 * - Speed control: setSpeed(multiplier) for 1x / 2x fast-forward toggle.
 * - Display mode bridge: setDisplayMode('fit' | 'stretch' | 'integer') and
 *   setScanlines(enabled) for live Quick Menu adjustments.
 * - Clean ROM reset() without reloading the WebView.
 */
(function () {
    'use strict';

    var TIMER_RATE_MS = 8;
    var emulator = null;
    var blitter = null;
    var romChunks = [];
    var romBytes = null;
    var biosBytes = null;
    var romTitle = '';
    var biosAttached = false;
    var timerId = null;
    var checkTimerId = null;
    var startTime = 0;
    var frameCount = 0;
    var lastFpsAt = 0;
    var lastFpsValue = 0;
    var lastStatusText = 'Loading core...';
    var speedMultiplier = 1.0;
    var running = false;

    function clearCheckTimer() {
        if (checkTimerId !== null) {
            clearTimeout(checkTimerId);
            checkTimerId = null;
        }
    }

    function scheduleCheckStarted(delayMs) {
        clearCheckTimer();
        checkTimerId = setTimeout(function () {
            checkTimerId = null;
            checkStarted();
        }, delayMs);
    }

    function stopTimer() {
        if (timerId !== null) {
            clearInterval(timerId);
            timerId = null;
        }
    }

    function releaseAllKeysInternal() {
        if (!emulator) {
            return;
        }
        for (var i = 0; i <= 9; i++) {
            try {
                emulator.keyUp(i);
            } catch (e) { /* core not running yet */ }
        }
    }

    function el(id) {
        return typeof document !== 'undefined' ? document.getElementById(id) : null;
    }

    function setStatus(text) {
        lastStatusText = text;
        var node = el('nexus-status');
        if (node) {
            node.textContent = text;
        }
        var note = el('nexus-note');
        if (note) {
            note.textContent = text;
        }
        if (typeof console !== 'undefined' && console.log) {
            console.log('[NexusIodine] ' + text);
        }
    }

    function setFps(value, text) {
        lastFpsValue = value;
        var node = el('nexus-fps');
        if (node) {
            node.textContent = text;
        }
    }

    function base64ToBytes(b64) {
        var binary = atob(b64);
        var bytes = new Uint8Array(binary.length);
        for (var i = 0; i < binary.length; i++) {
            bytes[i] = binary.charCodeAt(i) & 0xFF;
        }
        return bytes;
    }

    function startTimerIfNeeded() {
        if (timerId !== null || !emulator) {
            return;
        }
        startTime = Date.now();
        emulator.setIntervalRate(TIMER_RATE_MS);
        timerId = setInterval(function () {
            try {
                emulator.timerCallback(((Date.now() - startTime) >>> 0));
            } catch (e) {
                if (typeof console !== 'undefined' && console.warn) {
                    console.warn('[NexusIodine] timerCallback error', e);
                }
            }
        }, TIMER_RATE_MS);
    }

    function checkStarted() {
        if (!emulator) {
            return;
        }
        var paused = (emulator.emulatorStatus & 0x10) !== 0;
        if (paused) {
            running = false;
            if (!biosAttached) {
                setStatus(
                    'BIOS diperlukan: letakkan gba_bios.bin (16 KiB) milikmu di folder /NexusDeck/bios ' +
                    'atau buka game di engine eksternal.'
                );
            } else if (lastStatusText.indexOf('Paused') !== 0) {
                setStatus('Core paused — periksa file BIOS/ROM atau coba Reset.');
            }
            setFps(0, '0 FPS');
        } else {
            running = true;
            setStatus('Running — ' + romTitle);
        }
    }

    window.NexusIodine = {
        init: function (canvasId) {
            var canvas = el(canvasId || 'nexus-screen');
            if (!canvas) {
                setStatus('Error: canvas #' + (canvasId || 'nexus-screen') + ' tidak ditemukan.');
                return false;
            }
            try {
                clearCheckTimer();
                stopTimer();
                emulator = new GameBoyAdvanceEmulator();
                blitter = new GfxGlueCode(240, 160);
                blitter.attachCanvas(canvas);
                if (typeof blitter.setSmoothScaling === 'function') {
                    blitter.setSmoothScaling(false);
                }
                emulator.attachGraphicsFrameHandler(blitter);
                emulator.attachPlayStatusHandler(function (isPlaying) {
                    running = !!isPlaying;
                });
                frameCount = 0;
                lastFpsAt = Date.now();
                lastFpsValue = 0;
                blitter.attachGfxPostCallback(function () {
                    frameCount++;
                    var now = Date.now();
                    if (now - lastFpsAt >= 1000) {
                        var fps = Math.round((frameCount * 1000) / (now - lastFpsAt));
                        setFps(fps, fps + ' FPS');
                        frameCount = 0;
                        lastFpsAt = now;
                    }
                });
                romChunks = [];
                romBytes = null;
                biosBytes = null;
                biosAttached = false;
                speedMultiplier = 1.0;
                setStatus('IodineGBA ready — waiting for ROM.');
                setFps(0, '-- FPS');
                return true;
            } catch (e) {
                setStatus('Error: gagal menginisialisasi IodineGBA: ' + (e && e.message ? e.message : e));
                return false;
            }
        },

        appendRomChunk: function (base64Chunk) {
            if (!emulator) {
                return false;
            }
            try {
                romChunks.push(base64ToBytes(base64Chunk || ''));
                return true;
            } catch (e) {
                setStatus('Error: chunk ROM tidak valid.');
                return false;
            }
        },

        attachBiosBase64: function (base64Bios) {
            if (!emulator) {
                return false;
            }
            try {
                var bios = base64ToBytes(base64Bios || '');
                if (bios.length !== 0x4000) {
                    setStatus('BIOS ditolak: harus tepat 16384 byte.');
                    return false;
                }
                emulator.attachBIOS(bios);
                biosBytes = bios;
                biosAttached = true;
                return true;
            } catch (e) {
                return false;
            }
        },

        finishRomLoad: function (title) {
            if (!emulator) {
                setStatus('Error: IodineGBA belum diinisialisasi.');
                return false;
            }
            romTitle = title || 'GBA Game';
            var total = 0;
            for (var i = 0; i < romChunks.length; i++) {
                total += romChunks[i].length;
            }
            if (total === 0) {
                setStatus('Error: tidak ada data ROM yang diterima.');
                return false;
            }
            var bytes = new Uint8Array(total);
            var offset = 0;
            for (var j = 0; j < romChunks.length; j++) {
                bytes.set(romChunks[j], offset);
                offset += romChunks[j].length;
            }
            romChunks = [];
            romBytes = bytes;
            try {
                emulator.attachROM(bytes);
                startTimerIfNeeded();
                frameCount = 0;
                lastFpsAt = Date.now();
                emulator.play();
                if (typeof emulator.setSpeed === 'function') {
                    emulator.setSpeed(speedMultiplier);
                }
                setStatus('Starting ' + romTitle + '...');
                scheduleCheckStarted(500);
                return true;
            } catch (e) {
                setStatus('Error: gagal memuat ROM: ' + (e && e.message ? e.message : e));
                return false;
            }
        },

        reset: function () {
            if (!emulator || !romBytes) {
                return false;
            }
            try {
                clearCheckTimer();
                releaseAllKeysInternal();
                emulator.pause();
                if (biosBytes) {
                    emulator.attachBIOS(biosBytes);
                }
                emulator.attachROM(romBytes);
                startTimerIfNeeded();
                frameCount = 0;
                lastFpsAt = Date.now();
                emulator.play();
                if (typeof emulator.setSpeed === 'function') {
                    emulator.setSpeed(speedMultiplier);
                }
                setStatus('Restarted — ' + romTitle);
                scheduleCheckStarted(400);
                return true;
            } catch (e) {
                setStatus('Error: gagal me-reset ROM.');
                return false;
            }
        },

        setSpeed: function (multiplier) {
            var clamped = Math.max(0.5, Math.min(3.0, Number(multiplier) || 1.0));
            speedMultiplier = clamped;
            if (emulator && typeof emulator.setSpeed === 'function') {
                try {
                    emulator.setSpeed(clamped);
                } catch (e) { /* ignore */ }
            }
            return speedMultiplier;
        },

        setDisplayMode: function (mode) {
            if (typeof document === 'undefined' || !document.body) {
                return false;
            }
            var valid = (mode === 'stretch' || mode === 'integer') ? mode : 'fit';
            document.body.classList.remove('mode-fit', 'mode-stretch', 'mode-integer');
            document.body.classList.add('mode-' + valid);
            return true;
        },

        setScanlines: function (enabled) {
            if (typeof document === 'undefined' || !document.body) {
                return false;
            }
            if (enabled) {
                document.body.classList.add('scanlines');
            } else {
                document.body.classList.remove('scanlines');
            }
            return true;
        },

        keyDown: function (gbaIndex) {
            if (!emulator) {
                return;
            }
            var index = gbaIndex | 0;
            if (index < 0 || index > 9) {
                return;
            }
            try {
                emulator.keyDown(index);
            } catch (e) { /* core not running yet */ }
        },

        keyUp: function (gbaIndex) {
            if (!emulator) {
                return;
            }
            var index = gbaIndex | 0;
            if (index < 0 || index > 9) {
                return;
            }
            try {
                emulator.keyUp(index);
            } catch (e) { /* core not running yet */ }
        },

        releaseAllKeys: function () {
            releaseAllKeysInternal();
        },

        pause: function () {
            if (!emulator) {
                return;
            }
            try {
                clearCheckTimer();
                releaseAllKeysInternal();
                emulator.pause();
                running = false;
                frameCount = 0;
                setFps(0, '0 FPS');
                setStatus('Paused — ' + romTitle);
            } catch (e) { /* ignore */ }
        },

        resume: function () {
            if (!emulator || !romBytes) {
                return;
            }
            try {
                startTimerIfNeeded();
                frameCount = 0;
                lastFpsAt = Date.now();
                emulator.play();
                scheduleCheckStarted(300);
            } catch (e) { /* ignore */ }
        },

        destroy: function () {
            clearCheckTimer();
            stopTimer();
            releaseAllKeysInternal();
            if (emulator) {
                try {
                    emulator.pause();
                } catch (e) { /* ignore */ }
            }
            running = false;
            frameCount = 0;
            setFps(0, '0 FPS');
            romChunks = [];
            romBytes = null;
            biosBytes = null;
            biosAttached = false;
            emulator = null;
            blitter = null;
        },

        getFps: function () {
            return lastFpsValue;
        },

        getStatus: function () {
            return JSON.stringify({
                running: !!running,
                romLoaded: !!romBytes,
                biosAttached: !!biosAttached,
                fps: lastFpsValue,
                speed: speedMultiplier,
                status: lastStatusText
            });
        },

        isReady: function () {
            return !!emulator && !!romBytes && running &&
                (emulator.emulatorStatus & 0x10) === 0;
        },

        isRomLoaded: function () {
            return !!romBytes;
        },

        isBiosAttached: function () {
            return biosAttached;
        }
    };
})();
