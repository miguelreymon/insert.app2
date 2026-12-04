package com.example.dashboard

import android.content.Context
import com.example.model.GameInfo
import org.json.JSONArray
import org.json.JSONObject

data class RecentGameEntry(
    val id: String,
    val title: String,
    val system: String,
    val whenLabel: String,
    val timeLabel: String,
    val progressPct: Int,
    val coverUrlOrAsset: String
)

object RecentGamesManager {
    private const val PREFS_NAME = "insert_coins_recent_games"
    private const val KEY_LIST = "recent_list_json"

    private val FALLBACK_RECENTS = listOf(
        RecentGameEntry("mk8", "Mario Kart 8 Deluxe", "Switch", "Hace 2 h", "14 h", 62, "asset:cov/mk8.webp"),
        RecentGameEntry("botw", "Breath of the Wild", "Wii U", "Ayer", "38 h", 38, "asset:cov/botw.webp"),
        RecentGameEntry("odyssey", "Super Mario Odyssey", "Switch", "Hace 3 días", "22 h", 85, "asset:cov/odyssey.webp")
    )

    fun recordPlayedGame(context: Context, gameInfo: GameInfo) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = loadStoredRecents(context).toMutableList()
        current.removeAll { it.title.equals(gameInfo.title, ignoreCase = true) }
        val entry = RecentGameEntry(
            id = gameInfo.id.ifBlank { gameInfo.title.lowercase().replace(" ", "-") },
            title = gameInfo.title,
            system = gameInfo.system,
            whenLabel = "Reciente",
            timeLabel = "Guardado",
            progressPct = 50,
            coverUrlOrAsset = gameInfo.coverUrl.orEmpty()
        )
        current.add(0, entry)
        val trimmed = current.take(6)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("system", item.system)
                    put("whenLabel", item.whenLabel)
                    put("timeLabel", item.timeLabel)
                    put("progressPct", item.progressPct)
                    put("coverUrlOrAsset", item.coverUrlOrAsset)
                }
            )
        }
        prefs.edit().putString(KEY_LIST, arr.toString()).apply()
    }

    private fun loadStoredRecents(context: Context): List<RecentGameEntry> {
        val prefs = context.getSharedPreferences(PREFS_THEME_OR_RECENTS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RecentGameEntry(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    system = o.optString("system"),
                    whenLabel = o.optString("whenLabel", "Reciente"),
                    timeLabel = o.optString("timeLabel", "Guardado"),
                    progressPct = o.optInt("progressPct", 45),
                    coverUrlOrAsset = o.optString("coverUrlOrAsset")
                )
            }
        }.getOrDefault(emptyList())
    }

    private const val PREFS_THEME_OR_RECENTS = PREFS_NAME

    fun getDisplayRecents(context: Context, supabaseCatalog: List<GameInfo>): List<RecentGameEntry> {
        val stored = loadStoredRecents(context)
        if (stored.isNotEmpty()) {
            return stored.take(3).map { item ->
                val live = supabaseCatalog.firstOrNull { it.title.equals(item.title, ignoreCase = true) }
                if (live != null && !live.coverUrl.isNullOrBlank()) {
                    item.copy(coverUrlOrAsset = live.coverUrl)
                } else item
            }
        }
        // If Supabase has games, build top 3 playable recents from live catalog if user hasn't played yet,
        // or keep the exact visual defaults when catalog is empty
        return if (supabaseCatalog.isNotEmpty()) {
            supabaseCatalog.take(3).mapIndexed { idx, g ->
                RecentGameEntry(
                    id = g.id,
                    title = g.title,
                    system = g.system,
                    whenLabel = when (idx) {
                        0 -> "Recomendado"
                        1 -> "Popular"
                        else -> "Clásico"
                    },
                    timeLabel = g.year.ifBlank { "Supabase" },
                    progressPct = listOf(62, 38, 85)[idx % 3],
                    coverUrlOrAsset = g.coverUrl.orEmpty()
                )
            }
        } else {
            FALLBACK_RECENTS
        }
    }
}
