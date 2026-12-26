package com.example.update

import java.io.File

data class UpdateInfo(
    val appName: String,
    val latestVersionName: String,
    val latestVersionCode: Int,
    val minimumSupportedVersion: Int,
    val forceUpdate: Boolean,
    val downloadUrl: String,
    val changelog: List<String>,
    val sha256: String
) {
    /**
     * Returns true if the installed [currentVersionCode] MUST update before continuing.
     * Supports both explicit `force_update` and `minimum_supported_version` enforcement.
     */
    fun isMandatoryFor(currentVersionCode: Int): Boolean {
        return forceUpdate || currentVersionCode < minimumSupportedVersion
    }

    fun hasValidSha256Format(): Boolean {
        val clean = sha256.trim().lowercase()
        return clean.length == 64 && clean.all { it in '0'..'9' || it in 'a'..'f' }
    }
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val info: UpdateInfo,
        val isMandatory: Boolean
    ) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

enum class RetryAction {
    RECHECK,
    REDOWNLOAD,
    REINSTALL
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState

    data class Available(
        val info: UpdateInfo,
        val isMandatory: Boolean
    ) : UpdateUiState

    data class Downloading(
        val info: UpdateInfo,
        val isMandatory: Boolean,
        val progressPercent: Int?,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateUiState

    data class Verifying(
        val info: UpdateInfo,
        val isMandatory: Boolean
    ) : UpdateUiState

    data class ReadyToInstall(
        val info: UpdateInfo,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdateUiState

    data class PermissionRequired(
        val info: UpdateInfo,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdateUiState

    data class Installing(
        val info: UpdateInfo,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdateUiState

    data class Failed(
        val info: UpdateInfo?,
        val isMandatory: Boolean,
        val message: String,
        val retryAction: RetryAction,
        val apkFile: File? = null
    ) : UpdateUiState
}
