package com.example.update

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates automatic startup checks, manual checks, APK download,
 * SHA-256 + package + versionCode + signature verification, and official installation.
 *
 * Completely independent from Firebase: if GitHub is unreachable, ADI OS continues normally.
 */
class UpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val repository = UpdateRepository(appContext)
    private val checker = UpdateChecker(repository)
    private val downloader = UpdateDownloader(appContext)
    private val verifier = UpdateVerifier(appContext)

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private var startupCheckStarted = false
    private var activeJob: Job? = null

    fun checkOnAppLaunch(scope: CoroutineScope) {
        if (startupCheckStarted) return
        startupCheckStarted = true

        scope.launch {
            // Delay slightly so initial UI frame renders smoothly without network contention
            delay(1_600L)
            if (_isChecking.value || _uiState.value !is UpdateUiState.Idle) return@launch
            _isChecking.value = true
            try {
                when (val result = checker.check(forceNetwork = false)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        _uiState.value = UpdateUiState.Available(
                            info = result.info,
                            isMandatory = result.isMandatory
                        )
                    }
                    // Silent on UpToDate, NotConfigured, and offline errors during background check
                    UpdateCheckResult.UpToDate,
                    UpdateCheckResult.NotConfigured,
                    is UpdateCheckResult.Error -> Unit
                }
            } finally {
                _isChecking.value = false
            }
        }
    }

    fun checkManually(
        scope: CoroutineScope,
        onStatusMessage: (String) -> Unit
    ) {
        if (_isChecking.value) return
        _isChecking.value = true
        scope.launch {
            try {
                when (val result = checker.check(forceNetwork = true)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        _uiState.value = UpdateUiState.Available(
                            info = result.info,
                            isMandatory = result.isMandatory
                        )
                    }
                    UpdateCheckResult.UpToDate -> {
                        onStatusMessage("أنت تستخدم أحدث إصدار من ADI OS (v${BuildConfig.VERSION_NAME}).")
                    }
                    UpdateCheckResult.NotConfigured -> {
                        onStatusMessage("لم يتم ضبط رابط التحديثات (VERSION_JSON_URL) بعد.")
                    }
                    is UpdateCheckResult.Error -> {
                        onStatusMessage(result.message)
                    }
                }
            } finally {
                _isChecking.value = false
            }
        }
    }

    fun startUpdate(scope: CoroutineScope) {
        val current = _uiState.value
        val (info, isMandatory) = when (current) {
            is UpdateUiState.Available -> current.info to current.isMandatory
            is UpdateUiState.Failed -> {
                val failedInfo = current.info ?: return
                failedInfo to current.isMandatory
            }
            else -> return
        }
        startDownloadAndVerify(scope, info, isMandatory)
    }

    private fun startDownloadAndVerify(
        scope: CoroutineScope,
        info: UpdateInfo,
        isMandatory: Boolean
    ) {
        activeJob?.cancel()
        activeJob = scope.launch {
            _uiState.value = UpdateUiState.Downloading(
                info = info,
                isMandatory = isMandatory,
                progressPercent = 0,
                downloadedBytes = 0L,
                totalBytes = -1L
            )

            val downloadResult = downloader.download(info) { progress ->
                _uiState.value = UpdateUiState.Downloading(
                    info = info,
                    isMandatory = isMandatory,
                    progressPercent = progress.percent,
                    downloadedBytes = progress.downloadedBytes,
                    totalBytes = progress.totalBytes
                )
            }

            val apkFile = when (downloadResult) {
                is DownloadResult.Success -> downloadResult.file
                DownloadResult.Cancelled -> {
                    _uiState.value = UpdateUiState.Available(info, isMandatory)
                    return@launch
                }
                is DownloadResult.Failure -> {
                    _uiState.value = UpdateUiState.Failed(
                        info = info,
                        isMandatory = isMandatory,
                        message = downloadResult.message,
                        retryAction = RetryAction.REDOWNLOAD
                    )
                    return@launch
                }
            }

            _uiState.value = UpdateUiState.Verifying(info = info, isMandatory = isMandatory)

            val verification = verifier.verify(
                apkFile = apkFile,
                expectedSha256 = info.sha256,
                currentVersionCode = BuildConfig.VERSION_CODE
            )

            when (verification) {
                is ApkVerificationResult.Rejected -> {
                    _uiState.value = UpdateUiState.Failed(
                        info = info,
                        isMandatory = isMandatory,
                        message = verification.reason,
                        retryAction = RetryAction.REDOWNLOAD
                    )
                }
                ApkVerificationResult.Valid -> {
                    if (!UpdateInstaller.canInstallPackages(appContext)) {
                        _uiState.value = UpdateUiState.PermissionRequired(
                            info = info,
                            isMandatory = isMandatory,
                            apkFile = apkFile
                        )
                    } else {
                        _uiState.value = UpdateUiState.ReadyToInstall(
                            info = info,
                            isMandatory = isMandatory,
                            apkFile = apkFile
                        )
                        launchSystemInstaller(info, isMandatory, apkFile)
                    }
                }
            }
        }
    }

    fun requestInstallPermission() {
        val current = _uiState.value
        if (current !is UpdateUiState.PermissionRequired) return
        val opened = UpdateInstaller.openInstallPermissionSettings(appContext)
        if (!opened) {
            _uiState.value = UpdateUiState.Failed(
                info = current.info,
                isMandatory = current.isMandatory,
                message = "تعذر فتح إعدادات إذن تثبيت التطبيقات. يمكنك تفعيله يدوياً من إعدادات Android.",
                retryAction = RetryAction.REINSTALL,
                apkFile = current.apkFile
            )
        }
    }

    /**
     * Call from Activity/Lifecycle ON_RESUME so if the user just enabled
     * "Install unknown apps" in Android Settings, installation proceeds smoothly.
     */
    fun onAppResumed() {
        val current = _uiState.value
        if (current is UpdateUiState.PermissionRequired && UpdateInstaller.canInstallPackages(appContext)) {
            _uiState.value = UpdateUiState.ReadyToInstall(
                info = current.info,
                isMandatory = current.isMandatory,
                apkFile = current.apkFile
            )
            launchSystemInstaller(current.info, current.isMandatory, current.apkFile)
        }
    }

    fun proceedToInstall() {
        val (info, isMandatory, apkFile) = when (val current = _uiState.value) {
            is UpdateUiState.ReadyToInstall -> Triple(current.info, current.isMandatory, current.apkFile)
            is UpdateUiState.Installing -> Triple(current.info, current.isMandatory, current.apkFile)
            is UpdateUiState.Failed -> {
                val file = current.apkFile ?: return
                val i = current.info ?: return
                Triple(i, current.isMandatory, file)
            }
            else -> return
        }

        if (!UpdateInstaller.canInstallPackages(appContext)) {
            _uiState.value = UpdateUiState.PermissionRequired(info, isMandatory, apkFile)
            return
        }
        launchSystemInstaller(info, isMandatory, apkFile)
    }

    private fun launchSystemInstaller(
        info: UpdateInfo,
        isMandatory: Boolean,
        apkFile: java.io.File
    ) {
        val result = UpdateInstaller.launchInstaller(appContext, apkFile)
        result.fold(
            onSuccess = {
                _uiState.value = UpdateUiState.Installing(info, isMandatory, apkFile)
            },
            onFailure = {
                _uiState.value = UpdateUiState.Failed(
                    info = info,
                    isMandatory = isMandatory,
                    message = "تعذر تشغيل مثبت Android. تأكد من سلامة الملف وأعد المحاولة.",
                    retryAction = RetryAction.REINSTALL,
                    apkFile = apkFile
                )
            }
        )
    }

    fun retry(scope: CoroutineScope) {
        val current = _uiState.value as? UpdateUiState.Failed ?: return
        when (current.retryAction) {
            RetryAction.RECHECK -> {
                _uiState.value = UpdateUiState.Idle
                checkManually(scope) {}
            }
            RetryAction.REDOWNLOAD -> {
                val info = current.info ?: return
                startDownloadAndVerify(scope, info, current.isMandatory)
            }
            RetryAction.REINSTALL -> {
                val file = current.apkFile
                val info = current.info
                if (file != null && file.exists() && info != null) {
                    proceedToInstall()
                } else if (info != null) {
                    startDownloadAndVerify(scope, info, current.isMandatory)
                }
            }
        }
    }

    fun cancelDownload() {
        val current = _uiState.value
        if (current is UpdateUiState.Downloading) {
            downloader.cancel()
            activeJob?.cancel()
            _uiState.value = UpdateUiState.Available(current.info, current.isMandatory)
        }
    }

    fun dismissOptional() {
        val current = _uiState.value
        val isMandatory = when (current) {
            is UpdateUiState.Available -> current.isMandatory
            is UpdateUiState.Downloading -> current.isMandatory
            is UpdateUiState.Verifying -> current.isMandatory
            is UpdateUiState.ReadyToInstall -> current.isMandatory
            is UpdateUiState.PermissionRequired -> current.isMandatory
            is UpdateUiState.Installing -> current.isMandatory
            is UpdateUiState.Failed -> current.isMandatory
            UpdateUiState.Idle, UpdateUiState.Checking -> false
        }
        if (isMandatory) return

        downloader.cancel()
        activeJob?.cancel()
        _uiState.value = UpdateUiState.Idle
    }
}
