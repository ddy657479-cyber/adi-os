package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.CallStatus
import com.google.firebase.firestore.FieldValue

/**
 * Handles Decline button clicks from the incoming call notification shade
 * even when MainActivity is closed or in the background.
 */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val callId = intent.getStringExtra(ConnectNotificationHelper.EXTRA_CALL_ID).orEmpty().trim()
        if (callId.isBlank()) return

        when (action) {
            ACTION_DECLINE_CALL -> {
                AdiCallRingtoneManager.stop(callId)
                ConnectNotificationHelper.cancelCallNotification(context, callId)
                val dbId = AdiOneSignalManager.getLastDatabaseId(context)
                if (dbId.isBlank()) return
                val pendingResult = goAsync()
                val db = runCatching { AdiFirebaseProvider.getFirestore(dbId) }.getOrNull()
                if (db == null) {
                    pendingResult.finish()
                    return
                }
                db.collection("connect_calls").document(callId)
                    .update(
                        mapOf(
                            "status" to CallStatus.DECLINED.name,
                            "endedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .addOnCompleteListener { task ->
                        if (!task.isSuccessful) {
                            Log.w(TAG, "Decline update failed: ${task.exception?.message}")
                        }
                        pendingResult.finish()
                    }
            }
        }
    }

    companion object {
        private const val TAG = "CallActionReceiver"
        const val ACTION_DECLINE_CALL = "com.example.action.DECLINE_CALL"
    }
}
