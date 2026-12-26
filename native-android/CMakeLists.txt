# SPDX-License-Identifier: GPL-2.0-or-later
cmake_minimum_required(VERSION 3.16)
project(neo98_android LANGUAGES C CXX ASM)
if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "Use the Android NDK CMake toolchain, arm64-v8a")
endif()
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
get_filename_component(ROOT "${CMAKE_CURRENT_SOURCE_DIR}/.." ABSOLUTE)
find_package(Python3 COMPONENTS Interpreter REQUIRED)
execute_process(COMMAND "${Python3_EXECUTABLE}" "${ROOT}/tools/prepare_android_native.py"
    RESULT_VARIABLE prepared)
if(NOT prepared EQUAL 0)
    message(FATAL_ERROR "Could not prepare pinned Unicorn or generate runtime sources")
endif()
include("${ROOT}/build/android-native-deps/runtime-sources.cmake")
set(UNICORN_ARCH x86 CACHE STRING "" FORCE)
set(UNICORN_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(UNICORN_INSTALL OFF CACHE BOOL "" FORCE)
set(UNICORN_LEGACY_STATIC_ARCHIVE OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
# Unicorn's QEMU configure reads endianness from the cross compiler's object.
# Git for Windows has sh but does not ship strings; use the NDK LLVM tool.
get_filename_component(NDK_BIN "${CMAKE_C_COMPILER}" DIRECTORY)
find_program(NDK_STRINGS NAMES llvm-strings PATHS "${NDK_BIN}" NO_DEFAULT_PATH REQUIRED)
set(ENV{STRINGS} "${NDK_STRINGS}")
# The pinned QEMU configure checks for pkg-config but makes no package queries.
# Unicorn uses its bundled glib compatibility code; avoid host packages.
find_program(HOST_PKG_CONFIG pkg-config)
if(NOT HOST_PKG_CONFIG)
    set(ENV{PKG_CONFIG} "false")
endif()
add_subdirectory("${ROOT}/build/android-native-deps/unicorn" unicorn)
if(NOT EXISTS "${CMAKE_BINARY_DIR}/config-host.h" OR
   NOT EXISTS "${CMAKE_BINARY_DIR}/x86_64-softmmu/config-target.h")
    message(FATAL_ERROR "Unicorn QEMU cross configuration failed; inspect config.log")
endif()
add_library(neo98_android SHARED android_runtime.cpp android_installer.cpp ${NEO98_RUNTIME_SOURCES} "${ROOT}/src/fiber_aarch64.S")
target_include_directories(neo98_android PRIVATE "${ROOT}/src" "${ROOT}/tools")
target_compile_definitions(neo98_android PRIVATE NEO98_RUNTIME_CONTENT NEO98_NO_REGISTRY_IMAGE)
target_compile_options(neo98_android PRIVATE $<$<COMPILE_LANGUAGE:CXX>:-Werror=implicit-fallthrough>)
target_link_libraries(neo98_android PRIVATE unicorn log dl z)
add_executable(neo98_android_smoke android_smoke.cpp)
target_link_libraries(neo98_android_smoke PRIVATE neo98_android)

# Static Android ARM64 code-only smoke: no Android framework or system
# files needed. Can also be exercised by qemu-aarch64 user mode on Linux.
add_executable(neo98_android_static_cpu EXCLUDE_FROM_ALL cpu_smoke.cpp
    "${ROOT}/src/x86_cpu.cpp" "${ROOT}/src/x86_address_space.cpp" "${ROOT}/src/x86_cpu_unicorn.cpp")
target_include_directories(neo98_android_static_cpu PRIVATE "${ROOT}/src")
target_link_options(neo98_android_static_cpu PRIVATE -static)
target_link_libraries(neo98_android_static_cpu PRIVATE unicorn dl m)
