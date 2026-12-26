package com.quickmeds24.pharmacy.util

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.quickmeds24.pharmacy.data.api.PartnerApiClient
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import com.quickmeds24.pharmacy.data.api.RegisterDeviceTokenRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Safely fetches the current FCM token and uploads it to POST /api/v1/partner/device-token.
 * No-ops gracefully if google-services.json hasn't been added yet.
 */
object FcmTokenSync {
    private const val TAG = "PartnerFCM"

    fun syncIfLoggedIn(context: Context) {
        PartnerTokenManager.init(context)
        if (!PartnerTokenManager.hasSession()) return
        if (FirebaseApp.getApps(context).isEmpty()) {
            Log.d(TAG, "Firebase not initialized yet (add app/google-services.json to enable FCM push)")
            return
        }
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                if (token.isNullOrBlank()) return@addOnSuccessListener
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        PartnerApiClient.api.registerDeviceToken(
                            RegisterDeviceTokenRequest(
                                fcmToken = token,
                                deviceId = Build.MODEL
                            )
                        )
                        Log.i(TAG, "FCM device token synced to backend")
                    } catch (e: Exception) {
                        Log.w(TAG, "FCM token upload failed: ${e.message}")
                    }
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Failed to retrieve FCM token: ${e.message}")
            }
    }
}

