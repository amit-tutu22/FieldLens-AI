/*
 * ── FieldLens AI · :app (Modules 06, 08 — and the lab screens of every week) ──
 *
 * WHAT: Jetpack Compose entry point. Each curriculum week adds a "lab" screen:
 *   Week 01 → Hardware Lab (GEMV bandwidth sweep)            ← this week
 *   Week 02 → Nano Lab, Week 03 → LiteRT Lab, … Week 06 → Camera + A2UI.
 *
 * CONFIG NOTES:
 *   - minSdk 26 : ML Kit GenAI Prompt API floor (Week 02).
 *   - compileSdk 37.2 / targetSdk 37 : curriculum baseline (Android 17 SDK + minor release).
 *   - abiFilters arm64-v8a : on-device AI runtimes ship arm64 only; also keeps APK small.
 *
 * 📘 LEARN: AGP 9 compiles Kotlin with "built-in Kotlin", so we only add the Compose
 * compiler plugin (`kotlin-compose`), not `org.jetbrains.kotlin.android`.
 */
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.fieldlens.ai"
    // ⚠️ PITFALL: Compose BOM 2026.12 libraries require compiling against Android 37.1+.
    // AGP 9 expresses SDK *minor* releases with this DSL (android-37.2 platform).
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.fieldlens.ai"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-week01"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // ⚠️ For local measurement only: lets you install a non-debuggable build
            // (debuggable builds run slower ART code and distort Hardware Lab numbers).
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ai-router"))
    implementation(project(":core:rag-store"))
    implementation(project(":core:agent-tools"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
