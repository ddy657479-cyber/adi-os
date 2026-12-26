package com.example.update

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

fun interface ManifestFetcher {
    suspend fun fetch(url: String): Result<String>
}

class HttpManifestFetcher : ManifestFetcher {
    override suspend fun fetch(url: String): Result<String> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = UpdateConfig.CONNECT_TIMEOUT_MS
                readTimeout = UpdateConfig.READ_TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("HTTP $code")
                )
            }

            val body = BufferedInputStream(connection.inputStream).use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(2048)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read == -1) break
                    total += read
                    if (total > UpdateConfig.MAX_MANIFEST_BYTES) {
                        return@withContext Result.failure(
                            IllegalStateException("Manifest exceeds size limit")
                        )
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toString(Charsets.UTF_8.name())
            }
            Result.success(body)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}

class UpdateRepository(
    private val prefs: SharedPreferences,
    private val manifestUrlProvider: () -> String = { UpdateConfig.resolveVersionJsonUrl() },
    private val fetcher: ManifestFetcher = HttpManifestFetcher(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val cacheTtlMs: Long = UpdateConfig.CACHE_TTL_MS
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(
            UpdateConfig.PREFS_NAME,
            Context.MODE_PRIVATE
        )
    )

    sealed interface FetchResult {
        data class Success(val info: UpdateInfo, val fromCache: Boolean) : FetchResult
        data object NotConfigured : FetchResult
        data class Failure(val message: String) : FetchResult
    }

    suspend fun fetchLatestInfo(forceNetwork: Boolean): FetchResult {
        val url = manifestUrlProvider().trim()
        if (url.isEmpty()) {
            return FetchResult.NotConfigured
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            return FetchResult.Failure("رابط ملف التحديثات يجب أن يستخدم HTTPS فقط")
        }

        val now = clockMs()
        val lastChecked = prefs.getLong(UpdateConfig.KEY_LAST_CHECKED_MS, 0L)
        val cachedJson = prefs.getString(UpdateConfig.KEY_CACHED_JSON, null)

        if (!forceNetwork && !cachedJson.isNullOrBlank() && (now - lastChecked) in 0L..cacheTtlMs) {
            parseUpdateJson(cachedJson).getOrNull()?.let { cached ->
                return FetchResult.Success(cached, fromCache = true)
            }
        }

        val networkResult = fetcher.fetch(url)
        val rawBody = networkResult.getOrNull()
        if (rawBody != null) {
            val parsed = parseUpdateJson(rawBody)
            return parsed.fold(
                onSuccess = { info ->
                    prefs.edit()
                        .putLong(UpdateConfig.KEY_LAST_CHECKED_MS, now)
                        .putString(UpdateConfig.KEY_CACHED_JSON, rawBody)
                        .apply()
                    FetchResult.Success(info, fromCache = false)
                },
                onFailure = { err ->
                    FetchResult.Failure(err.message ?: "ملف version.json غير صالح")
                }
            )
        }

        // Offline / GitHub unreachable: fall back silently to cached manifest on background checks
        if (!forceNetwork && !cachedJson.isNullOrBlank()) {
            parseUpdateJson(cachedJson).getOrNull()?.let { cached ->
                return FetchResult.Success(cached, fromCache = true)
            }
        }

        return FetchResult.Failure("تعذر الاتصال بخادم التحديثات. تحقق من الإنترنت.")
    }

    companion object {
        fun parseUpdateJson(rawJson: String): Result<UpdateInfo> {
            return try {
                val json = JSONObject(rawJson)
                val appName = json.optString("app_name", "ADI OS").trim().ifEmpty { "ADI OS" }
                val latestVersionName = json.optString("latest_version_name", "").trim()
                val latestVersionCode = json.optInt("latest_version_code", -1)
                val minimumSupportedVersion = json.optInt("minimum_supported_version", 0).coerceAtLeast(0)
                val forceUpdate = json.optBoolean("force_update", false)
                val downloadUrl = json.optString("download_url", "").trim()
                val sha256 = json.optString("sha256", "").trim().lowercase()

                val changelog = parseChangelog(json.opt("changelog"))

                if (latestVersionCode <= 0 || latestVersionName.isEmpty()) {
                    return Result.failure(IllegalArgumentException("بيانات الإصدار في version.json غير مكتملة"))
                }
                if (downloadUrl.isNotEmpty() && !downloadUrl.startsWith("https://", ignoreCase = true)) {
                    return Result.failure(IllegalArgumentException("رابط تحميل APK يجب أن يكون HTTPS"))
                }

                Result.success(
                    UpdateInfo(
                        appName = appName,
                        latestVersionName = latestVersionName,
                        latestVersionCode = latestVersionCode,
                        minimumSupportedVersion = minimumSupportedVersion,
                        forceUpdate = forceUpdate,
                        downloadUrl = downloadUrl,
                        changelog = changelog.ifEmpty { listOf("تحسينات عامة للأداء والاستقرار وإصلاح الأخطاء.") },
                        sha256 = sha256
                    )
                )
            } catch (_: Exception) {
                Result.failure(IllegalArgumentException("تعذر قراءة ملف version.json (صيغة غير صالحة)"))
            }
        }

        private fun parseChangelog(raw: Any?): List<String> {
            return when (raw) {
                is JSONArray -> buildList {
                    for (i in 0 until raw.length()) {
                        val item = raw.optString(i, "").trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
                is String -> raw.lines()
                    .map { it.trim().removePrefix("•").removePrefix("-").trim() }
                    .filter { it.isNotEmpty() }
                else -> emptyList()
            }
        }
    }
}
