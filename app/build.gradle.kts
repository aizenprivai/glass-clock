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
        versionCode = 700  // X*100 + Y
        versionName = "7.0"
    }

    // Fixed key, committed on purpose (public debug-style key, password "android"): every CI run
    // signs with the same key, so a new APK installs over the previous one. Release builds keep
    // using it so 6.2+ upgrades in place from the earlier debug builds.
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
            // R8: shrink + optimise code, drop unused resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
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
