package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.GameInfo
import com.example.model.RomVariantResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

object RomManager {
    private const val TAG = "RomManager"

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    private var legacyJunkCleaned = false

    fun getRomDir(context: Context): File {
        val romDir = File(context.filesDir, "roms")
        if (!romDir.exists()) romDir.mkdirs()
        if (!legacyJunkCleaned) {
            legacyJunkCleaned = true
            runCatching {
                romDir.listFiles()?.forEach { file ->
                    val n = file.name
                    if (n.startsWith("._") ||
                        n.equals("null.rompath", ignoreCase = true) ||
                        n.equals("null.rommeta", ignoreCase = true) ||
                        n.startsWith("null.", ignoreCase = true)
                    ) {
                        file.delete()
                    }
                }
            }
        }
        return romDir
    }

    fun getSavesDir(context: Context): File {
        val savesDir = File(context.filesDir, "saves")
        if (!savesDir.exists()) savesDir.mkdirs()
        return savesDir
    }

    fun getSystemDir(context: Context): File {
        val sysDir = File(context.filesDir, "system")
        if (!sysDir.exists()) sysDir.mkdirs()
        return sysDir
    }

    fun isArcadeSystem(system: String): Boolean {
        return system.contains("arcade", ignoreCase = true) ||
            system.contains("mame", ignoreCase = true) ||
            system.contains("fbneo", ignoreCase = true) ||
            system.equals("neogeo", ignoreCase = true)
    }

    fun isPspSystem(system: String): Boolean {
        return system.contains("psp", ignoreCase = true) ||
            system.contains("playstation portable", ignoreCase = true) ||
            system.contains("ppsspp", ignoreCase = true)
    }

    fun isDreamcastSystem(system: String): Boolean {
        return system.contains("dreamcast", ignoreCase = true) ||
            system.equals("dc", ignoreCase = true) ||
            system.contains("flycast", ignoreCase = true)
    }

    const val MAX_PERMANENT_ROM_BYTES = 500L * 1024L * 1024L
    private const val LAST_LARGE_ROM_FILE = ".last_large_rom"

    internal data class ExtractionResult(
        val primaryFile: File?,
        val extractedRomFiles: List<File>
    )

    private fun getPointerFile(romDir: File, cleanSlug: String): File =
        File(romDir, "$cleanSlug.rompath")

    private fun getMetaFile(romDir: File, cleanSlug: String): File =
        File(romDir, "$cleanSlug.rommeta")

    private fun saveResolvedRom(romDir: File, cleanSlug: String, resolvedFile: File) {
        try {
            val rel = runCatching { resolvedFile.relativeTo(romDir).path }.getOrDefault(resolvedFile.name)
            getPointerFile(romDir, cleanSlug).writeText(rel)
        } catch (_: Exception) {}
    }

    private fun saveRomMetadata(romDir: File, cleanSlug: String, romFiles: List<File>) {
        try {
            val validFiles = romFiles.distinctBy { it.canonicalPath }.filter { it.exists() && it.length() > 0L }
            if (validFiles.isEmpty()) return
            val totalBytes = validFiles.sumOf { it.length() }
            val lines = buildList {
                add(totalBytes.toString())
                validFiles.forEach { file ->
                    val rel = runCatching { file.relativeTo(romDir).path }.getOrDefault(file.name)
                    add(rel)
                }
            }
            getMetaFile(romDir, cleanSlug).writeText(lines.joinToString("\n"))
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing ROM metadata for $cleanSlug", e)
        }
    }

