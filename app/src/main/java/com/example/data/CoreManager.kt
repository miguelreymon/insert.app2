package com.example.data

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object CoreManager {
    private const val TAG = "CoreManager"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun supportsOpenGles3(context: Context?): Boolean {
        if (context == null) return true
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            (am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0x30000) >= 0x30000
        } catch (_: Exception) {
            true
        }
    }

    fun getCoreNameForSystem(system: String, context: Context? = null): String {
        return when {
            system.contains("Arcade", ignoreCase = true) ||
                system.contains("MAME", ignoreCase = true) ||
                system.contains("FBNeo", ignoreCase = true) ||
                system.equals("NeoGeo", ignoreCase = true) -> "fbneo"
            system.contains("64", ignoreCase = true) ||
                system.equals("N64", ignoreCase = true) -> {
                if (supportsOpenGles3(context)) "mupen64plus_next_gles3" else "mupen64plus_next_gles2"
            }
            system.contains("Virtual Boy", ignoreCase = true) ||
                system.equals("VB", ignoreCase = true) ||
                system.equals("VBOY", ignoreCase = true) -> "mednafen_vb"
            system.contains("NeoGeo Pocket", ignoreCase = true) ||
                system.contains("NGP", ignoreCase = true) -> "mednafen_ngp"
            system.contains("Advance", ignoreCase = true) ||
                system.equals("GBA", ignoreCase = true) -> "mgba"
            system.contains("Game Boy", ignoreCase = true) ||
                system.equals("GB", ignoreCase = true) ||
                system.equals("GBC", ignoreCase = true) -> "gambatte"
            system.contains("Mega Drive", ignoreCase = true) ||
                system.contains("MegaDrive", ignoreCase = true) ||
                system.contains("Genesis", ignoreCase = true) ||
                system.equals("MD", ignoreCase = true) -> "genesis_plus_gx"
            system.contains("Super", ignoreCase = true) ||
                system.contains("SNES", ignoreCase = true) ||
                system.contains("SFC", ignoreCase = true) -> "snes9x"
            system.contains("PSP", ignoreCase = true) ||
                system.contains("PlayStation Portable", ignoreCase = true) ||
                system.contains("PPSSPP", ignoreCase = true) -> "ppsspp"
            system.contains("Dreamcast", ignoreCase = true) ||
                system.equals("DC", ignoreCase = true) ||
                system.contains("Flycast", ignoreCase = true) -> "flycast"
            system.contains("PlayStation", ignoreCase = true) ||
                system.contains("PS1", ignoreCase = true) ||
                system.contains("PSX", ignoreCase = true) ||
                system.equals("PS", ignoreCase = true) -> "pcsx_rearmed"
            system.contains("NES", ignoreCase = true) ||
                system.contains("Famicom", ignoreCase = true) -> "fceumm"
            else -> "fceumm"
        }
    }

    fun getFallbackCoreName(system: String, failedCore: String): String? {
        return when {
            system.contains("64", ignoreCase = true) || system.equals("N64", ignoreCase = true) -> {
                when (failedCore) {
                    "mupen64plus_next_gles3" -> "mupen64plus_next_gles2"
                    "mupen64plus_next_gles2" -> "parallel_n64"
                    else -> null
                }
            }
            system.contains("Mega Drive", ignoreCase = true) ||
                system.contains("Genesis", ignoreCase = true) -> {
                if (failedCore == "genesis_plus_gx") "picodrive" else null
            }
            system.contains("Arcade", ignoreCase = true) ||
                system.contains("MAME", ignoreCase = true) ||
                system.contains("FBNeo", ignoreCase = true) -> {
                if (failedCore == "fbneo") "mame2003_plus" else null
            }
            else -> null
        }
    }

    /**
     * Resolves the absolute path to the native libretro core (.so).
     * 1. Checks nativeLibraryDir (packaged in APK via jniLibs)
     * 2. Checks internal app files/cores/ directory
     * 3. Extracts directly from the APK if present
     */
    fun getCorePath(context: Context, system: String, overrideCoreName: String? = null): String? {
        val coreName = overrideCoreName ?: getCoreNameForSystem(system, context)
        val candidateNames = listOf(
            "lib${coreName}_libretro_android.so",
            "${coreName}_libretro_android.so"
        )

        // 1. Try nativeLibraryDir (packaged in APK via jniLibs)
        try {
            val nativeDir = File(context.applicationInfo.nativeLibraryDir)
            for (name in candidateNames) {
                val file = File(nativeDir, name)
                if (file.exists() && file.length() > 0 && file.canRead()) {
                    Log.d(TAG, "Found core in nativeLibraryDir: ${file.absolutePath}")
                    return file.absolutePath
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed searching nativeLibraryDir", e)
        }

        // 2. Try app's private cores folder
        val coresDir = File(context.filesDir, "cores").apply { if (!exists()) mkdirs() }
        for (name in candidateNames) {
            val file = File(coresDir, name)
            if (file.exists() && file.length() > 0 && file.canRead()) {
                Log.d(TAG, "Found core in filesDir/cores: ${file.absolutePath}")
                return file.absolutePath
            }
        }

        // 3. Extract from APK (sourceDir)
        val targetFile = File(coresDir, "lib${coreName}_libretro_android.so")
        try {
            val apkPath = context.applicationInfo.sourceDir
            ZipFile(File(apkPath)).use { zip ->
                val supportedAbis = Build.SUPPORTED_ABIS ?: arrayOf("arm64-v8a", "x86_64", "armeabi-v7a", "x86")
                for (abi in supportedAbis) {
                    for (name in candidateNames) {
                        val entryPath = "lib/$abi/$name"
                        val entry = zip.getEntry(entryPath)
                        if (entry != null) {
                            Log.d(TAG, "Extracting core from APK: $entryPath to ${targetFile.absolutePath}")
                            zip.getInputStream(entry).use { input ->
                                FileOutputStream(targetFile).use { output ->
                                    input.copyTo(output)
                                }
                            }
                            targetFile.setReadable(true, false)
                            targetFile.setExecutable(true, false)
                            return targetFile.absolutePath
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting core from APK", e)
        }

        if (targetFile.exists() && targetFile.length() > 0) {
            return targetFile.absolutePath
        }

        return null
    }

    /**
     * Resolves the core path, or downloads it on demand from Libretro buildbot if not yet present.
     */
    suspend fun ensureCore(context: Context, system: String, overrideCoreName: String? = null): String? = withContext(Dispatchers.IO) {
        // Fast path: already on device
        val existingPath = getCorePath(context, system, overrideCoreName)
        if (existingPath != null) {
            return@withContext existingPath
        }

        val coreName = overrideCoreName ?: getCoreNameForSystem(system, context)
        val coresDir = File(context.filesDir, "cores").apply { if (!exists()) mkdirs() }
        val targetFile = File(coresDir, "lib${coreName}_libretro_android.so")

        val tempFile = File(coresDir, "lib${coreName}_libretro_android.so.tmp")

        // Download from official Libretro nightly buildbot
        val supportedAbis = Build.SUPPORTED_ABIS ?: arrayOf("x86_64", "arm64-v8a", "armeabi-v7a", "x86")
        for (abi in supportedAbis) {
            val url = "https://buildbot.libretro.com/nightly/android/latest/$abi/${coreName}_libretro_android.so.zip"
            Log.d(TAG, "Attempting to download core from: $url")
            try {
                if (tempFile.exists()) tempFile.delete()
                val request = Request.Builder().url(url).build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val responseBody = response.body
                        if (responseBody != null) {
                            ZipInputStream(responseBody.byteStream()).use { zis ->
                                var entry = zis.nextEntry
                                while (entry != null) {
                                    if (entry.name.endsWith(".so")) {
                                        FileOutputStream(tempFile).use { fos ->
                                            zis.copyTo(fos)
                                        }
                                        if (tempFile.exists() && tempFile.length() > 0) {
                                            if (targetFile.exists()) targetFile.delete()
                                            if (!tempFile.renameTo(targetFile)) {
                                                tempFile.copyTo(targetFile, overwrite = true)
                                                tempFile.delete()
                                            }
                                            targetFile.setReadable(true, false)
                                            targetFile.setExecutable(true, false)
                                            Log.d(TAG, "Successfully downloaded and extracted core for $abi: ${targetFile.absolutePath}")
                                            return@withContext targetFile.absolutePath
                                        }
                                    }
                                    entry = zis.nextEntry
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed downloading core from $url", e)
            } finally {
                if (tempFile.exists()) tempFile.delete()
            }
        }

        if (targetFile.exists() && targetFile.length() > 0) {
            return@withContext targetFile.absolutePath
        }

        return@withContext null
    }
}
