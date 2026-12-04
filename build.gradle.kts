plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    // Compose compiler: ships with Kotlin, same version.
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    // Screenshots of Compose screens in JVM tests (Robolectric), no device needed.
    id("io.github.takahirom.roborazzi") version "1.81.0" apply false
}
