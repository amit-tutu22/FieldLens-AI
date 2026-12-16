/*
 * ── FieldLens AI · Project settings ──
 *
 * WHAT: Declares the five decoupled Gradle modules from the capstone architecture
 *       (plus :core:common for shared utilities).
 *
 * WHY THIS DESIGN: Each module maps to one or more curriculum weeks so it can be
 * built, benchmarked and unit-tested on its own:
 *
 *   :app               → Mod 06 (multimodal UI), Mod 08 (App Check) — Compose entry point
 *   :core:common       → shared helpers (android.os.Trace wrappers, result types)
 *   :core:ai-router    → Mod 01 (hardware kernels), 02 (Nano), 03 (LiteRT), 07 (ADPF), 08 (hybrid)
 *   :core:rag-store    → Mod 04 (embeddings + AppSearch)
 *   :core:agent-tools  → Mod 05 (AppFunctions, HITL, Decisions API)
 *   :benchmark         → Mod 01, 07, 08 (micro-benchmarks, Perfetto, golden eval)
 *
 * REFERENCES: [R31] Android modularization guide — see docs/REFERENCES.md
 */
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // 📘 LEARN: FAIL_ON_PROJECT_REPOS forbids per-module repositories, so every
    // AI SDK (Google Maven for ML Kit/LiteRT, Maven Central for kotlinx) is
    // resolved from one audited place.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "FieldLens-AI"

include(":app")
include(":core:common")
include(":core:ai-router")
include(":core:rag-store")
include(":core:agent-tools")
include(":benchmark")
