/*
 * ── FieldLens AI · Root build script ──
 *
 * WHAT: Puts the Android + Kotlin Gradle plugins on the build classpath once,
 *       without applying them (`apply false`). Each module applies what it needs.
 *
 * 📘 LEARN: Declaring plugin versions here (via the version catalog) is what
 * guarantees every module compiles with the same AGP / Kotlin compiler.
 */
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
