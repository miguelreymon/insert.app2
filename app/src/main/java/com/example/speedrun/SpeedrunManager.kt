package com.example.speedrun

import android.content.Context
import android.util.Log
import com.swordfish.libretrodroid.GLRetroView
import java.io.File
import kotlin.random.Random

data class SpeedrunState(
    val currentAttempt: Int = 1,
    val kingName: String = "Rey Leo",
    val kingTimeMs: Long = 48320L, // 00:48.32
    val personalBestMs: Long? = null,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val progress: Float = 0.35f, // 0.0 to 1.0 (approximated along 1-1)
    val isCompleted: Boolean = false,
    val hasCustomSaveState: Boolean = false,
    val challengeCode: String = "SMB1-8F2K"
)

object SpeedrunManager {
    private const val TAG = "SpeedrunManager"
    private const val PREFS_NAME = "insert_coins_speedrun_prefs"
    private const val KEY_ATTEMPTS = "smb1_attempts"
    private const val KEY_PERSONAL_BEST = "smb1_personal_best"
    private const val SAVE_STATE_FILENAME = "speedrun_smb_1_1.state"

    fun getAttempts(context: Context, pin: String? = null): Int {
        val activePin = pin ?: com.example.data.UserProfileManager.currentProfile.value.pin
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt("${activePin}_$KEY_ATTEMPTS", 1)
    }

    fun incrementAttempts(context: Context, pin: String? = null): Int {
        val activePin = pin ?: com.example.data.UserProfileManager.currentProfile.value.pin
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getInt("${activePin}_$KEY_ATTEMPTS", 1)
        val next = current + 1
        prefs.edit().putInt("${activePin}_$KEY_ATTEMPTS", next).apply()
        com.example.data.UserProfileManager.recordSpeedrunAttempt(context, activePin, next, null)
        return next
    }

    fun getPersonalBest(context: Context, pin: String? = null): Long? {
        val activePin = pin ?: com.example.data.UserProfileManager.currentProfile.value.pin
        val profileRecord = com.example.data.UserProfileManager.currentProfile.value.let {
            if (it.pin == activePin) it.speedrunRecordMs else null
        }
        if (profileRecord != null && profileRecord > 0) return profileRecord

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val best = prefs.getLong("${activePin}_$KEY_PERSONAL_BEST", -1L)
        return if (best > 0) best else null
    }

    fun savePersonalBest(context: Context, timeMs: Long, pin: String? = null): Boolean {
        val activePin = pin ?: com.example.data.UserProfileManager.currentProfile.value.pin
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getLong("${activePin}_$KEY_PERSONAL_BEST", -1L)
        val isNewRecord = current <= 0 || timeMs < current
        if (isNewRecord) {
            prefs.edit().putLong("${activePin}_$KEY_PERSONAL_BEST", timeMs).apply()
        }
        val attempts = getAttempts(context, activePin)
        com.example.data.UserProfileManager.recordSpeedrunAttempt(context, activePin, attempts, timeMs)
        return isNewRecord
    }

    fun hasSavedState(context: Context): Boolean {
        val file = File(context.filesDir, SAVE_STATE_FILENAME)
        return file.exists() && file.length() > 0
    }

    fun getSavedStateBytes(context: Context): ByteArray? {
        val file = File(context.filesDir, SAVE_STATE_FILENAME)
        return if (file.exists() && file.length() > 0) {
            try {
                file.readBytes()
            } catch (e: Exception) {
                Log.e(TAG, "Error reading save state", e)
                null
            }
        } else null
    }

    fun saveStateFromRetroView(context: Context, retroView: GLRetroView): Boolean {
        return try {
            val bytes = retroView.serializeState()
            if (bytes != null && bytes.isNotEmpty()) {
                val file = File(context.filesDir, SAVE_STATE_FILENAME)
                file.writeBytes(bytes)
                Log.d(TAG, "Saved speedrunner start state: ${bytes.size} bytes to ${file.absolutePath}")
                true
            } else {
                Log.w(TAG, "serializeState returned null or empty bytes")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to serialize state", e)
            false
        }
    }

    fun loadStateIntoRetroView(context: Context, retroView: GLRetroView): Boolean {
        val bytes = getSavedStateBytes(context) ?: return false
        return try {
            val success = retroView.unserializeState(bytes)
            Log.d(TAG, "unserializeState result: $success")
            success
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unserialize state", e)
            false
        }
    }

    fun generateChallengeCode(): String {
        val chars = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val suffix = (1..4).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "SMB1-$suffix"
    }

    fun formatTime(timeMs: Long): String {
        val totalSeconds = timeMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val millis = (timeMs % 1000) / 10
        return String.format("%02d:%02d.%02d", minutes, seconds, millis)
    }

    fun formatDeltaSeconds(deltaMs: Long): String {
        val absSeconds = kotlin.math.abs(deltaMs) / 1000.0
        return String.format("%.1f", absSeconds)
    }
}
