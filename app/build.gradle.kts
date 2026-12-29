import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.trackrivals"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.trackrivals"
        minSdk = 31
        targetSdk = 36
        versionCode = 23
        versionName = "0.6.10"
        // 64-bit only: the S25 Ultra cannot run 32-bit code. x86_64 is for the emulator.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    buildTypes {
        debug { isDebuggable = true }
        // The one to play: optimised, so the animation runs smoothly. It is for private testing only, so it is signed with this PC's
        // own test key, the same as the debug build. That way one can be installed over the other and the saved game stays.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    // The spec files in data/ are the single source of truth, so the app reads the same files.
    sourceSets["main"].assets.srcDirs("src/main/assets", "../data")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.all { it.systemProperty("projectRoot", rootDir.absolutePath); it.maxParallelForks = 3
            // The desktop Java 21.0.13 crashes while optimising this one library function. Phones do not use this Java.
            it.jvmArgs("-XX:CompileCommand=quiet", "-XX:CompileCommand=exclude,kotlin.collections.CollectionsKt___CollectionsKt::maxOrThrow") } }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
