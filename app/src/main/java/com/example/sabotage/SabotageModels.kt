package com.example.sabotage

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.data.UserProfileManager

enum class SabotageType(
    val id: String,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val durationMs: Long,
    val needsPixelMirror: Boolean,
    val badgeColor: Color
) {
    UPSIDE_DOWN(
        id = "upside_down",
        title = "¡MUNDO DEL REVÉS!",
        subtitle = "Pantalla invertida 180°",
        emoji = "🙃",
        durationMs = 5000L,
        needsPixelMirror = true,
        badgeColor = Color(0xFFEF4444)
    ),
    FLASHLIGHT(
        id = "flashlight",
        title = "¡APAGÓN + LINTERNA!",
        subtitle = "Solo ves por el foco móvil",
        emoji = "🔦",
        durationMs = 6000L,
        needsPixelMirror = false,
        badgeColor = Color(0xFFF59E0B)
    ),
    CONFETTI_EMOJIS(
        id = "confetti",
        title = "¡LLUVIA DE CONFETI!",
        subtitle = "Emojis y confeti por toda la tele",
        emoji = "🎉",
        durationMs = 5500L,
        needsPixelMirror = false,
        badgeColor = Color(0xFFEC4899)
    ),
    GRAYSCALE_CRT(
        id = "grayscale",
        title = "¡TELE DE 1985!",
        subtitle = "Blanco y negro con líneas CRT",
        emoji = "📺",
        durationMs = 5000L,
        needsPixelMirror = true,
        badgeColor = Color(0xFF64748B)
    ),
    EARTHQUAKE(
        id = "earthquake",
        title = "¡TERREMOTO BOWSER!",
        subtitle = "Temblor sísmico + vibración",
        emoji = "🌋",
        durationMs = 4500L,
        needsPixelMirror = false,
        badgeColor = Color(0xFFF97316)
    ),
    MIRROR_WORLD(
        id = "mirror",
        title = "¡ESPEJO LOCO!",
        subtitle = "Imagen volteada horizontalmente",
        emoji = "🪞",
        durationMs = 5000L,
        needsPixelMirror = true,
        badgeColor = Color(0xFF8B5CF6)
    );

    companion object {
        const val MAX_PLAYER_SABOTAGES = 5

        fun fromId(id: String): SabotageType? =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
    }
}

data class ActiveSabotageEvent(
    val id: Long,
    val type: SabotageType,
    val startedAtMs: Long,
    val durationMs: Long = type.durationMs
)

data class FakeUpcomingChallenge(
    val id: String,
    val title: String,
    val consoleBadge: String,
    val modeBadge: String,
    val description: String,
    val objective: String,
    val coverAsset: String,
    val accentStart: Color,
    val accentEnd: Color
)

val FAKE_UPCOMING_CHALLENGES = listOf(
    FakeUpcomingChallenge(
        id = "sf2_one_hp",
        title = "Street Fighter II · Último Aliento",
        consoleBadge = "SNES",
        modeBadge = "1 HP · PRÓXIMAMENTE",
        description = "Empiezas cada asalto con la vida parpadeando en rojo y pantalla con zoom dinámico.",
        objective = "Gana 3 combates seguidos sin recibir ni un golpe",
        coverAsset = "res:cover_tekken_2",
        accentStart = Color(0xFFEF4444),
        accentEnd = Color(0xFF991B1B)
    ),
    FakeUpcomingChallenge(
        id = "smw_dark_turbo",
        title = "Super Mario World · Velo Oscuro",
        consoleBadge = "SNES",
        modeBadge = "LINTERNA · PRÓXIMAMENTE",
        description = "Recorre Donut Plains completamente a oscuras guiado solo por una linterna temblorosa.",
        objective = "Supera el nivel en menos de 01:15",
        coverAsset = "res:cover_super_mario_world",
        accentStart = Color(0xFF2563EB),
        accentEnd = Color(0xFF1E3A8A)
    ),
    FakeUpcomingChallenge(
        id = "dkc_earthquake",
        title = "Donkey Kong · Barriles Sísmicos",
        consoleBadge = "SNES",
        modeBadge = "CAOS · PRÓXIMAMENTE",
        description = "Cada barril que lanzas provoca un terremoto de pantalla y lluvia de plátanos gigantes.",
        objective = "Completa Jungle Hijinxs sin perder a Diddy",
        coverAsset = "res:cover_donkey_kong_country",
        accentStart = Color(0xFFD97706),
        accentEnd = Color(0xFF92400E)
    ),
    FakeUpcomingChallenge(
        id = "metroid_glitch",
        title = "Super Metroid · Visor Roto CRT",
        consoleBadge = "SNES",
        modeBadge = "SUPERVIVENCIA · PRÓXIMAMENTE",
        description = "La señal de video cambia aleatoriamente entre blanco y negro, espejo y estática retro.",
        objective = "Derrota al jefe inicial con menos de 50 de energía",
        coverAsset = "res:cover_super_metroid",
        accentStart = Color(0xFF9333EA),
        accentEnd = Color(0xFF581C87)
    )
)

