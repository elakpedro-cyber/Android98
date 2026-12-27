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
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${ROOT}/tools/native_app.py")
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
target_link_libraries(neo98_android PRIVATE unicorn log dl z android)
add_executable(neo98_android_smoke android_smoke.cpp)
target_link_libraries(neo98_android_smoke PRIVATE neo98_android)

# Static Android ARM64 code-only smoke: no Android framework or system
# files needed. Can also be exercised by qemu-aarch64 user mode on Linux.
add_executable(neo98_android_static_cpu EXCLUDE_FROM_ALL cpu_smoke.cpp
    "${ROOT}/src/x86_cpu.cpp" "${ROOT}/src/x86_address_space.cpp" "${ROOT}/src/x86_cpu_unicorn.cpp")
target_include_directories(neo98_android_static_cpu PRIVATE "${ROOT}/src")
target_link_options(neo98_android_static_cpu PRIVATE -static)
target_link_libraries(neo98_android_static_cpu PRIVATE unicorn dl m)
# Keep the original Vulkan rasterizer; only desktop-specific WSI is disabled.
# The guest is still translated by Unicorn. GDI and the existing compositor
# receive actual GPU readbacks until Android gains a direct Surface path.
option(NEO98_ANDROID_VULKAN "Enable the upstream Vulkan GPU backend on Android" ON)
if(NEO98_ANDROID_VULKAN)
    if(CMAKE_HOST_WIN32)
        set(NDK_SHADER_HOST windows-x86_64)
    elseif(CMAKE_HOST_APPLE)
        set(NDK_SHADER_HOST darwin-x86_64)
    else()
        set(NDK_SHADER_HOST linux-x86_64)
    endif()
    find_program(NEO98_GLSLC NAMES glslc HINTS "${CMAKE_ANDROID_NDK}/shader-tools/${NDK_SHADER_HOST}" REQUIRED)
    set(SHADERS "${CMAKE_CURRENT_BINARY_DIR}/generated/vulkan_shaders.h")
    file(GLOB VULKAN_GLSL CONFIGURE_DEPENDS "${ROOT}/tools/shaders/linux_*")
    add_custom_command(OUTPUT "${SHADERS}"
        COMMAND "${Python3_EXECUTABLE}" "${ROOT}/tools/build_vulkan_shaders.py"
                --compiler "${NEO98_GLSLC}" --output "${SHADERS}"
        DEPENDS "${ROOT}/tools/build_vulkan_shaders.py" ${VULKAN_GLSL}
        VERBATIM)
    add_library(neo98_android_vulkan OBJECT
        "${ROOT}/tools/host_vulkan.cpp" "${ROOT}/tools/vulkan_program.cpp"
        "${ROOT}/src/d3d_shader_msl.cpp" "${SHADERS}")
    target_compile_definitions(neo98_android_vulkan PRIVATE NEO98_VULKAN_SHADERS_HEADER="${SHADERS}")
    set(NEO98_SHADERC_A "${ROOT}/build/android-shaderc/libs/c++_static/arm64-v8a/libshaderc.a"
        CACHE FILEPATH "NDK-built Android ARM64 shaderc combined static archive")
    set(SHADERC_LINK)
    if(EXISTS "${NEO98_SHADERC_A}")
        target_compile_definitions(neo98_android_vulkan PRIVATE NEO98_STATIC_SHADERC)
        target_include_directories(neo98_android_vulkan PRIVATE
            "${CMAKE_ANDROID_NDK}/sources/third_party/shaderc/libshaderc/include")
        list(APPEND SHADERC_LINK "${NEO98_SHADERC_A}")
        message(STATUS "Android Vulkan includes programmable shaderc source compiler")
    else()
        message(STATUS "Android Vulkan fixed function only; build shaderc for programmable Direct3D shaders")
    endif()
    target_sources(neo98_android PRIVATE $<TARGET_OBJECTS:neo98_android_vulkan> android_gdi_gpu.cpp "${SHADERS}")
    target_compile_definitions(neo98_android PRIVATE NEO98_VULKAN_SHADERS_HEADER="${SHADERS}")
    target_compile_definitions(neo98_android PRIVATE NEO98_WITH_VULKAN)
    target_link_libraries(neo98_android PRIVATE vulkan jnigraphics ${SHADERC_LINK})
    add_executable(neo98_android_vulkan_tests EXCLUDE_FROM_ALL "${ROOT}/tools/test_vulkan.cpp"
        $<TARGET_OBJECTS:neo98_android_vulkan>)
    target_compile_options(neo98_android_vulkan_tests PRIVATE -UNDEBUG)
    target_link_libraries(neo98_android_vulkan_tests PRIVATE vulkan log dl ${SHADERC_LINK})
endif()

# GDI and USER hot native paths: vectorize the scanline and pixel loops.
set_source_files_properties("${ROOT}/src/dibeng.cpp" "${ROOT}/src/gdi.cpp" "${ROOT}/src/user.cpp"
    "${ROOT}/src/user_draw.cpp" "${ROOT}/src/dib_text.cpp"
    PROPERTIES COMPILE_OPTIONS "-O3")
