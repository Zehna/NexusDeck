package com.nexusdeck.app.core.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.nexusdeck.app.core.bios.BiosManager
import com.nexusdeck.app.core.downloader.RealGameDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class RomSourceKind {
    CONTENT_URI,
    LOCAL_FILE
}

sealed class RomLoadResult {
    data class Success(
        val bytes: ByteArray,
        val sourceKind: RomSourceKind,
        val resolvedName: String
    ) : RomLoadResult() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Success) return false
            return sourceKind == other.sourceKind &&
                resolvedName == other.resolvedName &&
                bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int {
            var result = bytes.contentHashCode()
            result = 31 * result + sourceKind.hashCode()
            result = 31 * result + resolvedName.hashCode()
            return result
        }
    }

    data class Error(val message: String) : RomLoadResult()
}

/**
 * Loads and validates GBA ROM binaries for the in-app IodineGBA player.
 *
 * v1.5.0 fix: local library scanning (SAF) stores `content://` URIs as romPath.
 * Prior versions called `File(romPath).exists()`, which always failed for SAF URIs.
 * This loader transparently supports both `content://` URIs via ContentResolver
 * and direct filesystem paths, plus optional user-supplied 16 KiB `gba_bios.bin`.
 */
object InAppRomLoader {

    const val GBA_BIOS_EXACT_BYTES = 0x4000 // 16,384 bytes
    const val MAX_GBA_ROM_BYTES = 64 * 1024 * 1024 // 64 MiB safety cap (retail max is 32 MiB)
    private const val GBA_BIOS_FILENAME = "gba_bios.bin"

    /**
     * Pure extension check that handles both filesystem paths and encoded SAF URIs
     * (e.g., `content://.../document/primary%3AROMs%2Fzelda.gba`).
     */
    fun extractExtension(pathOrName: String): String {
        val decoded = runCatching {
            java.net.URLDecoder.decode(pathOrName.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(pathOrName)
        val clean = decoded.substringBefore("?").substringBefore("#")
        val lastSegment = clean.substringAfterLast('/').substringAfterLast(':')
        return lastSegment.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    fun isSupportedRomName(pathOrName: String): Boolean {
        val ext = extractExtension(pathOrName)
        return ext == "gba" || ext == "agb"
    }

    /**
     * Reads up to [maxBytes] from [input] without risking an OOM on oversized or
     * mislabeled files. Returns null if the stream exceeds [maxBytes].
     */
    fun readBytesBounded(input: java.io.InputStream, maxBytes: Int = MAX_GBA_ROM_BYTES): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Pure JVM-testable validation of ROM bytes against extension, HTML redirect
     * detection, and minimum GBA ROM size (256 KiB).
     */
    fun validateRomBytes(
        resolvedName: String,
        bytes: ByteArray?,
        sourceKind: RomSourceKind = RomSourceKind.LOCAL_FILE
    ): RomLoadResult {
        if (!isSupportedRomName(resolvedName)) {
            val ext = extractExtension(resolvedName).ifBlank { "unknown" }
            return RomLoadResult.Error(
                "ROM .$ext tidak didukung in-app di v1.5.0 — hanya .gba/.agb (IodineGBA). " +
                    "Gunakan tombol Buka di Engine Eksternal."
            )
        }
        if (bytes == null) {
            return RomLoadResult.Error("File ROM tidak ditemukan atau izin baca folder kedaluwarsa: $resolvedName")
        }
        if (bytes.size > MAX_GBA_ROM_BYTES) {
            return RomLoadResult.Error("Ukuran file ROM melebihi batas aman in-app (64 MiB).")
        }
        if (!RealGameDownloader.isRomBinaryValid(bytes)) {
            return RomLoadResult.Error("File ROM tidak valid (terdeteksi sebagai halaman HTML/XML redirect).")
        }
        if (bytes.size < EmulatorJsEngine.MIN_GBA_ROM_BYTES) {
            return RomLoadResult.Error(
                "File ROM rusak atau terlalu kecil (${bytes.size} byte, minimum 256 KiB)."
            )
        }
        return RomLoadResult.Success(
            bytes = bytes,
            sourceKind = sourceKind,
            resolvedName = resolvedName
        )
    }

    suspend fun loadRom(context: Context, romPath: String): RomLoadResult = withContext(Dispatchers.IO) {
        if (romPath.startsWith("content://", ignoreCase = true)) {
            val uri = Uri.parse(romPath)
            val displayName = resolveContentDisplayName(context, uri) ?: romPath
            val nameForValidation = if (isSupportedRomName(displayName)) displayName else romPath
            if (!isSupportedRomName(nameForValidation)) {
                return@withContext validateRomBytes(displayName, null, RomSourceKind.CONTENT_URI)
            }
            var oversized = false
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    readBytesBounded(stream, MAX_GBA_ROM_BYTES).also {
                        if (it == null) oversized = true
                    }
                }
            }.getOrNull()
            if (oversized) {
                return@withContext RomLoadResult.Error("Ukuran file ROM melebihi batas aman in-app (64 MiB).")
            }
            validateRomBytes(nameForValidation, bytes, RomSourceKind.CONTENT_URI)
        } else {
            val filePath = if (romPath.startsWith("file://", ignoreCase = true)) {
                Uri.parse(romPath).path ?: romPath
            } else {
                romPath
            }
            val file = File(filePath)
            val resolvedName = file.name.ifBlank { romPath }
            if (!isSupportedRomName(resolvedName)) {
                return@withContext validateRomBytes(resolvedName, null, RomSourceKind.LOCAL_FILE)
            }
            if (file.exists() && file.isFile && file.length() > MAX_GBA_ROM_BYTES.toLong()) {
                return@withContext RomLoadResult.Error("Ukuran file ROM melebihi batas aman in-app (64 MiB).")
            }
            val bytes = runCatching {
                if (file.exists() && file.isFile) file.inputStream().use { readBytesBounded(it, MAX_GBA_ROM_BYTES) } else null
            }.getOrNull()
            validateRomBytes(resolvedName, bytes, RomSourceKind.LOCAL_FILE)
        }
    }

    /**
     * Checks whether the user has placed their own 16 KiB `gba_bios.bin` inside
     * `/NexusDeck/bios/` (or app-private `NexusDeck/bios/` fallback on Scoped Storage).
     * NexusDeck never bundles or downloads BIOS files.
     */
    suspend fun loadOptionalUserGbaBios(context: Context): ByteArray? = withContext(Dispatchers.IO) {
        val candidates = buildList {
            add(File(BiosManager.getBiosDir(context), GBA_BIOS_FILENAME))
            context.getExternalFilesDir(null)?.let { ext ->
                add(File(ext, "NexusDeck/bios/$GBA_BIOS_FILENAME"))
            }
        }.distinctBy { it.absolutePath }

        for (biosFile in candidates) {
            val bytes = runCatching {
                if (biosFile.exists() && biosFile.isFile && biosFile.canRead() &&
                    biosFile.length() == GBA_BIOS_EXACT_BYTES.toLong()
                ) {
                    biosFile.readBytes()
                } else {
                    null
                }
            }.getOrNull()
            if (bytes != null && bytes.size == GBA_BIOS_EXACT_BYTES) {
                return@withContext bytes
            }
        }
        null
    }

    private fun resolveContentDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
