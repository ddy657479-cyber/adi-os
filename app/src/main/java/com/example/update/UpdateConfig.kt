package com.example.update

import com.example.BuildConfig

/**
 * Central configuration for ADI OS automatic in-app updates via GitHub.
 *
 * Set [VERSION_JSON_URL] to your public GitHub Raw URL, for example:
 * `https://raw.githubusercontent.com/YOUR_USERNAME/YOUR_REPO/main/version.json`
 *
 * Alternatively, you can set `UPDATE_MANIFEST_URL` in `.env` / AI Studio Secrets,
 * which takes priority when non-blank.
 *
 * Security note: Keep GitHub public only for `version.json` and signed release APKs.
 * NEVER commit Keystore files, signing passwords, or Firebase Admin credentials to GitHub.
 */
object UpdateConfig {
    const val VERSION_JSON_URL: String = ""

    const val PREFS_NAME: String = "adi_os_updater_cache"
    const val KEY_LAST_CHECKED_MS: String = "last_checked_ms"
    const val KEY_CACHED_JSON: String = "cached_json"

    const val CACHE_TTL_MS: Long = 6L * 60L * 60L * 1000L // 6 hours
    const val CONNECT_TIMEOUT_MS: Int = 7_000
    const val READ_TIMEOUT_MS: Int = 10_000
    const val MAX_MANIFEST_BYTES: Int = 64 * 1024
    const val MAX_APK_BYTES: Long = 250L * 1024L * 1024L // 250 MB

    const val UPDATES_SUBDIR: String = "updates"

    fun resolveVersionJsonUrl(): String {
        val envOverride = BuildConfig.UPDATE_MANIFEST_URL.trim()
        if (envOverride.isNotEmpty()) return envOverride
        return VERSION_JSON_URL.trim()
    }
}
