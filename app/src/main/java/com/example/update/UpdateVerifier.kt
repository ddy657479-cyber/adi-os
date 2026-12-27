package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class ApkPackageMetadata(
    val packageName: String,
    val versionCode: Int,
    val signingCertSha256: Set<String>
)

fun interface ApkMetadataInspector {
    fun inspect(apkFile: File): ApkPackageMetadata?
}

fun interface InstalledAppInfoProvider {
    fun getInstalledInfo(): ApkPackageMetadata?
}

sealed interface ApkVerificationResult {
    data object Valid : ApkVerificationResult
    data class Rejected(val reason: String) : ApkVerificationResult
}

/**
 * Verifies a downloaded APK before opening the Android Package Installer:
 * 1. File exists, non-empty, within max size.
 * 2. SHA-256 matches `version.json`.
 * 3. `packageName` matches the currently installed app.
 * 4. `versionCode` is strictly higher than the installed version.
 * 5. Signing certificate SHA-256 digests match the installed app's signing key.
 */
class UpdateVerifier(
    private val apkInspector: ApkMetadataInspector,
    private val installedAppProvider: InstalledAppInfoProvider
) {
    constructor(context: Context) : this(
        apkInspector = AndroidApkMetadataInspector(context.applicationContext),
        installedAppProvider = AndroidInstalledAppInfoProvider(context.applicationContext)
    )

    suspend fun verify(
        apkFile: File,
        expectedSha256: String,
        currentVersionCode: Int
    ): ApkVerificationResult = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || !apkFile.isFile) {
            return@withContext ApkVerificationResult.Rejected("ملف التحديث غير موجود.")
        }

        val length = apkFile.length()
        if (length <= 0L || length > UpdateConfig.MAX_APK_BYTES) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected("حجم ملف التحديث غير صالح.")
        }

        val normalizedExpected = expectedSha256.trim().lowercase()
        if (normalizedExpected.length != 64 || !normalizedExpected.all { it in '0'..'9' || it in 'a'..'f' }) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected(
                "بصمة SHA-256 في ملف version.json غير مكتملة أو غير صالحة."
            )
        }

        val actualSha256 = computeSha256(apkFile)
        if (!actualSha256.equals(normalizedExpected, ignoreCase = true)) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected(
                "فشل التحقق من سلامة الملف (بصمة SHA-256 غير مطابقة)."
            )
        }

        val installed = installedAppProvider.getInstalledInfo()
            ?: run {
                safeDelete(apkFile)
                return@withContext ApkVerificationResult.Rejected("تعذر قراءة معلومات النسخة المثبتة.")
            }

        val archive = apkInspector.inspect(apkFile)
            ?: run {
                safeDelete(apkFile)
                return@withContext ApkVerificationResult.Rejected("ملف APK تالف أو غير صالح للتثبيت.")
            }

        if (archive.packageName != installed.packageName) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected(
                "معرّف الحزمة (packageName) غير مطابق للنسخة المثبتة."
            )
        }

        if (archive.versionCode <= currentVersionCode) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected(
                "إصدار ملف التحديث ليس أحدث من الإصدار المثبت حالياً."
            )
        }

        if (installed.signingCertSha256.isEmpty() || archive.signingCertSha256.isEmpty()) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected(
                "تعذر التحقق من شهادة التوقيع الرقمي لملف APK."
            )
        }

        if (archive.signingCertSha256 != installed.signingCertSha256) {
            safeDelete(apkFile)
            return@withContext ApkVerificationResult.Rejected(
                "توقيع ملف التحديث (APK) مختلف عن النسخة المثبتة حالياً. لحماية بياناتك أوقف التثبيت التلقائي؛ إذا كنت متأكداً من مصدر الإصدار الجديد وتريد استبدال مفتاح التوقيع، احذف النسخة القديمة أولاً ثم ثبّت الجديدة."
            )
        }

        ApkVerificationResult.Valid
    }

    private fun safeDelete(file: File) {
        runCatching { if (file.exists()) file.delete() }
    }

    companion object {
        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun extractSignatureDigests(pkgInfo: PackageInfo): Set<String> {
            val signatures: Array<out Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo ?: return emptySet()
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures
            }
            if (signatures.isNullOrEmpty()) return emptySet()
            return signatures.map { sig ->
                val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                digest.joinToString("") { "%02x".format(it) }
            }.toSet()
        }

        @Suppress("DEPRECATION")
        fun extractVersionCode(pkgInfo: PackageInfo): Int {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                pkgInfo.versionCode
            }
        }
    }
}

private class AndroidApkMetadataInspector(private val context: Context) : ApkMetadataInspector {
    @Suppress("DEPRECATION")
    override fun inspect(apkFile: File): ApkPackageMetadata? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return null
        info.applicationInfo?.let {
            it.sourceDir = apkFile.absolutePath
            it.publicSourceDir = apkFile.absolutePath
        }
        return ApkPackageMetadata(
            packageName = info.packageName ?: return null,
            versionCode = UpdateVerifier.extractVersionCode(info),
            signingCertSha256 = UpdateVerifier.extractSignatureDigests(info)
        )
    }
}

private class AndroidInstalledAppInfoProvider(private val context: Context) : InstalledAppInfoProvider {
    @Suppress("DEPRECATION")
    override fun getInstalledInfo(): ApkPackageMetadata? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return null
        return ApkPackageMetadata(
            packageName = info.packageName ?: return null,
            versionCode = UpdateVerifier.extractVersionCode(info),
            signingCertSha256 = UpdateVerifier.extractSignatureDigests(info)
        )
    }
}
