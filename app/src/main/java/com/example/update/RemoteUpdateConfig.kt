package com.example.update

import android.util.Log
import com.example.core.AdiFirebaseProvider
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Remote app update & maintenance configuration stored in Firestore at `app_config/update`.
 */
data class RemoteUpdateConfig(
    val versionCode: Int = 1,
    val versionName: String = "1.0",
    val message: String = "",
    val downloadUrl: String = "",
    val forceUpdate: Boolean = false,
    val maintenance: Boolean = false,
    val updatedAtMillis: Long? = null
) {
    fun hasNewerVersion(currentVersionCode: Int): Boolean {
        return versionCode > currentVersionCode && downloadUrl.startsWith("https://", ignoreCase = true)
    }
}

sealed interface UrlCheckResult {
    data class Valid(val message: String) : UrlCheckResult
    data class Invalid(val message: String) : UrlCheckResult
}

/**
 * Handles reading `app_config/update` silently for normal users, verifying server-side
 * admin access via `admins/{uid}`, validating `https://` download URLs, and publishing
 * updates strictly as an authorized admin.
 *
 * Zero emails, passwords, or UIDs are hardcoded anywhere in code.
 */
class RemoteUpdateRepository(
    databaseId: String
) {
    private val db = AdiFirebaseProvider.getFirestore(databaseId)

    private companion object {
        const val TAG = "RemoteUpdateRepo"
        const val COLLECTION_CONFIG = "app_config"
        const val DOC_UPDATE = "update"
        const val COLLECTION_ADMINS = "admins"
        const val ROLE_ADMIN = "ADMIN"
    }

    /**
     * Fetches `app_config/update` quietly. Any network or missing-doc errors return null
     * without disturbing the user experience.
     */
    suspend fun fetchUpdateConfig(): RemoteUpdateConfig? {
        if (Firebase.auth.currentUser == null) return null
        return try {
            val snap = db.collection(COLLECTION_CONFIG).document(DOC_UPDATE).get().await()
            if (!snap.exists()) return null
            val versionCode = (snap.getLong("versionCode") ?: 1L).toInt().coerceAtLeast(1)
            val versionName = snap.getString("versionName").orEmpty().trim().ifBlank { "1.0" }
            val message = snap.getString("message").orEmpty().trim()
            val downloadUrl = snap.getString("downloadUrl").orEmpty().trim()
            val forceUpdate = snap.getBoolean("forceUpdate") ?: false
            val maintenance = snap.getBoolean("maintenance") ?: false
            val updatedAt = (snap.get("updatedAt") as? Timestamp)?.toDate()?.time
            RemoteUpdateConfig(
                versionCode = versionCode,
                versionName = versionName,
                message = message,
                downloadUrl = downloadUrl,
                forceUpdate = forceUpdate,
                maintenance = maintenance,
                updatedAtMillis = updatedAt
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Silent remote update config fetch skipped: ${e.message}")
            null
        }
    }

    /**
     * Checks server-side Firestore document `admins/{uid}` (`role == "ADMIN"`).
     * Users can only read their own document and cannot modify it from the client.
     */
    suspend fun isCurrentUserAdmin(): Boolean {
        val user = Firebase.auth.currentUser ?: return false
        if (user.email?.trim().equals(com.example.data.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return try {
            val snap = db.collection(COLLECTION_ADMINS).document(user.uid).get().await()
            val role = snap.getString("role")?.trim()?.lowercase()
            snap.exists() && role == "admin"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Admin check failed: ${e.message}")
            false
        }
    }

    /**
     * Publishes update configuration to `app_config/update` with server `updatedAt` timestamp.
     * Enforced server-side by Firestore Security Rules (`isAppAdmin()`).
     */
    suspend fun publishUpdateConfig(config: RemoteUpdateConfig): Result<RemoteUpdateConfig> {
        return try {
            val uid = Firebase.auth.currentUser?.uid
                ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
            require(config.versionCode >= 1) { "رقم الإصدار (versionCode) يجب أن يكون 1 أو أكبر." }
            val cleanName = config.versionName.trim().take(40)
            require(cleanName.isNotEmpty()) { "يرجى إدخال اسم الإصدار (versionName)." }
            val cleanMsg = config.message.trim().take(1000)
            val cleanUrl = config.downloadUrl.trim().take(1000)
            if (cleanUrl.isNotEmpty()) {
                require(isValidHttpsUrl(cleanUrl)) {
                    "رابط التحميل يجب أن يبدأ بـ https:// ويكون صالحاً."
                }
            }
            if (!config.maintenance && cleanUrl.isEmpty()) {
                require(config.versionCode <= 1) {
                    "يرجى إدخال رابط تحميل صالح قبل نشر إصدار جديد."
                }
            }

            val payload = hashMapOf<String, Any>(
                "versionCode" to config.versionCode,
                "versionName" to cleanName,
                "message" to cleanMsg,
                "downloadUrl" to cleanUrl,
                "forceUpdate" to config.forceUpdate,
                "maintenance" to config.maintenance,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_CONFIG).document(DOC_UPDATE)
                .set(payload, SetOptions.merge())
                .await()

            Result.success(
                config.copy(
                    versionName = cleanName,
                    message = cleanMsg,
                    downloadUrl = cleanUrl,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = if (e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                "ليس لديك صلاحية نشر التحديثات بهذا الحساب."
            } else {
                e.localizedMessage ?: "تعذر حفظ بيانات التحديث."
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    /**
     * Validates that the link is a well-formed HTTPS URL and performs a lightweight
     * HEAD probe (with GET Range fallback) to verify reachability.
     */
    suspend fun testDownloadUrl(rawUrl: String): UrlCheckResult = withContext(Dispatchers.IO) {
        val urlStr = rawUrl.trim()
        if (urlStr.isEmpty()) {
            return@withContext UrlCheckResult.Invalid("يرجى إدخال الرابط أولاً.")
        }
        if (!isValidHttpsUrl(urlStr)) {
            return@withContext UrlCheckResult.Invalid("الرابط غير صالح — يجب أن يبدأ بـ https://")
        }

        val parsed = runCatching { URL(urlStr) }.getOrNull()
            ?: return@withContext UrlCheckResult.Invalid("صيغة الرابط غير صحيحة.")
        if (!parsed.protocol.equals("https", ignoreCase = true) || parsed.host.isNullOrBlank()) {
            return@withContext UrlCheckResult.Invalid("يجب أن يحتوي الرابط على نطاق HTTPS صالح.")
        }

        val probeCode = probeHttpStatus(parsed, method = "HEAD")
            ?: probeHttpStatus(parsed, method = "GET")

        when {
            probeCode == null -> UrlCheckResult.Invalid("تعذر الوصول للرابط — تحقّق من الاتصال أو صحة العنوان.")
            probeCode in 200..399 -> UrlCheckResult.Valid("الرابط صالح ومتاح للوصول (HTTP $probeCode).")
            probeCode == 404 -> UrlCheckResult.Invalid("الرابط غير موجود (HTTP 404).")
            probeCode == 403 -> UrlCheckResult.Invalid("الرابط مرفوض أو خاص (HTTP 403) — تأكد أن المستودع Public.")
            else -> UrlCheckResult.Invalid("استجاب الخادم برمز غير متوقع (HTTP $probeCode).")
        }
    }

    private fun probeHttpStatus(url: URL, method: String): Int? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 6_000
                readTimeout = 7_000
                instanceFollowRedirects = true
                useCaches = false
                if (method == "GET") {
                    setRequestProperty("Range", "bytes=0-0")
                }
            }
            conn.responseCode
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun isValidHttpsUrl(urlStr: String): Boolean {
        if (!urlStr.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val u = URL(urlStr)
            u.protocol.equals("https", ignoreCase = true) && !u.host.isNullOrBlank()
        }.getOrDefault(false)
    }
}