data class SabotageFinalResult(
    val totalScore: Int,
    val rank: String,
    val rankTitle: String,
    val verdict: String,
    val elapsedMs: Long,
    val sabotagesSurvived: Int,
    val livesLost: Int,
    val gameScoreGained: Int,
    val world: Int,
    val isVictory: Boolean,
    val isNewRecord: Boolean,
    val bestRecord: Int
)

object SabotageScoring {
    private const val PREFS_NAME = "insert_coins_sabotage_prefs"
    private const val KEY_BEST_SMB3 = "smb3_sabotage_best_score"

    fun getBestScore(context: Context): Int {
        val pin = UserProfileManager.currentProfile.value.pin
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt("${pin}_$KEY_BEST_SMB3", 0)
    }

    fun calculateAndSaveResult(
        context: Context,
        elapsedMs: Long,
        sabotagesSurvived: Int,
        livesLost: Int,
        gameScoreGained: Int,
        world: Int,
        isVictory: Boolean
    ): SabotageFinalResult {
        val elapsedSec = (elapsedMs / 1000L).toInt().coerceAtLeast(1)
        val baseClear = if (isVictory) 3200 else 900
        val speedBonus = if (isVictory) ((180 - elapsedSec).coerceIn(0, 160) * 18) else 0
        val chaosBonus = sabotagesSurvived * 520
        val noDeathBonus = if (isVictory && livesLost == 0) 1600 else 0
        val livesPenalty = livesLost * 450
        val cartridgeBonus = (gameScoreGained / 10).coerceIn(0, 1500)

        val totalScore = (baseClear + speedBonus + chaosBonus + noDeathBonus + cartridgeBonus - livesPenalty)
            .coerceAtLeast(150)

        val (rank, rankTitle) = when {
            !isVictory && totalScore < 2000 -> "C" to "¡NOS PUDIMOS CONTIGO!"
            !isVictory -> "B" to "¡CAÍSTE CON HONOR!"
            totalScore >= 8500 -> "S+" to "¡LEYENDA DEL CAOS!"
            totalScore >= 6800 -> "S" to "¡INQUEBRANTABLE!"
            totalScore >= 5200 -> "A" to "¡MAESTRO RETRO!"
            totalScore >= 3600 -> "B" to "¡BUEN SUPERVIVIENTE!"
            else -> "C" to "¡POR LOS PELOS!"
        }

        val timeFormatted = formatDuration(elapsedMs)
        val verdict = when {
            !isVictory -> "Aguantaste $sabotagesSurvived sabotajes en $timeFormatted antes de agotar las vidas. ¡Vuelve a intentarlo!"
            livesLost == 0 && sabotagesSurvived >= 4 -> "¡Brutal! Completaste el nivel en $timeFormatted superando $sabotagesSurvived sabotajes sin perder ni una vida."
            sabotagesSurvived >= 2 -> "¡Nivel superado en $timeFormatted! Sobreviviste a $sabotagesSurvived sabotajes en pleno Mundo $world."
            else -> "¡Meta alcanzada en $timeFormatted! Suma aún más puntos aguantando sabotajes extra en el nivel."
        }

        val pin = UserProfileManager.currentProfile.value.pin
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevBest = prefs.getInt("${pin}_$KEY_BEST_SMB3", 0)
        val isNewRecord = totalScore > prevBest
        val finalBest = maxOf(prevBest, totalScore)
        if (isNewRecord) {
            prefs.edit().putInt("${pin}_$KEY_BEST_SMB3", finalBest).apply()
        }

        return SabotageFinalResult(
            totalScore = totalScore,
            rank = rank,
            rankTitle = rankTitle,
            verdict = verdict,
            elapsedMs = elapsedMs,
            sabotagesSurvived = sabotagesSurvived,
            livesLost = livesLost,
            gameScoreGained = gameScoreGained,
            world = world,
            isVictory = isVictory,
            isNewRecord = isNewRecord,
            bestRecord = finalBest
        )
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format("%02d:%02d", mins, secs)
    }
}
