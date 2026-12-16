# ─────────────────────────────────────────────────────────────────────────────
# FieldLens AI · Module 01 · Native kernels build
#
# 📘 LEARN: This produces libfieldlens_kernels.so, loaded from Kotlin with
# System.loadLibrary("fieldlens_kernels"). The library name here MUST match.
# REFERENCES: [R09] https://developer.android.com/ndk/guides/cmake
# ─────────────────────────────────────────────────────────────────────────────
cmake_minimum_required(VERSION 3.22.1)
project(fieldlens_kernels LANGUAGES CXX)

add_library(fieldlens_kernels SHARED gemv_neon.cpp)

# `log` gives us __android_log_print for diagnostics; `android` is not needed yet.
find_library(log-lib log)
target_link_libraries(fieldlens_kernels ${log-lib})
