package com.example.update

import com.example.BuildConfig

class UpdateChecker(
    private val repository: UpdateRepository,
    private val currentVersionCodeProvider: () -> Int = { BuildConfig.VERSION_CODE }
) {
    suspend fun check(forceNetwork: Boolean): UpdateCheckResult {
        return when (val fetch = repository.fetchLatestInfo(forceNetwork)) {
            UpdateRepository.FetchResult.NotConfigured -> UpdateCheckResult.NotConfigured
            is UpdateRepository.FetchResult.Failure -> UpdateCheckResult.Error(fetch.message)
            is UpdateRepository.FetchResult.Success -> evaluate(fetch.info, currentVersionCodeProvider())
        }
    }

    companion object {
        fun evaluate(info: UpdateInfo, currentVersionCode: Int): UpdateCheckResult {
            val isNewerAvailable = info.latestVersionCode > currentVersionCode
            if (!isNewerAvailable) {
                return UpdateCheckResult.UpToDate
            }

            if (info.downloadUrl.isEmpty() || !info.downloadUrl.startsWith("https://", ignoreCase = true)) {
                return UpdateCheckResult.Error("رابط تحميل التحديث غير متاح أو غير آمن")
            }

            val mandatory = info.isMandatoryFor(currentVersionCode)
            return UpdateCheckResult.UpdateAvailable(
                info = info,
                isMandatory = mandatory
            )
        }
    }
}
