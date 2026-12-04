package com.example.dashboard

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.model.GameInfo
import com.example.data.SupabaseGamesRepository
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

data class DashboardAccentPalette(
    val id: Int,
    val a1: Color,
    val a2: Color,
    val aMid: Color
)

val DASHBOARD_PALETTES = listOf(
    DashboardAccentPalette(0, Color(0xFF1F8BFF), Color(0xFFFF3B30), Color(0xFFFF8A80)),
    DashboardAccentPalette(1, Color(0xFF7AC943), Color(0xFF2E8A27), Color(0xFFB9FF8C)),
    DashboardAccentPalette(2, Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFF0ABFC)),
    DashboardAccentPalette(3, Color(0xFFFFB300), Color(0xFFFF5722), Color(0xFFFFD180))
)

data class DashboardThemeConfig(
    val isLight: Boolean = true,
    val accentIndex: Int = 3,
    val brightness: Float = 0.82f,
    val universeName: String? = null,
    val cameraEnabled: Boolean = false
) {
    val palette: DashboardAccentPalette
        get() = DASHBOARD_PALETTES[accentIndex.coerceIn(0, DASHBOARD_PALETTES.lastIndex)]
}

data class DashboardTopGame(
    val title: String,
    val year: String,
    val genre: String,
    val developer: String,
    val synopsis: String,
    val badge: String?,
    val coverUrl: String,
    val coverAsset: String?,
    val shotUrl: String?,
    val shotAsset: String?
)

data class DashboardConsole(
    val key: String,
    val iconKey: String,
    val name: String,
    val shortName: String,
    val watermark: String,
    val maker: String,
    val year: Int,
    val tagline: String,
    val sizeLabel: String,
    val ctaLabel: String,
    val badgeLabel: String,
    val hideMakerChip: Boolean,
    val s1: Color,
    val s2: Color,
    val accent: Color,
    val glow1: Color,
    val glow2: Color,
    val badgeBg: Color,
    val bgColor: Color,
    val charUrl: String?,
    val charAsset: String?,
    val topGames: List<DashboardTopGame>
)

data class CarouselConsoleEntry(
    val label: String,
    val iconKey: String,
    val consoleKey: String
)

data class DashboardUniverse(
    val name: String,
    val subtitle: String,
    val avatarKey: String,
    val c1: Color,
    val c2: Color,
    val ring: Color,
    val accent: Color
)

data class ChallengeItem(
    val imgKey: String,
    val title: String,
    val kind: String,
    val color: Color,
    val meta: String,
    val big: String,
    val small: String
)

val DASHBOARD_UNIVERSES = listOf(
    DashboardUniverse("Mario", "Castillo Peach", "mario", Color(0xFF1F5FC4), Color(0xFF0C2552), Color(0xFF6CB4FF), Color(0xFFE52521)),
    DashboardUniverse("Zelda", "Hyrule", "zelda", Color(0xFF1C9B66), Color(0xFF0B4A36), Color(0xFF5FE0A0), Color(0xFF2E8A27)),
    DashboardUniverse("Pokémon", "Kanto", "poke", Color(0xFF6B5A1C), Color(0xFF2E2A14), Color(0xFFFFD84A), Color(0xFFFFCB05)),
    DashboardUniverse("Animal Crossing", "Cafetería", "ac", Color(0xFF169660), Color(0xFF0B3F30), Color(0xFF6EE8B0), Color(0xFF7AC943)),
    DashboardUniverse("Donkey Kong", "Isla DK", "dk", Color(0xFF7A3F1C), Color(0xFF3A1C12), Color(0xFFFF9A4A), Color(0xFFC9552B)),
    DashboardUniverse("Kirby", "Dream Land", "kirby", Color(0xFF8A2F6A), Color(0xFF3F1636), Color(0xFFFF9AD5), Color(0xFFEC4899)),
    DashboardUniverse("Metroid", "Tallon IV", "metroid", Color(0xFF8A3A1C), Color(0xFF3A1A10), Color(0xFFFF9A5A), Color(0xFFFF5722)),
    DashboardUniverse("Splatoon", "Inkópolis", "splat", Color(0xFF4C2B9A), Color(0xFF1E1248), Color(0xFFB48AFF), Color(0xFFA855F7)),
    DashboardUniverse("Star Fox", "Corneria", "fox", Color(0xFF164E9E), Color(0xFF0A2150), Color(0xFF5AA8FF), Color(0xFF1F8BFF)),
    DashboardUniverse("Xenoblade", "Aionios", "xeno", Color(0xFF2A2A6A), Color(0xFF14143A), Color(0xFF9A8AFF), Color(0xFF5B6CFF)),
    DashboardUniverse("Sonic", "Green Hill", "sonic", Color(0xFF1456B0), Color(0xFF0A2650), Color(0xFF5AB0FF), Color(0xFF1F8BFF)),
    DashboardUniverse("PlayStation", "Especial", "ps", Color(0xFF1F4A9A), Color(0xFF0A1F4E), Color(0xFF7AB0FF), Color(0xFF1F6BFF))
)

