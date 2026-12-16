/**
 * ── FieldLens AI · Module 01: JNI bridge to the NEON GEMV kernel ──
 *
 * WHAT: Loads `libfieldlens_kernels.so` (built by CMake from gemv_neon.cpp) and
 *       exposes a Kotlin-friendly [gemv] call.
 *
 * CONCEPT: JNI lets Kotlin call C/C++. The native method name is mangled from the
 *   package + class + method: `Java_com_fieldlens_core_airouter_hardware_NativeGemv_nativeGemv`.
 *   Rename this class/package and you MUST rename the C function too, or you get
 *   `UnsatisfiedLinkError` at the first call.                                 [R11]
 *
 * WHY THIS DESIGN: [isAvailable] is checked instead of crashing because JVM unit tests
 *   (and non-arm64 emulators) have no .so — the Hardware Lab simply hides the native row.
 *
 * REFERENCES:
 *   [R09] NDK CMake — https://developer.android.com/ndk/guides/cmake
 *   [R11] JNI tips — https://developer.android.com/training/articles/perf-jni
 */
package com.fieldlens.core.airouter.hardware

object NativeGemv {

    /** True once the native library is loaded on this device/process. */
    val isAvailable: Boolean = try {
        System.loadLibrary("fieldlens_kernels")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    /**
     * y = A·x using NEON FMA on [threads] native threads.
     * ⚠️ PITFALL: native code does no bounds checks — validate shapes on the Kotlin side first.
     */
    fun gemv(a: FloatArray, x: FloatArray, y: FloatArray, rows: Int, cols: Int, threads: Int = 1) {
        check(isAvailable) { "libfieldlens_kernels.so not loaded (non-arm64 or JVM test?)" }
        GemvKernels.requireShapes(a, x, y, rows, cols)
        nativeGemv(a, x, y, rows, cols, threads)
    }

    private external fun nativeGemv(a: FloatArray, x: FloatArray, y: FloatArray, rows: Int, cols: Int, threads: Int)
}
