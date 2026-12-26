package com.quickmeds24.pharmacy.util

import android.app.Activity
import android.util.Log
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit

object FirebasePhoneAuthHelper {
    private const val TAG = "PartnerPhoneAuth"
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private var storedVerificationId: String? = null
    private var storedResendToken: PhoneAuthProvider.ForceResendingToken? = null

    fun sendOtp(
        activity: Activity,
        e164Phone: String,
        isResend: Boolean = false,
        onCodeSent: (verificationId: String) -> Unit,
        onAutoVerified: (firebaseIdToken: String) -> Unit,
        onError: (message: String) -> Unit
    ) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.i(TAG, "Partner phone auto-verified")
                signInWithCredential(credential, onAutoVerified, onError)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e(TAG, "Partner phone OTP failed: ${e.message}", e)
                val friendly = when (e) {
                    is FirebaseAuthInvalidCredentialsException ->
                        "Invalid phone number or Firebase SHA fingerprint missing."
                    is FirebaseTooManyRequestsException ->
                        "Too many OTP attempts. Please try again after a few minutes."
                    is FirebaseAuthMissingActivityForRecaptchaException ->
                        "Verification requires an active screen. Please retry."
                    else -> e.localizedMessage ?: "Failed to send SMS OTP. Please retry."
                }
                onError(friendly)
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                storedVerificationId = verificationId
                storedResendToken = token
                onCodeSent(verificationId)
            }
        }

        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(e164Phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (isResend && storedResendToken != null) {
            builder.setForceResendingToken(storedResendToken!!)
        }

        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    fun verifyCode(
        otpCode: String,
        onSuccess: (firebaseIdToken: String) -> Unit,
        onError: (message: String) -> Unit
    ) {
        val vId = storedVerificationId
        if (vId.isNullOrBlank()) {
            onError("OTP session expired. Please request a new OTP.")
            return
        }
        val clean = otpCode.filter { it.isDigit() }
        if (clean.length != 6) {
            onError("Please enter the complete 6-digit SMS OTP.")
            return
        }
        val credential = PhoneAuthProvider.getCredential(vId, clean)
        signInWithCredential(credential, onSuccess, onError)
    }

    private fun signInWithCredential(
        credential: PhoneAuthCredential,
        onSuccess: (firebaseIdToken: String) -> Unit,
        onError: (message: String) -> Unit
    ) {
        auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    val msg = when (val ex = task.exception) {
                        is FirebaseAuthInvalidCredentialsException -> "Incorrect SMS OTP. Please try again."
                        else -> ex?.localizedMessage ?: "SMS OTP verification failed."
                    }
                    onError(msg)
                    return@addOnCompleteListener
                }
                val user = auth.currentUser
                if (user == null) {
                    onError("Firebase sign-in returned no user.")
                    return@addOnCompleteListener
                }
                user.getIdToken(true)
                    .addOnSuccessListener { result ->
                        val token = result.token
                        if (token.isNullOrBlank()) {
                            onError("Could not obtain Firebase ID token.")
                        } else {
                            onSuccess(token)
                        }
                    }
                    .addOnFailureListener { e ->
                        onError(e.localizedMessage ?: "Failed to retrieve Firebase ID token.")
                    }
            }
    }

    fun signOut() {
        storedVerificationId = null
        storedResendToken = null
        try {
            auth.signOut()
        } catch (_: Exception) {
        }
    }
}

