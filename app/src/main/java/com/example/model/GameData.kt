package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.data.SupabaseGamesRepository
import kotlin.math.abs

data class RomVariantResolver(
    val url: String,
    val mediaId: String = "",
    val code: String = "save_game_resolver",
    val label: String = ""
)

data class GameInfo(
    val id: String = "",
    val title: String,
    val system: String,
    val year: String,
    val genre: String,
    val fileSize: String,
    val description: String,
    val romFileName: String,
    val webGameUrl: String,
    val coverResId: Int? = null,
    val coverUrl: String? = null,
    val romUrl: String? = null,
    val extraRomUrls: List<String> = emptyList(),
    val romResolvers: List<RomVariantResolver> = emptyList(),
    val biosUrl: String? = null,
    val storageRomSize: Long = 0L,
    val language: String = "",
    val translationInfo: String = "Supabase Database"
)

data class RetroSystem(
    val id: Int,
    val name: String,
    val color: Color,
    val baseHue: Float,
    val iconResId: Int,
    val games: List<String>
)

// No local/offline fallback catalog: everything comes exclusively from Supabase.
val SUPABASE_INITIAL_GAMES: List<GameInfo> = emptyList()
val SYSTEM_LIST: List<RetroSystem> = emptyList()

/**
 * Searches exclusively within the live Supabase games catalog.
 */
fun searchGames(query: String, filterSystem: String? = null): List<GameInfo> {
    val catalog = SupabaseGamesRepository.gamesList.value
    val cleanQuery = query.trim().lowercase()
    if (cleanQuery.isEmpty()) {
        return if (filterSystem != null) {
            catalog.filter { it.system.equals(filterSystem, ignoreCase = true) }
        } else {
            catalog
        }
    }

    return catalog.filter { game ->
        val matchesSystem = filterSystem == null || game.system.equals(filterSystem, ignoreCase = true)
        val matchesQuery = game.title.lowercase().contains(cleanQuery) ||
            game.system.lowercase().contains(cleanQuery) ||
            game.genre.lowercase().contains(cleanQuery) ||
            game.description.lowercase().contains(cleanQuery)
        matchesSystem && matchesQuery
    }
}

/**
 * Looks up game details exclusively within the live Supabase games catalog.
 */
fun getGameInfo(title: String, systemName: String): GameInfo {
    val catalog = SupabaseGamesRepository.gamesList.value
    catalog.find { it.title.equals(title, ignoreCase = true) }?.let { return it }
    catalog.find {
        it.title.contains(title, ignoreCase = true) ||
            title.contains(it.title, ignoreCase = true)
    }?.let { return it }

    val cleanSlug = title.lowercase()
        .replace(" ", "-")
        .replace(":", "")
        .replace("'", "")
    val ext = when {
        systemName.contains("Arcade", ignoreCase = true) || systemName.contains("MAME", ignoreCase = true) || systemName.contains("FBNeo", ignoreCase = true) -> "zip"
        systemName.contains("64", ignoreCase = true) -> "n64"
        systemName.contains("NeoGeo Pocket", ignoreCase = true) || systemName.contains("NGP", ignoreCase = true) -> "ngc"
        systemName.contains("Advance", ignoreCase = true) || systemName.contains("GBA", ignoreCase = true) -> "gba"
        systemName.contains("Mega", ignoreCase = true) || systemName.contains("Genesis", ignoreCase = true) -> "md"
        systemName.contains("NES", ignoreCase = true) && !systemName.contains("Super", ignoreCase = true) -> "nes"
        systemName.contains("Super", ignoreCase = true) || systemName.contains("SNES", ignoreCase = true) -> "smc"
        systemName.contains("PSP", ignoreCase = true) || systemName.contains("PlayStation Portable", ignoreCase = true) -> "iso"
        systemName.contains("Dreamcast", ignoreCase = true) || systemName.equals("DC", ignoreCase = true) -> "chd"
        systemName.contains("PlayStation", ignoreCase = true) || systemName.contains("PS", ignoreCase = true) -> "PBP"
        else -> "rom"
    }

    return GameInfo(
        id = cleanSlug,
        title = title,
        system = systemName,
        year = "",
        genre = "Retro",
        fileSize = "",
        description = "",
        romFileName = "$cleanSlug.$ext",
        webGameUrl = "",
        translationInfo = "Supabase Database"
    )
}

/**
 * Converts HSL (hue: 0-360, saturation: 0-1, lightness: 0-1) to Compose Color.
 */
fun hslToColor(hue: Float, saturation: Float, lightness: Float, alpha: Float = 1f): Color {
    val hNorm = ((hue % 360f) + 360f) % 360f
    val c = (1f - abs(2f * lightness - 1f)) * saturation
    val x = c * (1f - abs((hNorm / 60f) % 2f - 1f))
    val m = lightness - c / 2f
    val (r1, g1, b1) = when {
        hNorm < 60f -> Triple(c, x, 0f)
        hNorm < 120f -> Triple(x, c, 0f)
        hNorm < 180f -> Triple(0f, c, x)
        hNorm < 240f -> Triple(0f, x, c)
        hNorm < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha
    )
}