val CAROUSEL_CONSOLES = listOf(
    CarouselConsoleEntry("NES", "nes", "nes"),
    CarouselConsoleEntry("Super Nintendo", "snes", "snes"),
    CarouselConsoleEntry("Nintendo 64", "n64", "n64"),
    CarouselConsoleEntry("Game Boy", "gb", "gbc"),
    CarouselConsoleEntry("PS1", "psx", "psx"),
    CarouselConsoleEntry("PS2", "ps2", "ps2"),
    CarouselConsoleEntry("Arcade", "arcade", "arcade"),
    CarouselConsoleEntry("Switch", "sw1", "switch"),
    CarouselConsoleEntry("Nintendo DS", "ds", "ds"),
    CarouselConsoleEntry("3DS", "3ds", "3ds"),
    CarouselConsoleEntry("Wii", "wii", "wii"),
    CarouselConsoleEntry("Wii U", "wiiu", "wiiu"),
    CarouselConsoleEntry("Game Boy Advance", "gba", "gba"),
    CarouselConsoleEntry("GameCube", "gc", "gc"),
    CarouselConsoleEntry("PSP", "psp", "psp"),
    CarouselConsoleEntry("PS Vita", "vita", "psvita"),
    CarouselConsoleEntry("PS3", "ps3", "ps3"),
    CarouselConsoleEntry("PS4", "ps4", "ps4"),
    CarouselConsoleEntry("PS5", "ps5", "ps5"),
    CarouselConsoleEntry("Xbox 360", "x360", "xbox-360"),
    CarouselConsoleEntry("Xbox One", "xone", "xbox-one"),
    CarouselConsoleEntry("Dreamcast", "dc", "dreamcast"),
    CarouselConsoleEntry("Mega Drive", "md", "genesis")
)

val GLOBAL_CHALLENGES = listOf(
    ChallengeItem("mario", "Any% · Mundo 1", "Speedrun", Color(0xFFE52521), "2:14 · Nico", "2d 4h", "1.284 jugadores"),
    ChallengeItem("kirby", "Aguanta 10 oleadas", "Survival", Color(0xFFD6338A), "Mejor 9 · Lucía", "5d", "612 jugadores"),
    ChallengeItem("sonic", "Green Hill · Zona 1", "Time attack", Color(0xFF1F7BE0), "0:41 · Dani", "12h", "894 jugadores")
)

val FRIENDS_CHALLENGES = listOf(
    ChallengeItem("zelda", "Boss Rush sin daño", "1 vs 1", Color(0xFF2E8A27), "Dani te ha retado", "Aceptar", "termina en 3d"),
    ChallengeItem("dk", "Barriles · puntos", "Arcade", Color(0xFFC9552B), "Tú 12k · Lucía 16k", "−3.500", "para superarla"),
    ChallengeItem("metroid", "Tallon IV · 100%", "Speedrun", Color(0xFFE8501A), "Tú 19:40 · Nico 18:02", "+1:38", "de diferencia")
)

object DashboardRepository {
    private const val PREFS_THEME = "insert_coins_dashboard_theme"
    private var cachedConsoles: List<DashboardConsole>? = null
    private var cachedImgMap: Map<String, String>? = null
    private var cachedUniverseAvatars: Map<String, String>? = null
    private var cachedCovMap: Map<String, String>? = null

    fun loadTheme(context: Context): DashboardThemeConfig {
        val prefs = context.getSharedPreferences(PREFS_THEME, Context.MODE_PRIVATE)
        return DashboardThemeConfig(
            isLight = prefs.getBoolean("is_light", true),
            accentIndex = prefs.getInt("accent_index", 3).coerceIn(0, 3),
            brightness = prefs.getFloat("brightness", 0.82f).coerceIn(0.4f, 1.2f),
            universeName = prefs.getString("universe_name", null),
            cameraEnabled = prefs.getBoolean("camera_enabled", false)
        )
    }

    fun saveTheme(context: Context, config: DashboardThemeConfig) {
        context.getSharedPreferences(PREFS_THEME, Context.MODE_PRIVATE).edit()
            .putBoolean("is_light", config.isLight)
            .putInt("accent_index", config.accentIndex)
            .putFloat("brightness", config.brightness)
            .putString("universe_name", config.universeName)
            .putBoolean("camera_enabled", config.cameraEnabled)
            .apply()
    }