if(NEO98_ANDROID_VULKAN)
    add_executable(neo98_android_gdi_tests EXCLUDE_FROM_ALL android_gdi_test.cpp android_gdi_gpu.cpp
        "${ROOT}/src/dibeng.cpp" "${SHADERS}")
    target_include_directories(neo98_android_gdi_tests PRIVATE "${ROOT}/src")
    target_compile_definitions(neo98_android_gdi_tests PRIVATE NEO98_RUNTIME_CONTENT NEO98_WITH_VULKAN NEO98_VULKAN_SHADERS_HEADER="${SHADERS}")
    target_link_libraries(neo98_android_gdi_tests PRIVATE vulkan log)
endif()
# Optional pinned FEXCore built by tools/build_android_fex.ps1. Keep Unicorn
# available for fallback and comparison; never select FEX without linking it.
option(NEO98_ANDROID_FEX "Enable experimental FEX x86 engine" OFF)
if(NEO98_ANDROID_FEX)
    set(FEX_SOURCE "${ROOT}/build/fex-host/source")
    set(FEX_BUILD "${ROOT}/build/fex-android" CACHE PATH "Pinned FEXCore Android build directory")
    option(NEO98_ANDROID_FEX_LTO "Link FEXCore using ThinLTO" OFF)
    option(NEO98_ANDROID_FEX_BRIDGE_LTO "Compile the Neo98 FEX bridge using ThinLTO" OFF)
    set(NEO98_ANDROID_FEX_BRIDGE_OPT_LEVEL "2" CACHE STRING "Neo98 FEX bridge optimization level")
    if(NOT NEO98_ANDROID_FEX_BRIDGE_OPT_LEVEL MATCHES "^[23]$")
        message(FATAL_ERROR "FEX bridge optimization level must be 2 or 3")
    endif()
    set(FEX_LIBS
        "${FEX_BUILD}/FEXCore/Source/libFEXCore.a"
        "${FEX_BUILD}/FEXCore/Source/libFEXCore_Base.a"
        "${FEX_BUILD}/FEXCore/Source/libJemallocDummy.a"
        "${FEX_BUILD}/External/fmt/libfmt.a"
        "${FEX_BUILD}/External/xxhash/cmake_unofficial/libxxhash.a"
        "${FEX_BUILD}/External/SoftFloat-3e/libsoftfloat_3e.a"
        "${FEX_BUILD}/External/cephes/libcephes_128bit.a"
        "${FEX_BUILD}/External/tiny-json/libtiny-json.a")
    foreach(lib IN LISTS FEX_LIBS)
        if(NOT EXISTS "${lib}")
            message(FATAL_ERROR "Missing FEX Android library: ${lib}")
        endif()
    endforeach()
    add_library(neo98_fex_host OBJECT "${ROOT}/tools/host_fex_cpu.cpp")
    set_property(TARGET neo98_fex_host PROPERTY CXX_STANDARD 20)
    target_include_directories(neo98_fex_host PRIVATE
        "${FEX_SOURCE}/FEXCore/include" "${FEX_BUILD}/include"
        "${FEX_SOURCE}/External/fmt/include" "${FEX_SOURCE}/FEXHeaderUtils"
        "${FEX_SOURCE}/External/unordered_dense/include")
    target_compile_definitions(neo98_fex_host PRIVATE ARCHITECTURE_arm64=1 FEX_DISABLE_TELEMETRY=1)
    target_compile_options(neo98_fex_host PRIVATE "-O${NEO98_ANDROID_FEX_BRIDGE_OPT_LEVEL}")
    if(NEO98_ANDROID_FEX_BRIDGE_LTO)
        target_compile_options(neo98_fex_host PRIVATE -flto=thin)
    endif()
    target_sources(neo98_android PRIVATE $<TARGET_OBJECTS:neo98_fex_host>)
    set_source_files_properties(android_runtime.cpp PROPERTIES COMPILE_DEFINITIONS NEO98_ANDROID_FEX=1)
    target_link_libraries(neo98_android PRIVATE "-Wl,--start-group" ${FEX_LIBS} "-Wl,--end-group")
    add_executable(neo98_android_fex_tests EXCLUDE_FROM_ALL android_fex_test.cpp
        "${ROOT}/src/x86_cpu.cpp" "${ROOT}/src/x86_address_space.cpp" "${ROOT}/src/x86_cpu_unicorn.cpp"
        $<TARGET_OBJECTS:neo98_fex_host>)
    target_include_directories(neo98_android_fex_tests PRIVATE "${ROOT}/src")
    target_compile_options(neo98_android_fex_tests PRIVATE -UNDEBUG -O2)
    target_link_libraries(neo98_android_fex_tests PRIVATE unicorn dl log "-Wl,--start-group" ${FEX_LIBS} "-Wl,--end-group")
    if(NEO98_ANDROID_FEX_LTO OR NEO98_ANDROID_FEX_BRIDGE_LTO)
        target_link_options(neo98_android PRIVATE -flto=thin)
        target_link_options(neo98_android_fex_tests PRIVATE -flto=thin)
    endif()
endif()