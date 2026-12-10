# Common native root for every ABI (referenced unconditionally from
# app/build.gradle):
#   * mp_capstone_jni (Capstone 5.0.9 decoder bridge, BSD-3-Clause) is
#     always built via capstone-jni/ -- there is no prebuilt for it.
#   * mp_zstd and mp_aapt2_jni are built from the vendored sources only
#     when no prebuilt .so exists for ${ANDROID_ABI} in src/main/jniLibs;
#     when a prebuilt exists it is packaged as-is and rebuilding it here
#     would duplicate the library in the APK.
# Note: libmpio.so (mpio/mpio.c) is compiled for all 4 ABIs by the Gradle
# `buildMpioNative` task via tools/build-mpio.py into generated jniLibs, so it is
# intentionally excluded here to avoid duplicate packaging.
cmake_minimum_required(VERSION 3.22.1)
project(mp_native C)

set(MP_PREBUILT_LIB_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})
# MP_ZSTD_PREBUILT_ARM64 / MP_AAPT2_PREBUILT_ARM64 are passed by Gradle purely
# as configuration-hash sentinels (see app/build.gradle); the per-ABI EXISTS
# checks below remain authoritative.
message(STATUS "mp_native: prebuilt sentinels zstd=${MP_ZSTD_PREBUILT_ARM64} "
        "aapt2=${MP_AAPT2_PREBUILT_ARM64} abi=${ANDROID_ABI}")

if(EXISTS ${MP_PREBUILT_LIB_DIR}/libmp_zstd.so)
    message(STATUS "mp_zstd: using prebuilt for ${ANDROID_ABI}, not rebuilding")
else()
    message(STATUS "mp_zstd: no prebuilt for ${ANDROID_ABI}, building from vendored sources")
    set(ZSTD_DIR ${CMAKE_CURRENT_SOURCE_DIR}/zstd)

    file(GLOB ZSTD_COMMON   ${ZSTD_DIR}/common/*.c)
    file(GLOB ZSTD_COMPRESS ${ZSTD_DIR}/compress/*.c)
    file(GLOB ZSTD_DECOMPRESS ${ZSTD_DIR}/decompress/*.c)

    add_library(mp_zstd SHARED
            zstd_bridge.c
            ${ZSTD_COMMON}
            ${ZSTD_COMPRESS}
            ${ZSTD_DECOMPRESS})

    target_include_directories(mp_zstd PRIVATE
            ${ZSTD_DIR}
            ${ZSTD_DIR}/common
            ${ZSTD_DIR}/compress
            ${ZSTD_DIR}/decompress)

    # The upstream Makefiles define these for release builds; keep sizes small.
    # ZSTD_DISABLE_ASM: use the portable C Huffman decoder everywhere (the .S
    # optimiser is x86-64-only and not vendored; the C path works on all ABIs).
    target_compile_definitions(mp_zstd PRIVATE
            NDEBUG=1
            XXH_NAMESPACE=ZSTD_
            ZSTD_DISABLE_ASM=1
            ZSTD_MULTITHREAD=1)

    target_compile_options(mp_zstd PRIVATE
            -Oz
            -ffunction-sections
            -fdata-sections
            -fvisibility=hidden)

    target_link_options(mp_zstd PRIVATE -Wl,--gc-sections)
    target_link_libraries(mp_zstd log)
endif()

if(EXISTS ${MP_PREBUILT_LIB_DIR}/libmp_aapt2_jni.so)
    message(STATUS "mp_aapt2_jni: using prebuilt for ${ANDROID_ABI}, not rebuilding")
else()
    message(STATUS "mp_aapt2_jni: no prebuilt for ${ANDROID_ABI}, building from source")
    # JNI runner for the on-demand AAPT2 PIE binary. The binary is downloaded at
    # runtime; this tiny wrapper dlopen()s it (after DF_1_PIE is cleared) and calls
    # its main() in a forked child.
    add_library(mp_aapt2_jni SHARED aapt2_jni.c)
    target_compile_options(mp_aapt2_jni PRIVATE -Oz -fvisibility=hidden)
    target_link_options(mp_aapt2_jni PRIVATE
            -Wl,--gc-sections
            -Wl,-z,max-page-size=16384)
    target_link_libraries(mp_aapt2_jni dl log)
endif()

# Capstone decoder bridge: always built (no prebuilt ships in jniLibs).
add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/capstone-jni
        ${CMAKE_CURRENT_BINARY_DIR}/capstone-jni)
