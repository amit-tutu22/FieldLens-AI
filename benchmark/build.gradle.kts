/*
 * ── FieldLens AI · :benchmark (Modules 01, 07, 08) ──
 *
 * WHAT: Instrumented micro-benchmarks run with androidx.benchmark's BenchmarkRule.
 *   Week 01 → GemvBenchmark (Kotlin vs NEON, 1 vs N threads, cache- vs DRAM-sized)
 *   Week 07 → Perfetto trace assertions (FieldLens_Prefill / FieldLens_Decode slices)
 *   Week 08 → Golden evaluation harness (50 prompts against FieldLensRouter)
 *
 * CONCEPT: Why a separate module and the Jetpack Microbenchmark library?          [R07][R08]
 *   - It runs on-device, warms up the JIT until timings stabilise, locks/inspects CPU
 *     clocks where possible, and reports min/median with allocation counts.
 *   - It *fails* on debuggable builds / emulators by default because those numbers are
 *     meaningless; hence `testBuildType = "release"` below.
 *
 * ⚠️ PITFALL: The release androidTest APK is signed with the debug key automatically for
 *   library modules, so no signing config is needed.
 *
 * REFERENCES:
 *   [R07] https://developer.android.com/topic/performance/benchmarking/microbenchmark-overview
 *   [R08] https://developer.android.com/topic/performance/benchmarking/microbenchmark-write
 */
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.fieldlens.benchmark"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        // 📘 LEARN: AndroidBenchmarkRunner configures the device (sustained-performance mode
        // where supported) and writes JSON results to build/outputs/connected_android_test_additional_output.
        testInstrumentationRunner = "androidx.benchmark.junit4.AndroidBenchmarkRunner"
        // 🔬 EXPERIMENT: add "EMULATOR" here to try it on an emulator — and notice how
        // different (and meaningless for a phone) the numbers are.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "UNLOCKED"
    }

    // Benchmarks must run non-debuggable code: debuggable ART disables many JIT optimisations.
    testBuildType = "release"
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    androidTestImplementation(project(":core:ai-router"))
    androidTestImplementation(libs.androidx.benchmark.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.junit)
}
