plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.aizen.glassclock"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aizen.glassclock"
        minSdk = 31
        targetSdk = 35
        versionCode = 401  // X*100 + Y
        versionName = "4.1"
    }

    // Fixed debug key, committed on purpose: every CI run signs with the same key,
    // so a new APK installs over the previous one instead of failing.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Only extra dependency allowed by the spec: periodic weather fetch.
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
