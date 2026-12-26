package com.quickmeds24.pharmacy.data.api

import com.quickmeds24.pharmacy.BuildConfig

enum class AppEnvironment(
    val envName: String,
    val apiBaseUrl: String,
    val wsBaseUrl: String
) {
    PROD(
        envName = "prod",
        apiBaseUrl = "https://api.qwikmeds24.com/",
        wsBaseUrl = "wss://api.qwikmeds24.com/"
    )
}

/**
 * Single source of truth for the production AWS backend hosted at https://api.qwikmeds24.com/
 */
object ApiConfig {
    val environment: AppEnvironment = AppEnvironment.PROD
    val apiBaseUrl: String = BuildConfig.API_BASE_URL
    val wsBaseUrl: String = BuildConfig.WS_BASE_URL
    val isLocalStaging: Boolean = false
}
