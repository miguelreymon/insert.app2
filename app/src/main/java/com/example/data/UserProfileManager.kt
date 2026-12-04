package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.DEFAULT_PROFILES
import com.example.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object UserProfileManager {
    private const val TAG = "UserProfileManager"
    private const val PREFS_NAME = "insert_coins_user_profiles"
    private const val KEY_LAST_PIN = "last_active_pin"

    val VALID_PINS = setOf("11111", "22222", "33333", "12345")

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val _currentProfile = MutableStateFlow(DEFAULT_PROFILES["11111"]!!)
    val currentProfile: StateFlow<UserProfile> = _currentProfile.asStateFlow()

    fun isValidPin(pin: String): Boolean = pin in VALID_PINS

    fun initialize(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastPin = prefs.getString(KEY_LAST_PIN, "11111") ?: "11111"
        if (isValidPin(lastPin)) {
            _currentProfile.value = loadProfile(context, lastPin)
        }
    }

    fun loginWithPin(context: Context, pin: String): Boolean {
        if (!isValidPin(pin)) return false
        val profile = loadProfile(context, pin)
        _currentProfile.value = profile
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_PIN, pin)
            .apply()

        // Sync with Supabase asynchronously
        CoroutineScope(Dispatchers.IO).launch {
            syncToSupabase(profile)
        }
        return true
    }

    fun loadProfile(context: Context, pin: String): UserProfile {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaultProfile = DEFAULT_PROFILES[pin] ?: DEFAULT_PROFILES["11111"]!!

        val username = prefs.getString("${pin}_username", defaultProfile.username) ?: defaultProfile.username
        val avatarEmoji = prefs.getString("${pin}_avatar_emoji", defaultProfile.avatarEmoji) ?: defaultProfile.avatarEmoji
        val avatarUrl = prefs.getString("${pin}_avatar_url", defaultProfile.avatarUrl)
        val title = prefs.getString("${pin}_title", defaultProfile.title) ?: defaultProfile.title
        val level = prefs.getInt("${pin}_level", defaultProfile.level)
        val gamesPlayed = prefs.getInt("${pin}_games_played", defaultProfile.gamesPlayed)
        val speedrunRecord = prefs.getLong("${pin}_speedrun_record", -1L)
        val speedrunAttempts = prefs.getInt("${pin}_speedrun_attempts", 0)

        return UserProfile(
            pin = pin,
            username = username,
            avatarEmoji = avatarEmoji,
            avatarUrl = if (avatarUrl.isNullOrBlank()) null else avatarUrl,
            title = title,
            level = level,
            gamesPlayed = gamesPlayed,
            speedrunRecordMs = if (speedrunRecord > 0) speedrunRecord else null,
            speedrunAttempts = speedrunAttempts
        )
    }

    fun updateProfile(context: Context, updated: UserProfile) {
        _currentProfile.value = updated
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        prefs.putString("${updated.pin}_username", updated.username)
        prefs.putString("${updated.pin}_avatar_emoji", updated.avatarEmoji)
        prefs.putString("${updated.pin}_avatar_url", updated.avatarUrl ?: "")
        prefs.putString("${updated.pin}_title", updated.title)
        prefs.putInt("${updated.pin}_level", updated.level)
        prefs.putInt("${updated.pin}_games_played", updated.gamesPlayed)
        if (updated.speedrunRecordMs != null) {
            prefs.putLong("${updated.pin}_speedrun_record", updated.speedrunRecordMs)
        }
        prefs.putInt("${updated.pin}_speedrun_attempts", updated.speedrunAttempts)
        prefs.apply()

        // Sync to Supabase
        CoroutineScope(Dispatchers.IO).launch {
            syncToSupabase(updated)
        }
    }

    fun recordSpeedrunAttempt(context: Context, pin: String, attemptNumber: Int, timeMs: Long?) {
        val current = loadProfile(context, pin)
        val best = current.speedrunRecordMs
        val newBest = if (timeMs != null && timeMs > 0) {
            if (best == null || timeMs < best) timeMs else best
        } else best

        val updated = current.copy(
            speedrunAttempts = kotlin.math.max(current.speedrunAttempts, attemptNumber),
            speedrunRecordMs = newBest
        )
        updateProfile(context, updated)
    }

    private fun syncToSupabase(profile: UserProfile) {
        try {
            val json = JSONObject().apply {
                put("id", "user_${profile.pin}")
                put("pin", profile.pin)
                put("username", profile.username)
                put("avatar_emoji", profile.avatarEmoji)
                put("avatar_url", profile.avatarUrl ?: "")
                put("title", profile.title)
                put("level", profile.level)
                put("games_played", profile.gamesPlayed)
                put("speedrun_record_ms", profile.speedrunRecordMs ?: 0L)
                put("speedrun_attempts", profile.speedrunAttempts)
                put("updated_at", System.currentTimeMillis())
            }

            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("${SupabaseGamesRepository.SUPABASE_URL}/profiles")
                .addHeader("apikey", SupabaseGamesRepository.SUPABASE_KEY)
                .addHeader("Authorization", "Bearer ${SupabaseGamesRepository.SUPABASE_KEY}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Log.d(TAG, "Profile for PIN ${profile.pin} successfully synced to Supabase")
                } else {
                    Log.w(TAG, "Supabase profile sync response code: ${response.code} (persisted locally)")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Supabase profile sync offline/unavailable (persisted locally): ${e.message}")
        }
    }
}