    fun loadHttpsPadUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_THEME, Context.MODE_PRIVATE)
        return prefs.getString("https_pad_url", null)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: com.example.data.PadServer.DEFAULT_ONLINE_PAD_URL
    }

    fun saveHttpsPadUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS_THEME, Context.MODE_PRIVATE).edit()
            .putString("https_pad_url", url.trim())
            .apply()
    }

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (cachedConsoles != null) return
        val jsonText = context.assets.open("dashboard/dashboard_data.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val root = JSONObject(jsonText)

        val imgObj = root.optJSONObject("img") ?: JSONObject()
        val imgMap = mutableMapOf<String, String>()
        imgObj.keys().forEach { k -> imgMap[k] = imgObj.getString(k) }
        cachedImgMap = imgMap

        val i2Obj = root.optJSONObject("i2")?.optJSONObject("a") ?: JSONObject()
        val avMap = mutableMapOf<String, String>()
        i2Obj.keys().forEach { k -> avMap[k] = i2Obj.getString(k) }
        cachedUniverseAvatars = avMap

        val covObj = root.optJSONObject("cov") ?: JSONObject()
        val covMap = mutableMapOf<String, String>()
        covObj.keys().forEach { k -> covMap[k] = covObj.getString(k) }
        cachedCovMap = covMap

        val arr = root.optJSONArray("consoles") ?: JSONArray()
        val list = ArrayList<DashboardConsole>(arr.length())
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val sArr = c.optJSONArray("s") ?: JSONArray()
            val s1 = parseCssColor(sArr.optString(0, "#1F8BFF"))
            val s2 = parseCssColor(sArr.optString(1, "#FF5722"))
            val gArr = c.optJSONArray("G") ?: JSONArray()
            val topGames = ArrayList<DashboardTopGame>(gArr.length())
            for (j in 0 until gArr.length()) {
                val g = gArr.getJSONObject(j)
                topGames.add(
                    DashboardTopGame(
                        title = g.optString("t"),
                        year = g.opt("y")?.toString().orEmpty(),
                        genre = g.optString("g"),
                        developer = g.optString("d"),
                        synopsis = g.optString("s"),
                        badge = g.optString("o").takeIf { it.isNotBlank() },
                        coverUrl = g.optString("i"),
                        coverAsset = g.optString("i_asset").takeIf { it.isNotBlank() },
                        shotUrl = g.optString("h").takeIf { it.isNotBlank() },
                        shotAsset = g.optString("h_asset").takeIf { it.isNotBlank() }
                    )
                )
            }
            list.add(
                DashboardConsole(
                    key = c.optString("k"),
                    iconKey = c.optString("ik"),
                    name = c.optString("n"),
                    shortName = c.optString("sh"),
                    watermark = c.optString("wm"),
                    maker = c.optString("mk"),
                    year = c.optInt("y", 0),
                    tagline = c.optString("tg"),
                    sizeLabel = c.optString("sz"),
                    ctaLabel = c.optString("cta"),
                    badgeLabel = c.optString("bd").ifBlank { "Catálogo completo" },
                    hideMakerChip = c.optInt("hm", 0) == 1,
                    s1 = s1,
                    s2 = s2,
                    accent = parseCssColor(c.optString("a", "#FFFFFF")),
                    glow1 = parseCssColor(c.optString("g1", "rgba(31,139,255,0.28)")),
                    glow2 = parseCssColor(c.optString("g2", "rgba(255,87,34,0.26)")),
                    badgeBg = parseCssColor(c.optString("bb", "#FF5722")),
                    bgColor = parseCssColor(c.optString("bg", "#0A0A0C")),
                    charUrl = c.optString("c").takeIf { it.isNotBlank() },
                    charAsset = c.optString("c_asset").takeIf { it.isNotBlank() },
                    topGames = topGames
                )
            )
        }
        cachedConsoles = list
    }

    fun getConsoles(context: Context): List<DashboardConsole> {
        ensureLoaded(context)
        return cachedConsoles.orEmpty()
    }

    fun getConsoleByKey(context: Context, key: String): DashboardConsole? {
        return getConsoles(context).firstOrNull { it.key == key }
    }

    fun getImgAsset(context: Context, key: String): String? {
        ensureLoaded(context)
        return cachedImgMap?.get(key)
    }

    fun getUniverseAvatarAsset(context: Context, key: String): String? {
        ensureLoaded(context)
        return cachedUniverseAvatars?.get(key)
    }

    fun getCovAsset(context: Context, key: String): String? {
        ensureLoaded(context)
        return cachedCovMap?.get(key)
    }
}

