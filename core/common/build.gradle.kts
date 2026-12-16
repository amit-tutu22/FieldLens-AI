/*
 * ── FieldLens AI · :core:common ──
 *
 * WHAT: Tiny, dependency-light module shared by every other module.
 *       Week 01 ships the `android.os.Trace` helpers used to label every
 *       inference phase so it shows up as a named slice in Perfetto.
 *
 * WHY THIS DESIGN: Tracing must be callable from :core:ai-router, :core:rag-store,
 * :core:agent-tools and :benchmark alike, without those modules depending on
 * each other. A leaf module is the only place that satisfies all of them.
 */
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.fieldlens.core.common"
    compileSdk = 37

    defaultConfig {
        minSdk = 26 // Curriculum baseline: ML Kit GenAI Prompt API requires minSdk 26.
    }

    testOptions {
        // ⚠️ PITFALL: Local JVM unit tests run against a stub android.jar where
        // every method throws "Method ... not mocked". Returning defaults lets
        // code that calls android.os.Trace run in plain JUnit tests.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation(libs.junit)
}
