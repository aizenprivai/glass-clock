plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.aizen.glassclock"
    compileSdk = 36  // Android 16: Live Updates (Hyper Island) APIs

    defaultConfig {
        applicationId = "com.aizen.glassclock"
        minSdk = 31
        targetSdk = 36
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
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    testOptions {
        // Robolectric needs the merged resources (strings, fonts) to run the screens.
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        // Widgets stay RemoteViews; the app's own screens (clock, alarms, timers...) use Compose.
        compose = true
    }
}

dependencies {
    // Periodic weather fetch (widgets).
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // NotificationCompat with Android 16 Live Updates (ProgressStyle, promoted ongoing).
    implementation("androidx.core:core-ktx:1.17.0")

    // App screens (full clock app). Versions pinned through the Compose BOM.
    val composeBom = platform("androidx.compose:compose-bom:2025.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.11.0")

    // JVM tests: Robolectric (Android framework on the JVM) + Roborazzi screenshots.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
}
