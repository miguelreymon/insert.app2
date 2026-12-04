package com.example.data

import android.util.Log
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.model.GameInfo
import com.example.model.RetroSystem
import com.example.model.RomVariantResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Repository connecting Insert Coins strictly to the user's Supabase REST API.
 * Only games and emulators present in Supabase are displayed.
 */
object SupabaseGamesRepository {
    private const val TAG = "SupabaseGames"
    const val SUPABASE_BASE_URL = "https://jncqbrijyptefsgljwjx.supabase.co"
    const val SUPABASE_URL = "$SUPABASE_BASE_URL/rest/v1"
    const val SUPABASE_STORAGE_PUBLIC_URL = "$SUPABASE_BASE_URL/storage/v1/object/public"
    const val SUPABASE_KEY = "sb_publishable_sDt_KaaLFQwIRcGOTqjHiA_3WIxRQV3"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _gamesList = MutableStateFlow<List<GameInfo>>(emptyList())
    val gamesList: StateFlow<List<GameInfo>> = _gamesList.asStateFlow()

    private val _systemsList = MutableStateFlow<List<RetroSystem>>(emptyList())
    val systemsList: StateFlow<List<RetroSystem>> = _systemsList.asStateFlow()

    // Connection state: null = connecting, true = connected, false = error/disconnected
    private val _isConnected = MutableStateFlow<Boolean?>(null)
    val isConnected: StateFlow<Boolean?> = _isConnected.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _supabaseGamesCount = MutableStateFlow(0)
    val supabaseGamesCount: StateFlow<Int> = _supabaseGamesCount.asStateFlow()

    private fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "Desconocido"
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    private fun org.json.JSONObject.optCleanString(key: String, fallback: String = ""): String {
        if (!has(key) || isNull(key)) return fallback
        val v = optString(key, "").trim()
        return if (v.isEmpty() || v.equals("null", ignoreCase = true)) fallback else v
    }

