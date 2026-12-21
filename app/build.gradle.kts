plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.quickmeds24.pharmacy"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.quickmeds24.pharmacy"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "env"
    productFlavors {
        create("localStaging") {
            dimension = "env"
            applicationIdSuffix = ".localstaging"
            versionNameSuffix = "-local"
            resValue("string", "app_name", "QuickMeds24 Partner Local")
            buildConfigField("String", "ENV_NAME", "\"localStaging\"")
            buildConfigField("String", "API_BASE_URL", "\"http://10.26.207.236:4000/\"")
            buildConfigField("String", "WS_BASE_URL", "\"ws://10.26.207.236:4000/\"")
            manifestPlaceholders["usesCleartextTraffic"] = true
        }
        create("staging") {
            dimension = "env"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            resValue("string", "app_name", "QuickMeds24 Partner Staging")
            buildConfigField("String", "ENV_NAME", "\"staging\"")
            buildConfigField("String", "API_BASE_URL", "\"https://baking-deserve-ordering-limitation.trycloudflare.com/\"")
            buildConfigField("String", "WS_BASE_URL", "\"wss://baking-deserve-ordering-limitation.trycloudflare.com/\"")
            manifestPlaceholders["usesCleartextTraffic"] = false
        }
        create("prod") {
            dimension = "env"
            resValue("string", "app_name", "QuickMeds24 Partner")
            buildConfigField("String", "ENV_NAME", "\"prod\"")
            buildConfigField("String", "API_BASE_URL", "\"https://api.quickmeds24.com/\"")
            buildConfigField("String", "WS_BASE_URL", "\"wss://api.quickmeds24.com/\"")
            manifestPlaceholders["usesCleartextTraffic"] = false
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Networking for live PostgreSQL backend + JWT session refresh
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.google.code.gson:gson:2.11.0")

    debugImplementation(libs.androidx.ui.tooling)
}