fun parseCssColor(raw: String): Color {
    val s = raw.trim()
    if (s.startsWith("#")) {
        val hex = s.removePrefix("#")
        return when (hex.length) {
            3 -> {
                val r = hex[0].digitToInt(16) * 17
                val g = hex[1].digitToInt(16) * 17
                val b = hex[2].digitToInt(16) * 17
                Color(r, g, b)
            }
            6 -> {
                val v = hex.toLong(16).toInt()
                Color(0xFF000000.toInt() or v)
            }
            8 -> Color(hex.toLong(16).toInt())
            else -> Color.White
        }
    }
    if (s.startsWith("rgba", ignoreCase = true) || s.startsWith("rgb", ignoreCase = true)) {
        val inside = s.substringAfter("(").substringBefore(")")
        val parts = inside.split(",").map { it.trim() }
        if (parts.size >= 3) {
            val r = (parts[0].toFloatOrNull() ?: 255f).toInt().coerceIn(0, 255)
            val g = (parts[1].toFloatOrNull() ?: 255f).toInt().coerceIn(0, 255)
            val b = (parts[2].toFloatOrNull() ?: 255f).toInt().coerceIn(0, 255)
            val a = if (parts.size >= 4) ((parts[3].toFloatOrNull() ?: 1f) * 255f).toInt().coerceIn(0, 255) else 255
            return Color(r, g, b, a)
        }
    }
    return Color.White
}

/**
 * Maps any Supabase `system` string to the dashboard console key (`k` in `C`).
 */
fun mapSystemToDashboardKey(systemName: String): String {
    val normalized = Normalizer.normalize(systemName.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("[^a-z0-9]"), "")
    return when {
        normalized in setOf("nes", "nintendones", "nintendoentertainmentsystem", "famicom", "fc") -> "nes"
        normalized in setOf("snes", "supernintendo", "supernes", "sfc", "superfamicom", "supernintendoentertainmentsystem") -> "snes"
        normalized in setOf("n64", "nintendo64") -> "n64"
        normalized in setOf("gba", "gameboyadvance") -> "gba"
        normalized in setOf("gb", "gbc", "gameboy", "gameboycolor") -> "gbc"
        normalized in setOf("vb", "virtualboy", "vboy") -> "vb"
        normalized in setOf("psx", "ps1", "psone", "playstation", "playstation1", "playstationone", "sonyplaystation") -> "psx"
        normalized in setOf("ps2", "playstation2") -> "ps2"
        normalized in setOf("psp", "playstationportable") -> "psp"
        normalized in setOf("psvita", "vita") -> "psvita"
        normalized in setOf("dc", "dreamcast", "segadreamcast") -> "dreamcast"
        normalized in setOf("md", "megadrive", "genesis", "segagenesis", "segamegadrive") -> "genesis"
        normalized in setOf("gc", "gamecube", "nintendogamecube") -> "gc"
        normalized in setOf("ds", "nintendods", "nds") -> "ds"
        normalized in setOf("3ds", "nintendo3ds") -> "3ds"
        normalized in setOf("wii") -> "wii"
        normalized in setOf("wiiu") -> "wiiu"
        normalized in setOf("switch", "nintendoswitch", "sw1") -> "switch"
        normalized in setOf("switch2", "nintendoswitch2", "sw2") -> "switch2"
        normalized in setOf("arcade", "mame", "fbneo", "fba", "neogeo", "maquinitas", "recreativas") ||
            normalized.contains("arcade") || normalized.contains("mame") || normalized.contains("fbneo") -> "arcade"
        else -> ""
    }
}

fun gamesForDashboardConsole(consoleKey: String, catalog: List<GameInfo>): List<GameInfo> {
    if (consoleKey == "arcade") {
        return catalog.filter { mapSystemToDashboardKey(it.system) == "arcade" }
    }
    return catalog.filter { mapSystemToDashboardKey(it.system) == consoleKey }
}

private fun normalizeMatchTitle(raw: String): String =
    Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(".", "")
        .replace("ō", "o")
        .replace("ū", "u")

fun findSupabaseGameMatch(
    title: String,
    consoleKey: String?,
    catalog: List<GameInfo> = SupabaseGamesRepository.gamesList.value
): GameInfo? {
    val cleanTitle = normalizeMatchTitle(title)
    val scoped = if (!consoleKey.isNullOrBlank()) {
        val bySys = gamesForDashboardConsole(consoleKey, catalog)
        if (bySys.isNotEmpty()) bySys else catalog
    } else catalog

    scoped.firstOrNull { normalizeMatchTitle(it.title) == cleanTitle }?.let { return it }
    catalog.firstOrNull { normalizeMatchTitle(it.title) == cleanTitle }?.let { return it }
    scoped.firstOrNull {
        val t = normalizeMatchTitle(it.title)
        t.contains(cleanTitle) || cleanTitle.contains(t)
    }?.let { return it }
    return null
}