    private fun buildStorageUrlCandidates(storagePath: String): List<String> {
        val clean = storagePath.trim().trimStart('/').replace(" ", "%20")
        if (clean.isBlank()) return emptyList()
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            return listOf(clean)
        }
        return buildList {
            // Standard public bucket/object form: e.g. storage_rom_path = "roms/snes/toy-story-snes.smc"
            add("$SUPABASE_STORAGE_PUBLIC_URL/$clean")
            // Authenticated Storage object URL (uses apikey + Bearer headers in RomManager)
            add("$SUPABASE_BASE_URL/storage/v1/object/$clean")
            // Fallback nested under "games/" or "roms/" buckets if bucket wasn't part of path
            if (!clean.startsWith("games/", ignoreCase = true)) {
                add("$SUPABASE_STORAGE_PUBLIC_URL/games/$clean")
            }
            if (!clean.startsWith("roms/", ignoreCase = true)) {
                add("$SUPABASE_STORAGE_PUBLIC_URL/roms/$clean")
            }
        }.distinct()
    }

    suspend fun loadGamesFromSupabase() {
        withContext(Dispatchers.IO) {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val pageSize = 1000
                var offset = 0
                val allJsonObjects = mutableListOf<org.json.JSONObject>()
                var failedCode: Int? = null

                while (true) {
                    val request = Request.Builder()
                        .url("$SUPABASE_URL/games?select=*")
                        .addHeader("apikey", SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer $SUPABASE_KEY")
                        .addHeader("Accept", "application/json")
                        .addHeader("Range", "$offset-${offset + pageSize - 1}")
                        .build()

                    var pageCount = 0
                    client.newCall(request).execute().use { response ->
                        val responseBody = response.body?.string()
                        if (response.isSuccessful && !responseBody.isNullOrBlank()) {
                            val jsonArray = JSONArray(responseBody)
                            pageCount = jsonArray.length()
                            for (i in 0 until pageCount) {
                                allJsonObjects.add(jsonArray.getJSONObject(i))
                            }
                        } else if (offset == 0) {
                            failedCode = response.code
                        }
                    }

                    if (failedCode != null || pageCount < pageSize) {
                        break
                    }
                    offset += pageSize
                }

                if (failedCode == null && allJsonObjects.isNotEmpty()) {
                    val supabaseGames = mutableListOf<GameInfo>()

                    for (obj in allJsonObjects) {
                        val id = obj.optCleanString("id")
                        val slug = obj.optCleanString("slug").ifBlank { id }
                        val title = obj.optCleanString("title").ifBlank { slug.ifBlank { "Sin título" } }

                        val emulatorRaw = obj.optCleanString("emulator")
                            .ifBlank { obj.optCleanString("platform") }

                        val year = if (obj.has("year") && !obj.isNull("year")) obj.get("year").toString().takeUnless { it == "null" }.orEmpty() else ""
                        val developer = obj.optCleanString("developer")
                        val publisher = obj.optCleanString("publisher")
                        val genre = obj.optCleanString("genre", "Retro")
                        val language = obj.optCleanString("language")

                        var description = obj.optCleanString("description")
                        if (description.isBlank() && obj.has("long_description") && !obj.isNull("long_description")) {
                            val longArr = obj.optJSONArray("long_description")
                            if (longArr != null) {
                                description = buildList {
                                    for (j in 0 until longArr.length()) {
                                        val part = longArr.optString(j, "").trim()
                                        if (part.isNotBlank() && !part.equals("null", ignoreCase = true)) add(part)
                                    }
                                }.joinToString("\n\n")
                            }
                        }

                        val imageUrlRaw = obj.optCleanString("image_url")
                            .ifBlank { obj.optCleanString("cover_url") }
                        val storageCoverPath = obj.optCleanString("storage_cover_path")
                        val coverUrl = imageUrlRaw.ifBlank {
                            buildStorageUrlCandidates(storageCoverPath).firstOrNull().orEmpty()
                        }.ifBlank { null }

                        val romUrlRaw = obj.optCleanString("rom_url")
                        val storageRomPath = obj.optCleanString("storage_rom_path")
                        val storageRomSize = obj.optLong("storage_rom_size", 0L)
                        val biosUrl = obj.optCleanString("bios_url").ifBlank { null }

                        val variantUrls = mutableListOf<String>()
                        val variantResolvers = mutableListOf<RomVariantResolver>()
                        var fallbackDiscId = ""
                        if (obj.has("rom_variants") && !obj.isNull("rom_variants")) {
                            val variants = obj.optJSONArray("rom_variants")
                            if (variants != null) {
                                for (v in 0 until variants.length()) {
                                    val vObj = variants.optJSONObject(v) ?: continue
                                    val vCode = vObj.optCleanString("code")
                                    val vLabel = vObj.optCleanString("label")
                                    val vMediaId = vObj.optCleanString("disc")
                                        .ifBlank { vObj.optCleanString("media_id") }
                                        .ifBlank { vObj.optCleanString("mediaId") }
                                        .ifBlank { vObj.optCleanString("game_id") }
                                    if (vMediaId.isNotBlank() && fallbackDiscId.isBlank()) {
                                        fallbackDiscId = vMediaId
                                    }
                                    val vUrl = vObj.optCleanString("url")
                                        .ifBlank { vObj.optCleanString("rom_url") }
                                        .ifBlank { buildStorageUrlCandidates(vObj.optCleanString("storage_rom_path")).firstOrNull().orEmpty() }
                                    if (vUrl.isNotBlank()) {
                                        val isResolver = vCode.equals("save_game_resolver", ignoreCase = true) ||
                                            vCode.contains("resolver", ignoreCase = true) ||
                                            (vUrl.contains("romsgames.net", ignoreCase = true) && vUrl.contains("?download", ignoreCase = true))
                                        if (isResolver) {
                                            variantResolvers.add(
                                                RomVariantResolver(
                                                    url = vUrl,
                                                    mediaId = vMediaId.ifBlank { fallbackDiscId },
                                                    code = vCode.ifBlank { "save_game_resolver" },
                                                    label = vLabel
                                                )
                                            )
                                        } else {
                                            variantUrls.add(vUrl)
                                        }
                                    }
                                }
                            }
                        }

                        // Ensure resolvers without disc inherit fallbackDiscId if another variant carried it
                        val normalizedResolvers = variantResolvers.map { resolver ->
                            if (resolver.mediaId.isBlank() && fallbackDiscId.isNotBlank()) {
                                resolver.copy(mediaId = fallbackDiscId)
                            } else {
                                resolver
                            }
                        }.distinctBy { "${it.url}|${it.mediaId}" }

                        val storageRomUrls = buildStorageUrlCandidates(storageRomPath)
                        val primaryRomUrl = storageRomUrls.firstOrNull().orEmpty()
                            .ifBlank { romUrlRaw }
                            .ifBlank { variantUrls.firstOrNull().orEmpty() }
                            .ifBlank { normalizedResolvers.firstOrNull()?.url.orEmpty() }
                            .ifBlank { null }

                        val extraRomUrls = (storageRomUrls + listOfNotNull(romUrlRaw.takeIf { it.isNotBlank() }) + variantUrls)
                            .filter { it.isNotBlank() && it != primaryRomUrl }
                            .distinct()

                        val rawFileSize = obj.optCleanString("file_size")
                        val fileSize = when {
                            rawFileSize.isNotBlank() && rawFileSize != "Desconocido" && rawFileSize != "Original" -> rawFileSize
                            storageRomSize > 0L -> formatByteSize(storageRomSize)
                            else -> "Desconocido"
                        }

                        val fileFormat = obj.optCleanString("file_format")

                        val systemMapped = when (emulatorRaw.uppercase(Locale.ROOT)) {
                            "NES", "NINTENDO NES", "FC", "FAMICOM" -> "Nintendo NES"
                            "SNES", "SUPER NINTENDO", "SFC", "SUPER FAMICOM" -> "Super Nintendo"
                            "PSP", "PLAYSTATION PORTABLE", "SONY PSP", "PPSSPP" -> "PSP"
                            "DREAMCAST", "SEGA DREAMCAST", "DC", "FLYCAST" -> "Dreamcast"
                            "PS", "PS1", "PSX", "PLAYSTATION", "PLAYSTATION 1" -> "PlayStation 1"
                            "N64", "NINTENDO 64" -> "Nintendo 64"
                            "ARCADE", "MAME", "FBNEO", "NEO GEO", "NEOGEO" -> "Arcade"
                            "NGP", "NEOGEO POCKET", "NEO GEO POCKET", "NEOGEO POCKET COLOR" -> "NeoGeo Pocket"
                            "VIRTUAL BOY", "VB", "VIRTUAL_BOY", "VBOY" -> "Virtual Boy"
                            "GBA", "GAME BOY ADVANCE" -> "Game Boy Advance"
                            "GB", "GBC", "GAME BOY", "GAME BOY COLOR" -> "Game Boy"
                            "MD", "MEGADRIVE", "MEGA DRIVE", "GENESIS", "SEGA" -> "Mega Drive"
                            else -> emulatorRaw.ifBlank { "Nintendo NES" }
                        }

                        val urlLower = (primaryRomUrl ?: storageRomPath).lowercase(Locale.ROOT)
                        val ext = when {
                            urlLower.substringBefore('?').endsWith(".7z") -> "7z"
                            urlLower.substringBefore('?').endsWith(".zip") -> "zip"
                            urlLower.substringBefore('?').endsWith(".cue") -> "cue"
                            urlLower.substringBefore('?').endsWith(".gdi") -> "gdi"
                            urlLower.substringBefore('?').endsWith(".chd") -> "chd"
                            urlLower.substringBefore('?').endsWith(".cdi") -> "cdi"
                            urlLower.substringBefore('?').endsWith(".iso") -> "iso"
                            urlLower.substringBefore('?').endsWith(".cso") -> "cso"
                            urlLower.substringBefore('?').endsWith(".pbp") -> "PBP"
                            urlLower.substringBefore('?').endsWith(".nes") -> "nes"
                            urlLower.substringBefore('?').endsWith(".smc") -> "smc"
                            urlLower.substringBefore('?').endsWith(".sfc") -> "sfc"
                            urlLower.substringBefore('?').endsWith(".n64") -> "n64"
                            urlLower.substringBefore('?').endsWith(".z64") -> "z64"
                            urlLower.substringBefore('?').endsWith(".v64") -> "v64"
                            urlLower.substringBefore('?').endsWith(".ngc") -> "ngc"
                            urlLower.substringBefore('?').endsWith(".ngp") -> "ngp"
                            urlLower.substringBefore('?').endsWith(".vb") -> "vb"
                            urlLower.substringBefore('?').endsWith(".vboy") -> "vboy"
                            urlLower.substringBefore('?').endsWith(".gba") -> "gba"
                            urlLower.substringBefore('?').endsWith(".gbc") -> "gbc"
                            urlLower.substringBefore('?').endsWith(".gb") -> "gb"
                            urlLower.substringBefore('?').endsWith(".md") -> "md"
                            urlLower.substringBefore('?').endsWith(".gen") -> "gen"
                            fileFormat.isNotBlank() -> fileFormat
                            systemMapped.equals("Arcade", ignoreCase = true) -> "zip"
                            systemMapped.contains("64", ignoreCase = true) -> "n64"
                            systemMapped.contains("NeoGeo Pocket", ignoreCase = true) -> "ngc"
                            systemMapped.contains("Virtual Boy", ignoreCase = true) -> "vb"
                            systemMapped.contains("Advance", ignoreCase = true) -> "gba"
                            systemMapped.contains("Game Boy", ignoreCase = true) -> "gb"
                            systemMapped.contains("Mega Drive", ignoreCase = true) -> "md"
                            systemMapped.contains("NES", ignoreCase = true) && !systemMapped.contains("Super", ignoreCase = true) -> "nes"
                            systemMapped.contains("Super", ignoreCase = true) -> "smc"
                            systemMapped.equals("PSP", ignoreCase = true) -> "iso"
                            systemMapped.equals("Dreamcast", ignoreCase = true) -> "chd"
                            systemMapped.contains("PlayStation", ignoreCase = true) -> "PBP"
                            else -> "rom"
                        }

                        // Arcade cores (FBNeo / MAME) require the exact short ROMset filename (e.g. bssoccer.zip, wjammers.zip)
                        val urlFileName = (romUrlRaw.ifBlank { storageRomPath })
                            .substringBefore('?')
                            .substringAfterLast('/')
                            .trim()
                        val rawBaseName = slug.ifBlank {
                            title.lowercase(Locale.ROOT)
                                .replace(Regex("[^a-z0-9]+"), "-")
                                .trim('-')
                        }.substringAfterLast('/').ifBlank { "game_${supabaseGames.size}" }
                        val safeBaseName = rawBaseName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        val romFileName = when {
                            systemMapped.equals("Arcade", ignoreCase = true) && urlFileName.contains(".") -> urlFileName
                            safeBaseName.contains(".") -> safeBaseName
                            else -> "$safeBaseName.$ext"
                        }

                            val translationInfo = buildString {
                                val devOrPub = developer.ifBlank { publisher }
                                if (devOrPub.isNotBlank()) append(devOrPub)
                                if (language.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(language)
                                }
                                if (isNotEmpty()) append(" • ")
                                append("Supabase")
                            }

                            supabaseGames.add(
                                GameInfo(
                                    id = id,
                                    title = title,
                                    system = systemMapped,
                                    year = year,
                                    genre = genre,
                                    fileSize = fileSize,
                                    description = description,
                                    romFileName = romFileName,
                                    webGameUrl = "",
                                    coverResId = null,
                                    coverUrl = coverUrl,
                                    romUrl = primaryRomUrl,
                                    extraRomUrls = extraRomUrls,
                                    romResolvers = normalizedResolvers,
                                    biosUrl = biosUrl,
                                    storageRomSize = storageRomSize,
                                    language = language,
                                    translationInfo = translationInfo
                                )
                            )
                        }

                        _gamesList.value = supabaseGames
                        _supabaseGamesCount.value = supabaseGames.size
                        _isConnected.value = true

                        // Build systems list strictly and exclusively from emulators present in Supabase
                        val distinctPlatforms = supabaseGames.map { it.system }.distinct()
                        val dynamicSystems = distinctPlatforms.mapIndexed { index, sysName ->
                            val gamesForSystem = supabaseGames.filter { it.system == sysName }.map { it.title }
                            when {
                                sysName.contains("NES", ignoreCase = true) && !sysName.contains("Super", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFF3AAA35),
                                    baseHue = 120f,
                                    iconResId = R.drawable.console_nes,
                                    games = gamesForSystem
                                )
                                sysName.contains("Super", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFFFC800),
                                    baseHue = 48f,
                                    iconResId = R.drawable.console_snes,
                                    games = gamesForSystem
                                )
                                sysName.equals("PSP", ignoreCase = true) || sysName.contains("PlayStation Portable", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFF17C3B2),
                                    baseHue = 174f,
                                    iconResId = R.drawable.console_psp,
                                    games = gamesForSystem
                                )
                                sysName.contains("Dreamcast", ignoreCase = true) || sysName.equals("DC", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFFF7A1A),
                                    baseHue = 22f,
                                    iconResId = R.drawable.console_dreamcast,
                                    games = gamesForSystem
                                )
                                sysName.contains("PlayStation", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFF0A9BE0),
                                    baseHue = 210f,
                                    iconResId = R.drawable.console_ps1,
                                    games = gamesForSystem
                                )
                                sysName.contains("64", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFC05CFF),
                                    baseHue = 275f,
                                    iconResId = R.drawable.console_n64,
                                    games = gamesForSystem
                                )
                                sysName.contains("Arcade", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFFF6B00),
                                    baseHue = 24f,
                                    iconResId = R.drawable.img_arcade_icon,
                                    games = gamesForSystem
                                )
                                sysName.contains("NeoGeo Pocket", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFF00D2D3),
                                    baseHue = 180f,
                                    iconResId = R.drawable.console_gba,
                                    games = gamesForSystem
                                )
                                sysName.contains("Advance", ignoreCase = true) || sysName.contains("GBA", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFC05CFF),
                                    baseHue = 265f,
                                    iconResId = R.drawable.console_gba,
                                    games = gamesForSystem
                                )
                                sysName.contains("Mega", ignoreCase = true) || sysName.contains("Genesis", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFE8321A),
                                    baseHue = 8f,
                                    iconResId = R.drawable.console_megadrive,
                                    games = gamesForSystem
                                )
                                sysName.contains("Virtual Boy", ignoreCase = true) -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFFFF1E38),
                                    baseHue = 352f,
                                    iconResId = R.drawable.console_gba,
                                    games = gamesForSystem
                                )
                                else -> RetroSystem(
                                    id = index,
                                    name = sysName,
                                    color = Color(0xFF3AAA35),
                                    baseHue = 120f,
                                    iconResId = R.drawable.console_nes,
                                    games = gamesForSystem
                                )
                            }
                        }

                        _systemsList.value = dynamicSystems
                        Log.d(TAG, "Loaded ${supabaseGames.size} games from Supabase across ${dynamicSystems.size} emulators")
                    } else {
                        _gamesList.value = emptyList()
                        _systemsList.value = emptyList()
                        _supabaseGamesCount.value = 0
                        _isConnected.value = false
                        _errorMessage.value = "Error de Supabase (HTTP ${failedCode ?: "?"})"
                        Log.w(TAG, "Supabase request returned status code: $failedCode")
                    }
            } catch (e: Exception) {
                _gamesList.value = emptyList()
                _systemsList.value = emptyList()
                _supabaseGamesCount.value = 0
                _isConnected.value = false
                _errorMessage.value = e.localizedMessage ?: "No se pudo conectar con Supabase"
                Log.w(TAG, "Supabase unavailable: ${e.message}")
            } finally {
                _isLoading.value = false
            }
        }
    }
}