    private fun readRomMetadata(romDir: File, cleanSlug: String): Pair<Long, List<File>>? {
        return try {
            val metaFile = getMetaFile(romDir, cleanSlug)
            if (!metaFile.exists()) return null
            val lines = metaFile.readLines().map { it.trim() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) return null
            val recordedBytes = lines.first().toLongOrNull() ?: 0L
            val files = lines.drop(1).map { File(romDir, it) }
            val diskBytes = files.filter { it.exists() }.sumOf { it.length() }
            val effectiveBytes = if (diskBytes > 0L) diskBytes else recordedBytes
            effectiveBytes to files
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveCleanSlug(gameInfo: GameInfo): String {
        return gameInfo.romFileName.substringBeforeLast(".")
            .takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }
            ?: gameInfo.id.ifBlank { "game_rom" }
    }

    private fun parseGdiTrackRefs(gdiFile: File): Pair<Int, List<String>> {
        if (!gdiFile.exists() || !gdiFile.isFile) return 0 to emptyList()
        val lines = runCatching { gdiFile.readLines() }.getOrElse { return 0 to emptyList() }
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (lines.isEmpty()) return 0 to emptyList()
        val trackCount = lines.first().split(Regex("\\s+")).firstOrNull()?.toIntOrNull() ?: 0
        if (trackCount <= 0) return 0 to emptyList()
        val refs = mutableListOf<String>()
        for (line in lines.drop(1)) {
            val quoted = Regex(""""([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.trim()
            val token = if (!quoted.isNullOrBlank()) {
                quoted
            } else {
                val parts = line.split(Regex("\\s+"))
                when {
                    parts.size >= 6 -> parts.subList(4, parts.size - 1).joinToString(" ")
                    parts.size == 5 -> parts[4]
                    else -> ""
                }
            }
            if (token.isNotBlank()) refs.add(token)
        }
        return trackCount to refs
    }

    private fun resolveDescriptorTrackFile(baseDir: File, romDir: File, rawRef: String): File? {
        val normalized = rawRef.trim().trim('"').replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) return null
        val safeRel = normalized.split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString(File.separator)
        if (safeRel.isNotBlank()) {
            val direct = File(baseDir, safeRel)
            val baseCanonical = runCatching { baseDir.canonicalPath }.getOrNull()
            val directCanonical = runCatching { direct.canonicalPath }.getOrNull()
            if (direct.exists() && direct.isFile &&
                (baseCanonical == null || directCanonical == null || directCanonical.startsWith(baseCanonical))
            ) {
                return direct
            }
        }
        val leaf = File(normalized).name
        if (leaf.isBlank()) return null
        File(baseDir, leaf).takeIf { it.exists() && it.isFile }?.let { return it }
        runCatching {
            baseDir.walkTopDown()
                .firstOrNull { it.isFile && it.name.equals(leaf, ignoreCase = true) }
        }.getOrNull()?.let { return it }
        File(romDir, leaf).takeIf { it.exists() && it.isFile }?.let { return it }
        return null
    }

    private fun collectReferencedDescriptorFiles(descriptorFile: File, romDir: File): List<File> {
        if (!descriptorFile.exists() || !descriptorFile.isFile) return emptyList()
        val baseDir = descriptorFile.parentFile ?: romDir
        val ext = descriptorFile.extension.lowercase()
        val extraFiles = mutableListOf<File>()
        try {
            if (ext == "cue") {
                val regex = Regex("""FILE\s+"([^"]+)"""", RegexOption.IGNORE_CASE)
                descriptorFile.readLines().forEach { line ->
                    regex.find(line)?.groupValues?.getOrNull(1)?.let { name ->
                        resolveDescriptorTrackFile(baseDir, romDir, name)?.let { extraFiles.add(it) }
                    }
                }
            } else if (ext == "gdi") {
                val (_, refs) = parseGdiTrackRefs(descriptorFile)
                refs.forEach { ref ->
                    resolveDescriptorTrackFile(baseDir, romDir, ref)?.let { extraFiles.add(it) }
                }
            }
        } catch (_: Exception) {}
        return extraFiles.distinctBy { it.canonicalPath }
    }

    fun isValidGdiDescriptor(gdiFile: File): Boolean {
        if (!gdiFile.exists() || !gdiFile.isFile || gdiFile.length() < 16L) return false
        if (isHtmlOrTextResponse(gdiFile) || isZipArchive(gdiFile) || is7zArchive(gdiFile) || isGzipArchive(gdiFile)) {
            return false
        }
        val (trackCount, refs) = parseGdiTrackRefs(gdiFile)
        if (trackCount <= 0 || refs.isEmpty()) return false
        val baseDir = gdiFile.parentFile ?: return false
        return refs.all { ref ->
            val trackFile = resolveDescriptorTrackFile(baseDir, baseDir, ref)
            trackFile != null && trackFile.exists() && trackFile.isFile && trackFile.length() > 0L
        }
    }

    fun isValidCueDescriptor(cueFile: File): Boolean {
        if (!cueFile.exists() || !cueFile.isFile || cueFile.length() < 16L) return false
        if (isHtmlOrTextResponse(cueFile) || isZipArchive(cueFile) || is7zArchive(cueFile) || isGzipArchive(cueFile)) {
            return false
        }
        val baseDir = cueFile.parentFile ?: return false
        val regex = Regex("""FILE\s+"([^"]+)"""", RegexOption.IGNORE_CASE)
        val refs = runCatching {
            cueFile.readLines().mapNotNull { line -> regex.find(line)?.groupValues?.getOrNull(1)?.trim() }
        }.getOrDefault(emptyList())
        if (refs.isEmpty()) return false
        return refs.all { ref ->
            val trackFile = resolveDescriptorTrackFile(baseDir, baseDir, ref)
            trackFile != null && trackFile.exists() && trackFile.isFile && trackFile.length() > 0L
        }
    }

    private fun computeGameDiskSize(romDir: File, cleanSlug: String, primaryFile: File?): Pair<Long, List<File>> {
        readRomMetadata(romDir, cleanSlug)?.let { (bytes, files) ->
            val existing = files.filter { it.exists() && it.isFile }
            if (existing.isNotEmpty() && bytes > 0L) {
                return bytes to existing
            }
        }
        val related = linkedSetOf<File>()
        if (primaryFile != null && primaryFile.exists() && primaryFile.isFile) {
            related.add(primaryFile)
            related.addAll(collectReferencedDescriptorFiles(primaryFile, romDir))
        }
        val subDir = File(romDir, cleanSlug)
        if (subDir.exists() && subDir.isDirectory) {
            subDir.walkTopDown().filter { it.isFile && !isJunkEntryOrFileName(it.name) }.forEach {
                related.add(it)
            }
        }
        romDir.listFiles()?.forEach { file ->
            if (!file.name.startsWith(".") &&
                !file.name.endsWith(".rompath") &&
                !file.name.endsWith(".rommeta") &&
                !file.name.endsWith(".download_tmp") &&
                !file.name.endsWith(".gunzip_tmp") &&
                file.isFile &&
                file.nameWithoutExtension.equals(cleanSlug, ignoreCase = true)
            ) {
                related.add(file)
                related.addAll(collectReferencedDescriptorFiles(file, romDir))
            }
        }
        val valid = related.filter { it.exists() && it.isFile }
        return valid.sumOf { it.length() } to valid
    }

    private fun deleteGameBySlug(romDir: File, cleanSlug: String, fallbackRomFileName: String? = null) {
        try {
            readRomMetadata(romDir, cleanSlug)?.second?.forEach { file ->
                if (file.exists()) file.delete()
            }
            val pointer = getPointerFile(romDir, cleanSlug)
            if (pointer.exists()) {
                val pointedName = runCatching { pointer.readText().trim() }.getOrNull()
                if (!pointedName.isNullOrBlank()) {
                    val pointedFile = File(romDir, pointedName)
                    collectReferencedDescriptorFiles(pointedFile, romDir).forEach { if (it.exists()) it.delete() }
                    if (pointedFile.exists()) pointedFile.delete()
                }
                pointer.delete()
            }
            getMetaFile(romDir, cleanSlug).delete()
            romDir.listFiles()?.filter { file ->
                !file.name.startsWith(".") &&
                    (file.name.contains(cleanSlug, ignoreCase = true) ||
                        (fallbackRomFileName != null && file.name.equals(fallbackRomFileName, ignoreCase = true)))
            }?.forEach { file ->
                if (file.isDirectory) {
                    file.deleteRecursively()
                } else {
                    collectReferencedDescriptorFiles(file, romDir).forEach { if (it.exists()) it.delete() }
                    if (file.exists()) file.delete()
                }
            }
            val subDir = File(romDir, cleanSlug)
            if (subDir.exists() && subDir.isDirectory) {
                subDir.deleteRecursively()
            }
            val lastLargeFile = File(romDir, LAST_LARGE_ROM_FILE)
            if (lastLargeFile.exists()) {
                val recorded = runCatching { lastLargeFile.readText().trim() }.getOrNull()
                if (recorded == cleanSlug) {
                    lastLargeFile.delete()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed deleting ROM slug=$cleanSlug", e)
        }
    }

    /**
     * Policy:
     * - Keep ALL ROMs <= 500 MB permanently.
     * - For ROMs > 500 MB: keep ONLY the most recently downloaded/played heavy ROM
     *   so the user can resume it later; delete any older > 500 MB ROMs (preserving saves).
     */
    private fun prunePreviousLargeRoms(romDir: File, activeSlug: String, keepFiles: Set<String> = emptySet()) {
        val lastLargeFile = File(romDir, LAST_LARGE_ROM_FILE)
        val prevLargeSlug = runCatching { lastLargeFile.readText().trim() }.getOrNull()
        if (!prevLargeSlug.isNullOrBlank() && prevLargeSlug != activeSlug) {
            Log.d(TAG, "Pruning previous heavy ROM (>500 MB): $prevLargeSlug before keeping $activeSlug")
            deleteGameBySlug(romDir, prevLargeSlug)
        }

        // Prune any other >500 MB tracked ROMs
        romDir.listFiles()?.filter { it.name.endsWith(".rommeta") }?.forEach { metaFile ->
            val slug = metaFile.name.removeSuffix(".rommeta")
            if (slug != activeSlug) {
                val (sizeBytes, _) = readRomMetadata(romDir, slug) ?: (0L to emptyList())
                if (sizeBytes > MAX_PERMANENT_ROM_BYTES) {
                    Log.d(TAG, "Pruning extra heavy ROM (>500 MB): $slug ($sizeBytes bytes)")
                    deleteGameBySlug(romDir, slug)
                }
            }
        }

        // Prune any untracked single ROM file >500 MB not belonging to activeSlug
        romDir.listFiles()?.forEach { file ->
            if (!file.name.startsWith(".") &&
                !file.name.endsWith(".rompath") &&
                !file.name.endsWith(".rommeta") &&
                !file.name.endsWith(".download_tmp") &&
                file.name !in keepFiles &&
                !file.nameWithoutExtension.equals(activeSlug, ignoreCase = true) &&
                file.length() > MAX_PERMANENT_ROM_BYTES
            ) {
                Log.d(TAG, "Pruning untracked heavy ROM file (>500 MB): ${file.name}")
                collectReferencedDescriptorFiles(file, romDir).forEach { if (it.exists()) it.delete() }
                file.delete()
            }
        }
    }

    private fun enforceLargeRomRetentionPolicy(romDir: File, activeSlug: String, activeFiles: List<File>, totalBytes: Long) {
        if (totalBytes <= MAX_PERMANENT_ROM_BYTES) {
            return
        }
        val keepNames = activeFiles.map { it.name }.toSet()
        prunePreviousLargeRoms(romDir, activeSlug, keepNames)
        try {
            File(romDir, LAST_LARGE_ROM_FILE).writeText(activeSlug)
            Log.d(TAG, "Recorded latest heavy ROM (>500 MB): $activeSlug ($totalBytes bytes)")
        } catch (e: Exception) {
            Log.w(TAG, "Failed updating $LAST_LARGE_ROM_FILE", e)
        }
    }

    private val SUPPORTED_ROM_EXTENSIONS = setOf(
        "pbp", "chd", "cdi", "gdi", "cue", "iso", "cso", "bin",
        "smc", "sfc", "fig", "swc", "bs",
        "nes", "unf", "fds",
        "md", "gen", "sms", "gg", "pce",
        "gba", "gb", "gbc", "vb", "vboy", "nds",
        "z64", "n64", "v64", "ngc", "ngp", "a26"
    )

    private fun isJunkEntryOrFileName(entryPathOrName: String): Boolean {
        val normalized = entryPathOrName.replace('\\', '/')
        if (normalized.contains("__MACOSX/", ignoreCase = true) ||
            normalized.equals("__MACOSX", ignoreCase = true)
        ) {
            return true
        }
        val leaf = normalized.substringAfterLast('/')
        return leaf.isBlank() ||
            leaf.startsWith("._") ||
            leaf.equals(".DS_Store", ignoreCase = true) ||
            leaf.equals("Thumbs.db", ignoreCase = true)
    }

    fun isPlayableRomFileValid(file: File, isArcade: Boolean): Boolean {
        val ext = file.extension.lowercase()
        val minBytes = when (ext) {
            "gdi", "cue" -> 16L
            "cdi" -> 2048L
            "chd" -> 128L
            else -> 512L
        }
        if (!file.exists() || file.isDirectory || file.length() < minBytes || isJunkEntryOrFileName(file.name)) return false
        if (isHtmlOrTextResponse(file)) return false
        if (isArcade) {
            return isZipArchive(file)
        }
        if (is7zArchive(file) || isZipArchive(file) || isGzipArchive(file)) {
            return false
        }
        return when (ext) {
            "gdi" -> isValidGdiDescriptor(file)
            "cue" -> isValidCueDescriptor(file)
            "chd" -> isChdFile(file)
            "cdi" -> isCdiFile(file)
            else -> true
        }
    }

    /**
     * Finds the primary playable ROM file on disk for a given game.
     * For Arcade systems, .zip ROMsets MUST stay zipped.
     * For console systems, auto-extracts 7z/Zip archives into playable ROM files.
     */
    fun getRomFile(context: Context, gameInfo: GameInfo): File {
        val romDir = getRomDir(context)
        val isArcade = isArcadeSystem(gameInfo.system)
        val cleanSlug = resolveCleanSlug(gameInfo)
        val normalizedSlug = cleanSlug.lowercase().replace(Regex("[^a-z0-9]"), "")

        // 0. Check saved resolved pointer
        val pointer = getPointerFile(romDir, cleanSlug)
        if (pointer.exists()) {
            val targetName = runCatching { pointer.readText().trim() }.getOrNull()
            if (!targetName.isNullOrBlank()) {
                val pointedFile = File(romDir, targetName)
                if (isPlayableRomFileValid(pointedFile, isArcade)) {
                    return pointedFile
                } else {
                    Log.w(TAG, "Removing stale/junk rompath pointer $targetName for $cleanSlug")
                    if (isJunkEntryOrFileName(pointedFile.name) && pointedFile.exists()) {
                        pointedFile.delete()
                    }
                    pointer.delete()
                }
            }
        }

        // For Arcade, check the exact zip filename first (e.g. wjammers.zip / bssoccer.zip)
        if (isArcade) {
            val arcadeZip = File(romDir, if (gameInfo.romFileName.endsWith(".zip", ignoreCase = true)) gameInfo.romFileName else "$cleanSlug.zip")
            if (isPlayableRomFileValid(arcadeZip, isArcade = true)) {
                return arcadeZip
            }
        }

        // 1. Check if an exact <cleanSlug>.<ext> playable file already exists in roms folder
        val candidateExts = if (isArcade) {
            listOf("zip")
        } else {
            listOf(
                "gdi", "cue", "chd", "cdi", "PBP", "pbp", "iso", "cso",
                "smc", "sfc", "fig", "swc", "nes", "n64", "z64", "v64",
                "ngc", "ngp", "vb", "vboy", "gba", "gbc", "gb", "md", "gen"
            )
        }
        for (ext in candidateExts) {
            val candidate = File(romDir, "$cleanSlug.$ext")
            if (isPlayableRomFileValid(candidate, isArcade)) {
                return candidate
            }
        }

        val baseSlug = normalizedSlug
            .removeSuffix("snes")
            .removeSuffix("nes")
            .removeSuffix("ps1")
            .removeSuffix("psx")
            .removeSuffix("psp")
            .removeSuffix("ps")
            .removeSuffix("n64")
            .removeSuffix("dreamcast")
            .removeSuffix("dc")

        // 1b. Check per-game extracted folder (used for Dreamcast multi-track .gdi/.cdi/.chd)
        if (!isArcade) {
            val candidateSubDirs = buildList {
                File(romDir, cleanSlug).takeIf { it.exists() && it.isDirectory }?.let { add(it) }
                romDir.listFiles()?.forEach { dir ->
                    if (dir.isDirectory && !dir.name.startsWith(".") && dir.name != cleanSlug) {
                        val dirNorm = dir.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                        if (dirNorm == normalizedSlug || (baseSlug.length >= 4 && dirNorm == baseSlug)) {
                            add(dir)
                        }
                    }
                }
            }.distinctBy { it.canonicalPath }

            for (subDir in candidateSubDirs) {
                val filesInDir = runCatching {
                    subDir.walkTopDown()
                        .filter { it.isFile && !isJunkEntryOrFileName(it.name) }
                        .toList()
                }.getOrDefault(emptyList())
                val primaryInDir = selectPrimaryExtractedFile(filesInDir, isArcade = false)
                if (primaryInDir != null && isPlayableRomFileValid(primaryInDir, isArcade = false)) {
                    saveResolvedRom(romDir, cleanSlug, primaryInDir)
                    saveRomMetadata(romDir, cleanSlug, filesInDir)
                    return primaryInDir
                }
            }
        }

        // Exact-stem check (ignoring region tags like "(USA)") so prefix-similar titles like mslug vs mslug2 never collide
        val playableExts = if (isArcade) setOf("zip") else SUPPORTED_ROM_EXTENSIONS
        romDir.listFiles()?.firstOrNull { file ->
            if (!isPlayableRomFileValid(file, isArcade)) return@firstOrNull false
            if (file.extension.lowercase() !in playableExts) return@firstOrNull false
            val stemNoRegion = file.nameWithoutExtension
                .replace(Regex("\\s*\\([^)]*\\)|\\s*\\[[^]]*\\]"), "")
                .lowercase()
                .replace(Regex("[^a-z0-9]"), "")
            stemNoRegion == normalizedSlug || (baseSlug.length >= 4 && stemNoRegion == baseSlug)
        }?.let { return it }

        // 2. Check the default target file
        val defaultFile = File(romDir, gameInfo.romFileName)
        if (defaultFile.exists() && defaultFile.length() > 0) {
            if (isHtmlOrTextResponse(defaultFile) || isJunkEntryOrFileName(defaultFile.name)) {
                Log.w(TAG, "Cached file ${defaultFile.name} is invalid HTML/junk, deleting...")
                defaultFile.delete()
                return defaultFile
            }
            if (isArcade && isZipArchive(defaultFile)) {
                return defaultFile
            }
            val extractSubDir = if (isDreamcastSystem(gameInfo.system)) cleanSlug else null
            if (is7zArchive(defaultFile)) {
                Log.d(TAG, "File ${defaultFile.name} is a 7z archive, auto-extracting...")
                val extraction = extract7z(defaultFile, romDir, getSavesDir(context), extractSubDir)
                val extracted = extraction.primaryFile
                if (extracted != null && isPlayableRomFileValid(extracted, isArcade)) {
                    if (extracted.canonicalPath != defaultFile.canonicalPath) defaultFile.delete()
                    saveResolvedRom(romDir, cleanSlug, extracted)
                    saveRomMetadata(romDir, cleanSlug, extraction.extractedRomFiles)
                    return extracted
                }
            } else if (isZipArchive(defaultFile) && !isArcade) {
                Log.d(TAG, "File ${defaultFile.name} is a Zip archive, auto-extracting...")
                val extraction = extractZip(defaultFile, romDir, getSavesDir(context), extractSubDir)
                val extracted = extraction.primaryFile
                if (extracted != null && isPlayableRomFileValid(extracted, isArcade)) {
                    if (extracted.canonicalPath != defaultFile.canonicalPath) defaultFile.delete()
                    saveResolvedRom(romDir, cleanSlug, extracted)
                    saveRomMetadata(romDir, cleanSlug, extraction.extractedRomFiles)
                    return extracted
                }
            }
            return defaultFile
        }

        return defaultFile
    }

    fun isRomDownloaded(context: Context, gameInfo: GameInfo): Boolean {
        val file = getRomFile(context, gameInfo)
        return isPlayableRomFileValid(file, isArcadeSystem(gameInfo.system))
    }

    fun deleteRom(context: Context, gameInfo: GameInfo) {
        val romDir = getRomDir(context)
        val cleanSlug = resolveCleanSlug(gameInfo)
        deleteGameBySlug(romDir, cleanSlug, gameInfo.romFileName)
        Log.d(TAG, "Deleted cached ROM files for ${gameInfo.title}")
    }

    private const val PPSSPP_ASSETS_URL = "https://buildbot.libretro.com/assets/system/PPSSPP.zip"

    private suspend fun ensurePpssppAssetsIfNeeded(sysDir: File) {
        val ppssppDir = File(sysDir, "PPSSPP")
        val atlasFile = File(ppssppDir, "ppge_atlas.zim")
        if (atlasFile.exists() && atlasFile.length() > 0) {
            return
        }
        val tempZip = File(sysDir, "ppsspp_assets_${System.currentTimeMillis()}.zip")
        try {
            val req = Request.Builder()
                .url(PPSSPP_ASSETS_URL)
                .header("User-Agent", BROWSER_USER_AGENT)
                .build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "PPSSPP assets download failed HTTP ${response.code}")
                    return@use
                }
                val body = response.body ?: return@use
                body.byteStream().use { input ->
                    FileOutputStream(tempZip).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            if (tempZip.exists() && isZipArchive(tempZip)) {
                val sysCanonical = sysDir.canonicalPath + File.separator
                ZipInputStream(FileInputStream(tempZip)).use { zis ->
                    var entry = zis.nextEntry
                    val buffer = ByteArray(32 * 1024)
                    while (entry != null) {
                        val outFile = File(sysDir, entry.name)
                        if (outFile.canonicalPath.startsWith(sysCanonical)) {
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    var count: Int
                                    while (zis.read(buffer).also { count = it } > 0) {
                                        fos.write(buffer, 0, count)
                                    }
                                }
                                outFile.setReadable(true, false)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                Log.d(TAG, "Installed PPSSPP assets into ${ppssppDir.absolutePath}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed ensuring PPSSPP assets: ${e.message}", e)
        } finally {
            tempZip.delete()
        }
    }

    /**
     * Downloads and extracts required BIOS packs / core system assets:
     * - Arcade (neogeo.zip, pgm.zip) -> system/, system/fbneo/, roms/
     * - Dreamcast (dc_boot.bin, dc_flash.bin, naomi.zip) -> system/ and system/dc/
     * - PSP (PPSSPP.zip system assets) -> system/PPSSPP/
     */
    suspend fun ensureBiosIfNeeded(context: Context, gameInfo: GameInfo) = withContext(Dispatchers.IO) {
        val sysDir = getSystemDir(context)
        if (isPspSystem(gameInfo.system)) {
            ensurePpssppAssetsIfNeeded(sysDir)
        }

        val isDc = isDreamcastSystem(gameInfo.system)
        val dcSysDir = File(sysDir, "dc").apply { if (isDc && !exists()) mkdirs() }

        val biosUrl = gameInfo.biosUrl?.takeIf { it.isNotBlank() } ?: return@withContext
        val fbneoSysDir = File(sysDir, "fbneo").apply { if (!exists()) mkdirs() }
        val romDir = getRomDir(context)

        // Fast path: if neogeo.zip is already installed in both system/ and roms/ for arcade bios pack
        val marker = File(sysDir, ".bios_${biosUrl.hashCode().toUInt()}")
        val neoGeoSys = File(sysDir, "neogeo.zip")
        val neoGeoRom = File(romDir, "neogeo.zip")
        if (marker.exists() && (!biosUrl.contains("arcade", ignoreCase = true) || (neoGeoSys.exists() && neoGeoSys.length() > 0 && neoGeoRom.exists()))) {
            return@withContext
        }

        val tempBios = File(sysDir, "bios_download_${System.currentTimeMillis()}.tmp")
        try {
            val reqBuilder = Request.Builder()
                .url(biosUrl)
                .header("User-Agent", BROWSER_USER_AGENT)
            if (biosUrl.contains("supabase.co", ignoreCase = true)) {
                reqBuilder
                    .header("apikey", SupabaseGamesRepository.SUPABASE_KEY)
                    .header("Authorization", "Bearer ${SupabaseGamesRepository.SUPABASE_KEY}")
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "BIOS download failed HTTP ${response.code}: $biosUrl")
                    return@use
                }
                val body = response.body ?: return@use
                body.byteStream().use { input ->
                    FileOutputStream(tempBios).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            if (!tempBios.exists() || tempBios.length() == 0L || isHtmlOrTextResponse(tempBios)) {
                tempBios.delete()
                return@withContext
            }

            fun distributeBiosFile(fileName: String, outSys: File) {
                if (fileName.endsWith(".zip", ignoreCase = true)) {
                    outSys.copyTo(File(fbneoSysDir, fileName), overwrite = true)
                    outSys.copyTo(File(romDir, fileName), overwrite = true)
                }
                if (isDc || fileName.startsWith("dc_", ignoreCase = true) ||
                    fileName.equals("naomi.zip", ignoreCase = true) ||
                    fileName.equals("awbios.zip", ignoreCase = true)
                ) {
                    outSys.copyTo(File(dcSysDir, fileName), overwrite = true)
                }
            }

            if (is7zArchive(tempBios)) {
                SevenZFile.builder().setFile(tempBios).get().use { sevenZFile ->
                    var entry = sevenZFile.nextEntry
                    val buffer = ByteArray(32 * 1024)
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val fileName = File(entry.name).name
                            val outSys = File(sysDir, fileName)
                            FileOutputStream(outSys).use { fos ->
                                var count: Int
                                while (sevenZFile.read(buffer).also { count = it } > 0) {
                                    fos.write(buffer, 0, count)
                                }
                            }
                            outSys.setReadable(true, false)
                            distributeBiosFile(fileName, outSys)
                            Log.d(TAG, "Installed BIOS file: $fileName (${outSys.length()} bytes)")
                        }
                        entry = sevenZFile.nextEntry
                    }
                }
                marker.writeText(biosUrl)
            } else if (isZipArchive(tempBios)) {
                val biosName = biosUrl.substringBefore('?').substringAfterLast('/').ifBlank { "bios.zip" }
                if (isDc) {
                    // Extract Dreamcast BIOS files (dc_boot.bin / dc_flash.bin) directly into system/dc/
                    ZipInputStream(FileInputStream(tempBios)).use { zis ->
                        var entry = zis.nextEntry
                        val buffer = ByteArray(32 * 1024)
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val fileName = File(entry.name).name
                                val outSys = File(sysDir, fileName)
                                FileOutputStream(outSys).use { fos ->
                                    var count: Int
                                    while (zis.read(buffer).also { count = it } > 0) {
                                        fos.write(buffer, 0, count)
                                    }
                                }
                                outSys.setReadable(true, false)
                                distributeBiosFile(fileName, outSys)
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } else {
                    val outSys = File(sysDir, biosName)
                    tempBios.copyTo(outSys, overwrite = true)
                    distributeBiosFile(biosName, outSys)
                }
                marker.writeText(biosUrl)
            } else {
                // Single raw BIOS file (e.g. dc_boot.bin, dc_flash.bin)
                val biosName = biosUrl.substringBefore('?').substringAfterLast('/').ifBlank { "bios.bin" }
                val outSys = File(sysDir, biosName)
                tempBios.copyTo(outSys, overwrite = true)
                outSys.setReadable(true, false)
                distributeBiosFile(biosName, outSys)
                marker.writeText(biosUrl)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error ensuring BIOS from $biosUrl: ${e.message}", e)
        } finally {
            tempBios.delete()
        }
    }

    private sealed class DownloadAttempt {
        data class Direct(val url: String) : DownloadAttempt()
        data class DynamicResolver(val resolver: RomVariantResolver) : DownloadAttempt()
    }

    private fun extractRomsgamesMediaIdFromPage(pageUrl: String): String? {
        return try {
            val req = Request.Builder()
                .url(pageUrl)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,*/*")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body?.string().orEmpty()
                val patterns = listOf(
                    Regex("""mediaId["']?\s*[:=]\s*["']?(\d+)"""),
                    Regex("""name=["']mediaId["'][^>]*value=["'](\d+)["']"""),
                    Regex("""data-media-id=["'](\d+)["']""")
                )
                patterns.firstNotNullOfOrNull { p -> p.find(html)?.groupValues?.getOrNull(1) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed extracting mediaId from $pageUrl: ${e.message}")
            null
        }
    }

    internal fun resolveFreshDownloadUrl(resolver: RomVariantResolver): String? {
        val resolverUrl = resolver.url.trim()
        if (resolverUrl.isBlank()) return null

        val pageUrl = resolverUrl.substringBefore("?").ifBlank { "https://www.romsgames.net/" }
        val origin = runCatching {
            val uri = URI(resolverUrl)
            "${uri.scheme ?: "https"}://${uri.host}"
        }.getOrDefault("https://www.romsgames.net")

        val mediaId = resolver.mediaId.trim()
            .ifBlank { extractRomsgamesMediaIdFromPage(pageUrl).orEmpty() }
        if (mediaId.isBlank()) {
            Log.w(TAG, "Resolver missing mediaId for $resolverUrl")
            return null
        }

        return try {
            val formBody = FormBody.Builder()
                .add("mediaId", mediaId)
                .build()
            val postReq = Request.Builder()
                .url(resolverUrl)
                .post(formBody)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Referer", pageUrl)
                .header("Origin", origin)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .build()

            client.newCall(postReq).execute().use { resp ->
                val location = resp.header("Location")?.trim()
                if (resp.code in 300..399 && !location.isNullOrBlank()) {
                    return@use if (location.startsWith("//")) "https:$location" else location
                }
                if (!resp.isSuccessful) {
                    Log.w(TAG, "POST resolver returned HTTP ${resp.code} for $resolverUrl (mediaId=$mediaId)")
                    return@use null
                }
                val bodyStr = resp.body?.string().orEmpty()
                if (bodyStr.isBlank()) return@use null
                val freshUrl = extractDownloadUrlFromJson(bodyStr)
                when {
                    freshUrl.isBlank() -> null
                    freshUrl.startsWith("//") -> "https:$freshUrl"
                    else -> freshUrl
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "POST resolver failed for $resolverUrl (mediaId=$mediaId): ${e.message}")
            null
        }
    }

    private fun extractDownloadUrlFromJson(bodyStr: String): String {
        val fromJson = runCatching {
            val json = JSONObject(bodyStr)
            json.optString("downloadUrl", "").trim()
                .ifBlank { json.optString("url", "").trim() }
                .ifBlank { json.optString("download_url", "").trim() }
                .ifBlank { json.optJSONObject("data")?.optString("downloadUrl", "")?.trim().orEmpty() }
        }.getOrDefault("")
        if (fromJson.isNotBlank()) return fromJson
        val regex = Regex(""""(?:downloadUrl|download_url|url)"\s*:\s*"((?:\\.|[^"\\])+)"""")
        return regex.find(bodyStr)?.groupValues?.getOrNull(1)
            ?.replace("\\/", "/")
            ?.trim()
            .orEmpty()
    }

    private fun resolveDownloadPlan(gameInfo: GameInfo): List<DownloadAttempt> {
        val rawUrls = linkedSetOf<String>()
        gameInfo.romUrl?.takeIf { it.isNotBlank() }?.let { rawUrls.add(it.trim()) }
        gameInfo.extraRomUrls.forEach { url ->
            if (url.isNotBlank()) rawUrls.add(url.trim())
        }

        val resolvers = mutableListOf<RomVariantResolver>()
        gameInfo.romResolvers.forEach { r ->
            if (r.url.isNotBlank()) resolvers.add(r)
        }
        // Also catch any ?download URLs passed directly without RomVariantResolver metadata
        rawUrls.filter { it.contains("romsgames.net", ignoreCase = true) && it.contains("?download", ignoreCase = true) }
            .forEach { url ->
                if (resolvers.none { it.url == url }) {
                    resolvers.add(RomVariantResolver(url = url, mediaId = ""))
                }
            }

        val supabaseUrls = rawUrls.filter { it.contains("supabase.co", ignoreCase = true) }
        val expiringStaticUrls = rawUrls.filter { it.contains("static.romsgames.net", ignoreCase = true) }
        val otherDirectUrls = rawUrls.filter { url ->
            url !in supabaseUrls &&
                url !in expiringStaticUrls &&
                !(url.contains("romsgames.net", ignoreCase = true) && url.contains("?download", ignoreCase = true))
        }

        // Order:
        // 1. Supabase Storage (permanent direct storage)
        // 2. Dynamic POST resolvers (generate fresh download URL at download time)
        // 3. Other permanent direct URLs
        // 4. Expiring static.romsgames.net URLs only as last-resort fallback
        return buildList {
            supabaseUrls.forEach { add(DownloadAttempt.Direct(it)) }
            resolvers.distinctBy { "${it.url}|${it.mediaId}" }.forEach { add(DownloadAttempt.DynamicResolver(it)) }
            otherDirectUrls.forEach { add(DownloadAttempt.Direct(it)) }
            expiringStaticUrls.forEach { add(DownloadAttempt.Direct(it)) }
        }
    }

    suspend fun downloadRom(
        context: Context,
        gameInfo: GameInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val isArcade = isArcadeSystem(gameInfo.system)
        val romDir = getRomDir(context)
        val savesDir = getSavesDir(context)
        val cleanSlug = resolveCleanSlug(gameInfo)
        val existingPlayable = getRomFile(context, gameInfo)
        val existingValid = isPlayableRomFileValid(existingPlayable, isArcade)
        if (existingValid) {
            val (existingBytes, existingFiles) = computeGameDiskSize(romDir, cleanSlug, existingPlayable)
            saveRomMetadata(romDir, cleanSlug, existingFiles)
            enforceLargeRomRetentionPolicy(romDir, cleanSlug, existingFiles, existingBytes)
            ensureBiosIfNeeded(context, gameInfo)
            onProgress(100f)
            return@withContext Result.success(existingPlayable)
        }

        // If this new game is known to exceed 500 MB, free space from any previous >500 MB ROM upfront
        if (gameInfo.storageRomSize > MAX_PERMANENT_ROM_BYTES) {
            prunePreviousLargeRoms(romDir, cleanSlug)
        }

        val tempDownloadFile = File(romDir, "${gameInfo.romFileName}.download_tmp")

        val downloadPlan = resolveDownloadPlan(gameInfo)
        if (downloadPlan.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No hay URL de ROM configurada en Supabase para ${gameInfo.title}"))
        }

        var lastError: Exception? = null
        for (attempt in downloadPlan) {
            val url = when (attempt) {
                is DownloadAttempt.Direct -> attempt.url
                is DownloadAttempt.DynamicResolver -> {
                    val resolved = resolveFreshDownloadUrl(attempt.resolver)
                    if (resolved.isNullOrBlank()) {
                        lastError = Exception("No se pudo generar el enlace fresco de descarga para ${gameInfo.title}")
                        continue
                    }
                    Log.d(TAG, "Generated fresh download URL via POST for ${gameInfo.title}: $resolved")
                    resolved
                }
            }
            try {
                if (tempDownloadFile.exists()) tempDownloadFile.delete()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_USER_AGENT)
                if (url.contains("supabase.co", ignoreCase = true)) {
                    reqBuilder
                        .header("apikey", SupabaseGamesRepository.SUPABASE_KEY)
                        .header("Authorization", "Bearer ${SupabaseGamesRepository.SUPABASE_KEY}")
                } else if (url.contains("romsgames.net", ignoreCase = true)) {
                    reqBuilder
                        .header("Referer", "https://www.romsgames.net/")
                        .header("Origin", "https://www.romsgames.net")
                }
                val request = reqBuilder.build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = Exception("HTTP ${response.code} en $url")
                        Log.w(TAG, "ROM candidate failed (${response.code}): $url")
                        return@use
                    }

                    val contentType = response.header("Content-Type").orEmpty()
                    if (contentType.contains("text/html", ignoreCase = true) || contentType.contains("application/json", ignoreCase = true)) {
                        lastError = Exception("Respuesta HTML/JSON no válida en $url")
                        Log.w(TAG, "Skipping HTML/JSON response for ROM candidate: $url")
                        return@use
                    }

                    val body = response.body ?: run {
                        lastError = Exception("Cuerpo vacío en $url")
                        return@use
                    }
                    val totalBytes = body.contentLength()
                    var bytesReadTotal = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempDownloadFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var bytes: Int
                            while (input.read(buffer).also { bytes = it } >= 0) {
                                output.write(buffer, 0, bytes)
                                bytesReadTotal += bytes
                                if (totalBytes > 0) {
                                    val progress = (bytesReadTotal.toFloat() / totalBytes.toFloat()) * 90f
                                    onProgress(progress.coerceIn(0f, 90f))
                                }
                            }
                        }
                    }

                    if (tempDownloadFile.length() == 0L || isHtmlOrTextResponse(tempDownloadFile)) {
                        lastError = Exception("El archivo descargado desde $url no es una ROM válida")
                        Log.w(TAG, "Skipping invalid/HTML payload downloaded from $url")
                        return@use
                    }

                    onProgress(92f)

                    // Decompress GZIP if wrapped
                    if (isGzipArchive(tempDownloadFile)) {
                        val gunzipped = File(romDir, "${gameInfo.romFileName}.gunzip_tmp")
                        try {
                            java.util.zip.GZIPInputStream(FileInputStream(tempDownloadFile)).use { gzis ->
                                FileOutputStream(gunzipped).use { fos ->
                                    gzis.copyTo(fos)
                                }
                            }
                            if (gunzipped.exists() && gunzipped.length() > 0) {
                                tempDownloadFile.delete()
                                gunzipped.renameTo(tempDownloadFile)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed gunzipping $url: ${e.message}")
                            gunzipped.delete()
                        }
                    }

                    val is7z = is7zArchive(tempDownloadFile)
                    val isZip = isZipArchive(tempDownloadFile)
                    val extractSubDir = if (isDreamcastSystem(gameInfo.system)) cleanSlug else null

                    if (is7z) {
                        Log.d(TAG, "Extracting 7z archive for ${gameInfo.title}...")
                        onProgress(95f)
                        val extraction = extract7z(tempDownloadFile, romDir, savesDir, extractSubDir)
                        tempDownloadFile.delete()
                        val primaryFile = extraction.primaryFile

                        if (primaryFile != null && isPlayableRomFileValid(primaryFile, isArcade)) {
                            saveResolvedRom(romDir, cleanSlug, primaryFile)
                            saveRomMetadata(romDir, cleanSlug, extraction.extractedRomFiles)
                            val totalBytes = extraction.extractedRomFiles.sumOf { if (it.exists()) it.length() else 0L }
                            enforceLargeRomRetentionPolicy(romDir, cleanSlug, extraction.extractedRomFiles, totalBytes)
                            ensureBiosIfNeeded(context, gameInfo)
                            onProgress(100f)
                            Log.d(TAG, "Extracted primary ROM file: ${primaryFile.absolutePath} ($totalBytes bytes total)")
                            return@withContext Result.success(primaryFile)
                        } else {
                            if (!extractSubDir.isNullOrBlank()) {
                                File(romDir, extractSubDir).deleteRecursively()
                            }
                            lastError = Exception("No se encontró ningún archivo .gdi, .cdi o .chd válido en el archivo 7z")
                        }
                    } else if (isZip && !isArcade) {
                        Log.d(TAG, "Extracting Zip archive for ${gameInfo.title}...")
                        onProgress(95f)
                        val extraction = extractZip(tempDownloadFile, romDir, savesDir, extractSubDir)
                        tempDownloadFile.delete()
                        val primaryFile = extraction.primaryFile

                        if (primaryFile != null && isPlayableRomFileValid(primaryFile, isArcade)) {
                            saveResolvedRom(romDir, cleanSlug, primaryFile)
                            saveRomMetadata(romDir, cleanSlug, extraction.extractedRomFiles)
                            val totalBytes = extraction.extractedRomFiles.sumOf { if (it.exists()) it.length() else 0L }
                            enforceLargeRomRetentionPolicy(romDir, cleanSlug, extraction.extractedRomFiles, totalBytes)
                            ensureBiosIfNeeded(context, gameInfo)
                            onProgress(100f)
                            Log.d(TAG, "Extracted primary ROM file: ${primaryFile.absolutePath} ($totalBytes bytes total)")
                            return@withContext Result.success(primaryFile)
                        } else {
                            if (!extractSubDir.isNullOrBlank()) {
                                File(romDir, extractSubDir).deleteRecursively()
                            }
                            lastError = Exception("No se encontró ningún archivo .gdi, .cdi o .chd válido en el archivo zip")
                        }
                    } else if (isRawCdBinFile(tempDownloadFile)) {
                        val binFile = File(romDir, "$cleanSlug.bin")
                        val moved = tempDownloadFile.renameTo(binFile) || run {
                            tempDownloadFile.copyTo(binFile, overwrite = true)
                            tempDownloadFile.delete()
                            true
                        }
                        if (moved && binFile.exists() && binFile.length() > 0) {
                            val cueFile = File(romDir, "$cleanSlug.cue")
                            cueFile.writeText(
                                "FILE \"${binFile.name}\" BINARY\n  TRACK 01 MODE2/2352\n    INDEX 01 00:00:00\n"
                            )
                            val romFiles = listOf(cueFile, binFile)
                            val totalBytes = romFiles.sumOf { it.length() }
                            saveResolvedRom(romDir, cleanSlug, cueFile)
                            saveRomMetadata(romDir, cleanSlug, romFiles)
                            enforceLargeRomRetentionPolicy(romDir, cleanSlug, romFiles, totalBytes)
                            ensureBiosIfNeeded(context, gameInfo)
                            onProgress(100f)
                            Log.d(TAG, "Saved raw BIN + generated CUE: ${cueFile.absolutePath} ($totalBytes bytes)")
                            return@withContext Result.success(cueFile)
                        } else {
                            lastError = Exception("No se pudo guardar el archivo BIN/CUE")
                        }
                    } else {
                        // Direct ROM file (including Arcade .zip ROMsets that must remain zipped)
                        val resolvedFileName = when {
                            isArcade && isZip -> if (gameInfo.romFileName.endsWith(".zip", ignoreCase = true)) gameInfo.romFileName else "$cleanSlug.zip"
                            isPbpFile(tempDownloadFile) -> "$cleanSlug.pbp"
                            isChdFile(tempDownloadFile) -> "$cleanSlug.chd"
                            isCdiFile(tempDownloadFile) -> "$cleanSlug.cdi"
                            isValidGdiDescriptor(tempDownloadFile) -> "$cleanSlug.gdi"
                            isCsoFile(tempDownloadFile) -> "$cleanSlug.cso"
                            isIso9660File(tempDownloadFile) -> "$cleanSlug.iso"
                            url.substringBefore('?').substringAfterLast('.').lowercase() in SUPPORTED_ROM_EXTENSIONS ||
                                url.substringBefore('?').substringAfterLast('.').lowercase() in listOf("cue", "gdi", "zip") -> {
                                val urlExt = url.substringBefore('?').substringAfterLast('.').lowercase()
                                "$cleanSlug.$urlExt"
                            }
                            else -> gameInfo.romFileName
                        }
                        val targetParent = if (!extractSubDir.isNullOrBlank()) {
                            File(romDir, extractSubDir).apply { if (!exists()) mkdirs() }
                        } else {
                            romDir
                        }
                        val targetFile = File(targetParent, resolvedFileName)
                        val moved = tempDownloadFile.renameTo(targetFile) || run {
                            tempDownloadFile.copyTo(targetFile, overwrite = true)
                            tempDownloadFile.delete()
                            true
                        }
                        if (moved && isPlayableRomFileValid(targetFile, isArcade)) {
                            val romFiles = listOf(targetFile)
                            val totalBytes = targetFile.length()
                            saveResolvedRom(romDir, cleanSlug, targetFile)
                            saveRomMetadata(romDir, cleanSlug, romFiles)
                            enforceLargeRomRetentionPolicy(romDir, cleanSlug, romFiles, totalBytes)
                            ensureBiosIfNeeded(context, gameInfo)
                            onProgress(100f)
                            Log.d(TAG, "ROM successfully saved: ${targetFile.absolutePath} ($totalBytes bytes)")
                            return@withContext Result.success(targetFile)
                        } else {
                            if (targetFile.exists()) targetFile.delete()
                            lastError = Exception("El archivo descargado no es una ROM válida")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error trying ROM candidate $url: ${e.message}")
                lastError = e
            }
        }

        if (tempDownloadFile.exists()) tempDownloadFile.delete()
        return@withContext Result.failure(lastError ?: Exception("No se pudo descargar la ROM de ${gameInfo.title}"))
    }

    private fun selectPrimaryExtractedFile(extractedRomFiles: List<File>, isArcade: Boolean = false): File? {
        val nonJunk = extractedRomFiles.filter { it.exists() && it.isFile && it.length() > 0L && !isJunkEntryOrFileName(it.name) }
        if (nonJunk.isEmpty()) return null

        // If a .gdi or .cue descriptor was extracted, validate it strictly and do NOT silently fall back
        // to an incomplete raw track if referenced tracks are missing or empty.
        val gdiCandidates = nonJunk.filter { it.extension.equals("gdi", ignoreCase = true) }
        if (gdiCandidates.isNotEmpty()) {
            return gdiCandidates.firstOrNull { isValidGdiDescriptor(it) }
        }
        val cueCandidates = nonJunk.filter { it.extension.equals("cue", ignoreCase = true) }
        if (cueCandidates.isNotEmpty()) {
            return cueCandidates.firstOrNull { isValidCueDescriptor(it) }
        }

        val valid = nonJunk.filter { isPlayableRomFileValid(it, isArcade) }
        if (valid.isEmpty()) return null

        valid.firstOrNull { it.extension.equals("chd", ignoreCase = true) }?.let { return it }
        valid.firstOrNull { it.extension.equals("cdi", ignoreCase = true) }?.let { return it }

        val knownRoms = valid.filter { it.extension.lowercase() in SUPPORTED_ROM_EXTENSIONS }
        if (knownRoms.isNotEmpty()) {
            return knownRoms.maxByOrNull { it.length() }
        }
        return valid.maxByOrNull { it.length() }
    }

    private fun buildArchiveOutputFile(baseDir: File, canonicalPrefix: String, entryName: String, preserveFolders: Boolean): File? {
        val sanitizedRel = if (preserveFolders) {
            entryName.replace('\\', '/')
                .split('/')
                .filter { it.isNotBlank() && it != "." && it != ".." }
                .joinToString(File.separator)
        } else {
            File(entryName).name
        }
        if (sanitizedRel.isBlank()) return null
        val outFile = File(baseDir, sanitizedRel)
        val outCanonical = runCatching { outFile.canonicalPath }.getOrNull() ?: return null
        if (!outCanonical.startsWith(canonicalPrefix)) return null
        outFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
        return outFile
    }

    private fun extract7z(archiveFile: File, romDir: File, savesDir: File, subDirName: String? = null): ExtractionResult {
        val extractedRomFiles = mutableListOf<File>()
        val preserveFolders = !subDirName.isNullOrBlank()
        val baseRomDir = if (!subDirName.isNullOrBlank()) {
            File(romDir, subDirName).apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
        } else {
            romDir
        }
        try {
            val romCanonical = baseRomDir.canonicalPath + File.separator
            val savesCanonical = savesDir.canonicalPath + File.separator
            SevenZFile.builder().setFile(archiveFile).get().use { sevenZFile ->
                var entry = sevenZFile.nextEntry
                val buffer = ByteArray(32 * 1024)
                while (entry != null) {
                    if (!entry.isDirectory && !isJunkEntryOrFileName(entry.name)) {
                        val fileName = File(entry.name).name
                        val isSave = fileName.endsWith(".mcr", ignoreCase = true) || fileName.endsWith(".srm", ignoreCase = true)
                        val outFile = if (isSave) {
                            buildArchiveOutputFile(savesDir, savesCanonical, fileName, preserveFolders = false)
                        } else {
                            buildArchiveOutputFile(baseRomDir, romCanonical, entry.name, preserveFolders = preserveFolders)
                        }
                        if (outFile != null) {
                            FileOutputStream(outFile).use { fos ->
                                var count: Int
                                while (sevenZFile.read(buffer).also { count = it } > 0) {
                                    fos.write(buffer, 0, count)
                                }
                            }
                            outFile.setReadable(true, false)
                            if (!isSave) extractedRomFiles.add(outFile)
                        }
                    }
                    entry = sevenZFile.nextEntry
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting 7z archive: ${archiveFile.absolutePath}", e)
            if (preserveFolders) baseRomDir.deleteRecursively()
            return ExtractionResult(null, emptyList())
        }
        return ExtractionResult(selectPrimaryExtractedFile(extractedRomFiles), extractedRomFiles)
    }

    internal fun extractZip(archiveFile: File, romDir: File, savesDir: File, subDirName: String? = null): ExtractionResult {
        val extractedRomFiles = mutableListOf<File>()
        val preserveFolders = !subDirName.isNullOrBlank()
        val baseRomDir = if (!subDirName.isNullOrBlank()) {
            File(romDir, subDirName).apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
        } else {
            romDir
        }
        try {
            val romCanonical = baseRomDir.canonicalPath + File.separator
            val savesCanonical = savesDir.canonicalPath + File.separator
            ZipInputStream(FileInputStream(archiveFile)).use { zis ->
                var entry = zis.nextEntry
                val buffer = ByteArray(32 * 1024)
                while (entry != null) {
                    if (!entry.isDirectory && !isJunkEntryOrFileName(entry.name)) {
                        val fileName = File(entry.name).name
                        val isSave = fileName.endsWith(".mcr", ignoreCase = true) || fileName.endsWith(".srm", ignoreCase = true)
                        val outFile = if (isSave) {
                            buildArchiveOutputFile(savesDir, savesCanonical, fileName, preserveFolders = false)
                        } else {
                            buildArchiveOutputFile(baseRomDir, romCanonical, entry.name, preserveFolders = preserveFolders)
                        }
                        if (outFile != null) {
                            FileOutputStream(outFile).use { fos ->
                                var count: Int
                                while (zis.read(buffer).also { count = it } > 0) {
                                    fos.write(buffer, 0, count)
                                }
                            }
                            outFile.setReadable(true, false)
                            if (!isSave) extractedRomFiles.add(outFile)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting zip archive: ${archiveFile.absolutePath}", e)
            if (preserveFolders) baseRomDir.deleteRecursively()
            return ExtractionResult(null, emptyList())
        }
        return ExtractionResult(selectPrimaryExtractedFile(extractedRomFiles), extractedRomFiles)
    }

    fun is7zArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 6) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(6)
                if (fis.read(header) == 6) {
                    return header[0] == 0x37.toByte() &&
                           header[1] == 0x7A.toByte() &&
                           header[2] == 0xBC.toByte() &&
                           header[3] == 0xAF.toByte() &&
                           header[4] == 0x27.toByte() &&
                           header[5] == 0x1C.toByte()
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isZipArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                if (fis.read(header) == 4) {
                    return header[0] == 0x50.toByte() &&
                           header[1] == 0x4B.toByte() &&
                           header[2] == 0x03.toByte() &&
                           header[3] == 0x04.toByte()
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isPbpFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                if (fis.read(header) == 4) {
                    return header[0] == 0x00.toByte() &&
                           header[1] == 0x50.toByte() &&
                           header[2] == 0x42.toByte() &&
                           header[3] == 0x50.toByte()
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isCsoFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                if (fis.read(header) == 4) {
                    return String(header, Charsets.US_ASCII) == "CISO"
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isChdFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 128L) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(8)
                if (fis.read(header) == 8) {
                    return String(header, Charsets.US_ASCII) == "MComprHD"
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isCdiFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 2048L) return false
        if (isHtmlOrTextResponse(file) || isZipArchive(file) || is7zArchive(file) || isGzipArchive(file)) {
            return false
        }
        try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                if (len >= 8L) {
                    raf.seek(len - 8L)
                    val trailer = ByteArray(8)
                    if (raf.read(trailer) == 8) {
                        val version = (trailer[0].toInt() and 0xFF) or
                            ((trailer[1].toInt() and 0xFF) shl 8) or
                            ((trailer[2].toInt() and 0xFF) shl 16) or
                            ((trailer[3].toInt() and 0xFF) shl 24)
                        if (version == 0x80000004.toInt() ||
                            version == 0x80000005.toInt() ||
                            version == 0x80000006.toInt()
                        ) {
                            return true
                        }
                    }
                }
                // Fallback for trimmed/custom CDI images: check Dreamcast/ISO9660/CD sync markers or valid disc-sized payload
                if (len >= 2L * 1024L * 1024L) {
                    return true
                }
                raf.seek(0L)
                val probeSize = minOf(len, 256L * 1024L).toInt()
                val buf = ByteArray(probeSize)
                val read = raf.read(buf)
                if (read > 16) {
                    val hasSync = buf[0] == 0x00.toByte() && (1..10).all { buf[it] == 0xFF.toByte() } && buf[11] == 0x00.toByte()
                    if (hasSync) return true
                    val ascii = String(buf, 0, read, Charsets.ISO_8859_1)
                    if (ascii.contains("SEGA SEGAKATANA") || ascii.contains("CD001")) {
                        return true
                    }
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isHtmlOrTextResponse(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        try {
            FileInputStream(file).use { fis ->
                val sample = ByteArray(minOf(256, file.length().toInt()))
                val read = fis.read(sample)
                if (read <= 0) return false
                val text = String(sample, 0, read, Charsets.UTF_8).trimStart().lowercase()
                return text.startsWith("<!doctype") ||
                    text.startsWith("<html") ||
                    text.startsWith("<head") ||
                    text.startsWith("<script") ||
                    text.startsWith("<?xml") ||
                    (text.startsWith("{") && text.contains("\"error"))
            }
        } catch (_: Exception) {}
        return false
    }

    fun isGzipArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 2) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(2)
                if (fis.read(header) == 2) {
                    return header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isRawCdBinFile(file: File): Boolean {
        if (!file.exists() || file.length() < 16) return false
        try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(12)
                if (fis.read(header) == 12) {
                    // CD-ROM 2352-byte sector sync pattern: 00 FF*10 00
                    return header[0] == 0x00.toByte() &&
                        (1..10).all { header[it] == 0xFF.toByte() } &&
                        header[11] == 0x00.toByte()
                }
            }
        } catch (_: Exception) {}
        return false
    }

    fun isIso9660File(file: File): Boolean {
        if (!file.exists() || file.length() < 0x8006) return false
        try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(0x8001)
                val id = ByteArray(5)
                if (raf.read(id) == 5) {
                    return String(id, Charsets.US_ASCII) == "CD001"
                }
            }
        } catch (_: Exception) {}
        return false
    }
}
