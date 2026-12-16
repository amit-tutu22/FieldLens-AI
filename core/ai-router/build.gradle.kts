/*
 * ── FieldLens AI · :core:ai-router ──
 *
 * WHAT: The inference brain of FieldLens. It grows week by week:
 *   Week 01 → `hardware/` : GEMV/GEMM kernels (Kotlin + native NEON) and the
 *             memory-bandwidth sweep that explains *why* LLM decode is memory-bound.
 *   Week 02 → `nano/`     : Gemini Nano via AICore (ML Kit GenAI Prompt API)
 *   Week 03 → `litert/`   : LiteRT CompiledModel + LiteRT-LM Engine
 *   Week 07 → `thermal/`  : ADPF ThermalController
 *   Week 08 → `router/`   : FieldLensRouter + Firebase AI Logic hybrid inference
 *
 * NATIVE BUILD (Week 01):
 *   📘 LEARN: `externalNativeBuild.cmake` compiles src/main/cpp with the NDK's clang
 *   and packages `libfieldlens_kernels.so` into the AAR under jni/arm64-v8a/.  [R09]
 *   We restrict to arm64-v8a because (a) every current Android AI device is ARMv8+,
 *   (b) NEON/ASIMD is *mandatory* on AArch64, so no runtime feature check is needed,
 *   and (c) LiteRT-LM (Week 03) ships arm64 binaries only.
 *
 * REFERENCES: [R09] NDK CMake guide, [R11] JNI tips — see docs/REFERENCES.md
 */
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.fieldlens.core.airouter"
    compileSdk = 37
    ndkVersion = "28.2.13676358"

    defaultConfig {
        minSdk = 26
        ndk {
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                // 📘 LEARN: -O3 enables auto-vectorisation of the *scalar* C++ loop too.
                // ⚠️ PITFALL: we deliberately do NOT pass -ffast-math: it lets the compiler
                // reorder float additions, which changes results vs. the Kotlin reference
                // and hides the effect of our hand-written multi-accumulator NEON loop.
                cppFlags += listOf("-O3", "-std=c++17")
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    testOptions {
        // Lets JVM unit tests call code that touches android.os.Trace (no-op stubs).
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":core:common"))
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
