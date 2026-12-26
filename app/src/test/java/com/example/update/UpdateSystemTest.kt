package com.example.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdateSystemTest {

    private fun validShaFor(content: ByteArray): String {
        val temp = File.createTempFile("adi_sha_test", ".apk")
        return try {
            temp.writeBytes(content)
            UpdateVerifier.computeSha256(temp)
        } finally {
            temp.delete()
        }
    }

    private fun sampleJson(
        versionName: String = "1.1.0",
        versionCode: Int = 2,
        minSupported: Int = 1,
        forceUpdate: Boolean = false,
        downloadUrl: String = "https://github.com/example/adi-os/releases/download/v1.1.0/adi-os.apk",
        sha256: String = "a".repeat(64)
    ): String = """
        {
          "app_name": "ADI OS",
          "latest_version_name": "$versionName",
          "latest_version_code": $versionCode,
          "minimum_supported_version": $minSupported,
          "force_update": $forceUpdate,
          "download_url": "$downloadUrl",
          "changelog": ["تحسين الأداء", "إصلاح الأخطاء"],
          "sha256": "$sha256"
        }
    """.trimIndent()

    @Test
    fun `old version gets optional update when above minimum supported`() {
        val info = UpdateRepository.parseUpdateJson(
            sampleJson(versionCode = 2, minSupported = 1, forceUpdate = false)
        ).getOrThrow()

        val result = UpdateChecker.evaluate(info, currentVersionCode = 1)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        result as UpdateCheckResult.UpdateAvailable
        assertFalse(result.isMandatory)
        assertEquals("1.1.0", result.info.latestVersionName)
        assertEquals(2, result.info.changelog.size)
    }

    @Test
    fun `latest version returns UpToDate with no dialog`() {
        val info = UpdateRepository.parseUpdateJson(
            sampleJson(versionCode = 2, minSupported = 1, forceUpdate = false)
        ).getOrThrow()

        assertEquals(UpdateCheckResult.UpToDate, UpdateChecker.evaluate(info, currentVersionCode = 2))
        assertEquals(UpdateCheckResult.UpToDate, UpdateChecker.evaluate(info, currentVersionCode = 5))
    }

    @Test
    fun `force_update true produces mandatory update`() {
        val info = UpdateRepository.parseUpdateJson(
            sampleJson(versionCode = 3, minSupported = 1, forceUpdate = true)
        ).getOrThrow()

        val result = UpdateChecker.evaluate(info, currentVersionCode = 2)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        assertTrue((result as UpdateCheckResult.UpdateAvailable).isMandatory)
    }

    @Test
    fun `minimum_supported_version forces update even when force_update is false`() {
        val info = UpdateRepository.parseUpdateJson(
            sampleJson(versionCode = 5, minSupported = 3, forceUpdate = false)
        ).getOrThrow()

        val resultOld = UpdateChecker.evaluate(info, currentVersionCode = 2)
        assertTrue(resultOld is UpdateCheckResult.UpdateAvailable)
        assertTrue((resultOld as UpdateCheckResult.UpdateAvailable).isMandatory)

        val resultSupported = UpdateChecker.evaluate(info, currentVersionCode = 3)
        assertTrue(resultSupported is UpdateCheckResult.UpdateAvailable)
        assertFalse((resultSupported as UpdateCheckResult.UpdateAvailable).isMandatory)
    }

    @Test
    fun `invalid JSON and insecure HTTP urls are safely rejected`() {
        assertTrue(UpdateRepository.parseUpdateJson("{not-valid-json").isFailure)
        assertTrue(UpdateRepository.parseUpdateJson("{}").isFailure)
        assertTrue(
            UpdateRepository.parseUpdateJson(
                sampleJson(downloadUrl = "http://insecure.example.com/app.apk")
            ).isFailure
        )
    }

    @Test
    fun `cache is reused within TTL and bypassed when forceNetwork is true`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_update_cache", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        var fetchCount = 0
        var now = 1_000_000L
        val repo = UpdateRepository(
            prefs = prefs,
            manifestUrlProvider = { "https://raw.githubusercontent.com/org/repo/main/version.json" },
            fetcher = ManifestFetcher {
                fetchCount++
                Result.success(sampleJson(versionCode = 1 + fetchCount))
            },
            clockMs = { now },
            cacheTtlMs = 60_000L
        )

        val first = repo.fetchLatestInfo(forceNetwork = false) as UpdateRepository.FetchResult.Success
        assertEquals(1, fetchCount)
        assertFalse(first.fromCache)

        now += 10_000L
        val cached = repo.fetchLatestInfo(forceNetwork = false) as UpdateRepository.FetchResult.Success
        assertEquals(1, fetchCount)
        assertTrue(cached.fromCache)

        val forced = repo.fetchLatestInfo(forceNetwork = true) as UpdateRepository.FetchResult.Success
        assertEquals(2, fetchCount)
        assertFalse(forced.fromCache)
        assertEquals(3, forced.info.latestVersionCode)
    }

    @Test
    fun `offline failure falls back to cached manifest on background check and reports error on manual check`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_update_offline", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        var online = true
        var now = 1_000L
        val repo = UpdateRepository(
            prefs = prefs,
            manifestUrlProvider = { "https://raw.githubusercontent.com/org/repo/main/version.json" },
            fetcher = ManifestFetcher {
                if (online) Result.success(sampleJson(versionCode = 4))
                else Result.failure(java.io.IOException("No internet"))
            },
            clockMs = { now },
            cacheTtlMs = 1_000L
        )

        assertTrue(repo.fetchLatestInfo(forceNetwork = false) is UpdateRepository.FetchResult.Success)

        online = false
        now += 10_000L // expired cache TTL
        val bgFallback = repo.fetchLatestInfo(forceNetwork = false)
        assertTrue(bgFallback is UpdateRepository.FetchResult.Success)
        assertTrue((bgFallback as UpdateRepository.FetchResult.Success).fromCache)

        val manualFail = repo.fetchLatestInfo(forceNetwork = true)
        assertTrue(manualFail is UpdateRepository.FetchResult.Failure)
    }

    @Test
    fun `verifier rejects sha256 mismatch, package mismatch, downgrade, and signature mismatch`() = runTest {
        val apkBytes = "fake-apk-payload-v2".toByteArray()
        val realSha = validShaFor(apkBytes)
        val trustedCert = setOf("11".repeat(32))
        val wrongCert = setOf("22".repeat(32))

        val installed = ApkPackageMetadata("com.aistudio.adios.vxkrqm", 1, trustedCert)

        // 1. Valid APK passes
        run {
            val file = File.createTempFile("adi_valid", ".apk").apply { writeBytes(apkBytes) }
            val verifier = UpdateVerifier(
                apkInspector = ApkMetadataInspector { ApkPackageMetadata("com.aistudio.adios.vxkrqm", 2, trustedCert) },
                installedAppProvider = InstalledAppInfoProvider { installed }
            )
            assertEquals(ApkVerificationResult.Valid, verifier.verify(file, realSha, currentVersionCode = 1))
            file.delete()
        }

        // 2. SHA-256 mismatch rejected & deleted
        run {
            val file = File.createTempFile("adi_bad_sha", ".apk").apply { writeBytes(apkBytes) }
            val verifier = UpdateVerifier(
                apkInspector = ApkMetadataInspector { ApkPackageMetadata("com.aistudio.adios.vxkrqm", 2, trustedCert) },
                installedAppProvider = InstalledAppInfoProvider { installed }
            )
            val result = verifier.verify(file, "0".repeat(64), currentVersionCode = 1)
            assertTrue(result is ApkVerificationResult.Rejected)
            assertFalse(file.exists())
        }

        // 3. Package name mismatch rejected & deleted
        run {
            val file = File.createTempFile("adi_bad_pkg", ".apk").apply { writeBytes(apkBytes) }
            val verifier = UpdateVerifier(
                apkInspector = ApkMetadataInspector { ApkPackageMetadata("com.evil.impostor", 2, trustedCert) },
                installedAppProvider = InstalledAppInfoProvider { installed }
            )
            val result = verifier.verify(file, realSha, currentVersionCode = 1)
            assertTrue(result is ApkVerificationResult.Rejected)
            assertFalse(file.exists())
        }

        // 4. Lower or equal versionCode rejected & deleted
        run {
            val file = File.createTempFile("adi_downgrade", ".apk").apply { writeBytes(apkBytes) }
            val verifier = UpdateVerifier(
                apkInspector = ApkMetadataInspector { ApkPackageMetadata("com.aistudio.adios.vxkrqm", 1, trustedCert) },
                installedAppProvider = InstalledAppInfoProvider { installed }
            )
            val result = verifier.verify(file, realSha, currentVersionCode = 1)
            assertTrue(result is ApkVerificationResult.Rejected)
            assertFalse(file.exists())
        }

        // 5. Signing certificate mismatch rejected & deleted
        run {
            val file = File.createTempFile("adi_bad_sig", ".apk").apply { writeBytes(apkBytes) }
            val verifier = UpdateVerifier(
                apkInspector = ApkMetadataInspector { ApkPackageMetadata("com.aistudio.adios.vxkrqm", 2, wrongCert) },
                installedAppProvider = InstalledAppInfoProvider { installed }
            )
            val result = verifier.verify(file, realSha, currentVersionCode = 1)
            assertTrue(result is ApkVerificationResult.Rejected)
            assertFalse(file.exists())
        }
    }

    @Test
    fun `unconfigured URL returns NotConfigured cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_update_empty", Context.MODE_PRIVATE)
        val repo = UpdateRepository(
            prefs = prefs,
            manifestUrlProvider = { "" }
        )
        val checker = UpdateChecker(repo, currentVersionCodeProvider = { 1 })
        assertEquals(UpdateCheckResult.NotConfigured, checker.check(forceNetwork = true))
    }

    @Test
    fun `installer builds FileProvider intent with read URI grant`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updatesDir = UpdateDownloader.getUpdatesDirectory(context)!!
        val apk = File(updatesDir, "adi-os-update-v2.apk").apply { writeBytes("apk".toByteArray()) }
        try {
            val intent = UpdateInstaller.createInstallIntent(context, apk)
            assertEquals("application/vnd.android.package-archive", intent.type)
            assertEquals("content", intent.data?.scheme)
            assertTrue(intent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally {
            apk.delete()
        }
    }
}
