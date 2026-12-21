package com.quickmeds24.pharmacy.data.api

import com.quickmeds24.pharmacy.BuildConfig

enum class AppEnvironment(
    val envName: String,
    val apiBaseUrl: String,
    val wsBaseUrl: String
) {
    LOCAL_STAGING(
        envName = "localStaging",
        apiBaseUrl = "http://10.26.207.236:4000/",
        wsBaseUrl = "ws://10.26.207.236:4000/"
    ),
    STAGING(
        envName = "staging",
        apiBaseUrl = "https://baking-deserve-ordering-limitation.trycloudflare.com/",
        wsBaseUrl = "wss://baking-deserve-ordering-limitation.trycloudflare.com/"
    ),
    PROD(
        envName = "prod",
        apiBaseUrl = "https://api.quickmeds24.com/",
        wsBaseUrl = "wss://api.quickmeds24.com/"
    );

    companion object {
        fun fromName(name: String): AppEnvironment =
            entries.firstOrNull { it.envName.equals(name, ignoreCase = true) } ?: PROD
    }
}

/**
 * Single source of truth for backend URLs injected by Gradle productFlavors:
 * - localStaging -> Mac LAN server (http://10.26.207.236:4000/)
 * - staging      -> AWS Staging (https://staging-api.quickmeds24.com/)
 * - prod         -> AWS Production (https://api.quickmeds24.com/)
 */
object ApiConfig {
    val environment: AppEnvironment = AppEnvironment.fromName(BuildConfig.ENV_NAME)
    val apiBaseUrl: String = BuildConfig.API_BASE_URL
    val wsBaseUrl: String = BuildConfig.WS_BASE_URL
    val isLocalStaging: Boolean = environment == AppEnvironment.LOCAL_STAGING
}

