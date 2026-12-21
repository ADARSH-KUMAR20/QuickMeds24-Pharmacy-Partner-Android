package com.quickmeds24.pharmacy.data.api

import android.content.Context
import android.content.SharedPreferences

object PartnerTokenManager {
    private const val PREFS_NAME = "quickmeds_partner_auth"
    private const val KEY_ACCESS = "access_token"
    private const val KEY_REFRESH = "refresh_token"
    private const val KEY_PHARMACY_ID = "pharmacy_id"
    private const val KEY_PHARMACY_NAME = "pharmacy_name"
    private const val KEY_PHARMACY_BRANCH = "pharmacy_branch"
    private const val KEY_PHARMACY_PHONE = "pharmacy_phone"

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    val accessToken: String? get() = prefs?.getString(KEY_ACCESS, null)
    val refreshToken: String? get() = prefs?.getString(KEY_REFRESH, null)
    val pharmacyId: String? get() = prefs?.getString(KEY_PHARMACY_ID, null)
    val pharmacyName: String? get() = prefs?.getString(KEY_PHARMACY_NAME, null)
    val pharmacyBranch: String? get() = prefs?.getString(KEY_PHARMACY_BRANCH, null)
    val pharmacyPhone: String? get() = prefs?.getString(KEY_PHARMACY_PHONE, null)

    fun saveSession(
        accessToken: String,
        refreshToken: String,
        pharmacyId: String,
        pharmacyName: String,
        pharmacyBranch: String,
        pharmacyPhone: String
    ) {
        prefs?.edit()
            ?.putString(KEY_ACCESS, accessToken)
            ?.putString(KEY_REFRESH, refreshToken)
            ?.putString(KEY_PHARMACY_ID, pharmacyId)
            ?.putString(KEY_PHARMACY_NAME, pharmacyName)
            ?.putString(KEY_PHARMACY_BRANCH, pharmacyBranch)
            ?.putString(KEY_PHARMACY_PHONE, pharmacyPhone)
            ?.apply()
    }

    fun hasSession(): Boolean = !accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank()

    fun clear() {
        prefs?.edit()?.clear()?.apply()
    }
}

