cmake_minimum_required(VERSION 3.22.1)
project(mpcapstone C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Capstone 5.0.9 (stable): decoder only, trimmed vendored source, BSD-3-Clause.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(BUILD_STATIC_LIBS ON CACHE BOOL "" FORCE)
set(CAPSTONE_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(CAPSTONE_BUILD_CSTOOL OFF CACHE BOOL "" FORCE)
set(CAPSTONE_BUILD_CSTEST OFF CACHE BOOL "" FORCE)
set(CAPSTONE_INSTALL OFF CACHE BOOL "" FORCE)
set(CAPSTONE_ARCHITECTURE_DEFAULT OFF CACHE BOOL "" FORCE)
set(CAPSTONE_ARM_SUPPORT ON CACHE BOOL "" FORCE)
set(CAPSTONE_ARM64_SUPPORT ON CACHE BOOL "" FORCE)
set(CAPSTONE_X86_SUPPORT ON CACHE BOOL "" FORCE)
set(CAPSTONE_X86_REDUCE OFF CACHE BOOL "" FORCE)

add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/../capstone
        ${CMAKE_CURRENT_BINARY_DIR}/capstone)

add_library(mp_capstone_jni SHARED capstone_jni.c)
target_include_directories(mp_capstone_jni PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}/../capstone/include)
target_link_libraries(mp_capstone_jni capstone)

# 16 KB page support (NDK 29 default) and small binary size.
target_compile_options(mp_capstone_jni PRIVATE -fvisibility=hidden)
