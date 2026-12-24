package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Suppress("DEPRECATION")
fun getAppSigningSha1(context: Context): String? = try {
    val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
    } else {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNATURES
        )
    }
    val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
    } else {
        pkgInfo.signatures?.firstOrNull()?.toByteArray()
    }
    certBytes?.let { bytes ->
        MessageDigest.getInstance("SHA-1")
            .digest(bytes)
            .joinToString(":") { "%02X".format(it) }
    }
} catch (_: Exception) {
    null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("تعذر تشغيل تسجيل الدخول بدون واجهة نشطة.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("إعداد Google Sign-In غير مكتمل (default_web_client_id مفقود). تأكد من وجود app/google-services.json عند بناء التطبيق.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                if (authResult.user != null || Firebase.auth.currentUser != null) {
                    onAuthSuccess()
                } else {
                    onAuthError("تم التحقق من الحساب ولكن تعذر إنشاء جلسة Firebase. أعد المحاولة.")
                }
            } else {
                onAuthError("نوع بيانات الاعتماد غير مدعوم (${cred.type}).")
            }
        } catch (e: GetCredentialCancellationException) {
            val rawMsg = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            val sha1 = getAppSigningSha1(context)
            val registeredSha1s = setOf(
                "F9:BF:7A:48:F4:64:A1:6F:40:A8:81:1F:BA:7C:F0:85:D3:43:59:9A",
                "A0:B5:33:CB:D4:C9:04:37:3D:7A:73:55:94:3B:D7:16:48:4C:43:3E"
            )
            val sha1Mismatch = sha1 != null && registeredSha1s.none { it.equals(sha1, ignoreCase = true) }
            Log.w("Auth", "Google Sign-In cancelled/dismissed: $rawMsg (sha1=$sha1 mismatch=$sha1Mismatch)", e)
            when {
                sha1Mismatch -> {
                    onAuthError("مفتاح توقيع هذا الـ APK غير مسجّل في Firebase.\nبصمة هذه النسخة:\n$sha1")
                }
                rawMsg.contains("28444") || rawMsg.contains("Developer", ignoreCase = true) ||
                    rawMsg.contains("SHA", ignoreCase = true) || rawMsg.contains("10:") -> {
                    onAuthError("رفضت Google التحقق من التطبيق ($rawMsg).\nSHA-1: ${sha1 ?: "غير متاح"}")
                }
                else -> {
                    val hint = buildString {
                        append("لم يكتمل تسجيل الدخول")
                        if (rawMsg.isNotBlank()) append(" ($rawMsg)")
                        append(".")
                        if (sha1 != null) append("\nSHA-1: $sha1")
                    }
                    onAuthCancelled(hint)
                }
            }
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credentials available: ${e.message}", e)
            onAuthError("لم يتم العثور على حساب Google صالح للمتابعة. أضف حساباً أو تحقق من خدمات Google Play.")
        } catch (e: GetCredentialException) {
            val rawMsg = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            Log.e("Auth", "CredentialManager error [${e.type}]: $rawMsg", e)
            onAuthError("تعذر إتمام مصادقة Google [${e.type}]: ${rawMsg.ifBlank { "تحقق من بصمة SHA-1 وملف google-services.json." }}")
        } catch (e: FirebaseAuthException) {
            Log.e("Auth", "FirebaseAuth error [${e.errorCode}]: ${e.message}", e)
            onAuthError("فشل إنشاء جلسة Firebase (${e.errorCode}): ${e.localizedMessage ?: "تحقق من إعدادات المصادقة في Firebase."}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "فشل تسجيل الدخول عبر Google.")
        }
    }
}

fun adiSignOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
