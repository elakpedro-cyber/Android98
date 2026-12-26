# SPDX-License-Identifier: GPL-2.0-or-later
param(
    [string]$Sdk = "$PSScriptRoot/../build/android-sdk",
    [string]$NdkVersion = "27.2.12479018",
    [int]$Api = 28,
    [int]$Jobs = 12,
    [switch]$FixedFunctionOnly
)
$ErrorActionPreference = "Stop"
$root = (Resolve-Path "$PSScriptRoot/..").Path
$sdk = (Resolve-Path $Sdk).Path.Replace('\','/')
$ndk = "$sdk/ndk/$NdkVersion"
$cmake = "$sdk/cmake/3.22.1/bin/cmake.exe"
$ninja = "$sdk/cmake/3.22.1/bin/ninja.exe"
foreach ($p in @($cmake,$ninja,"$ndk/build/cmake/android.toolchain.cmake")) {
    if (!(Test-Path -LiteralPath $p)) { throw "Missing Android build component $p" }
}
if ($IsWindows) {
    $git = Get-Command git.exe -ErrorAction Stop
    $shdir = Join-Path (Split-Path (Split-Path $git.Source)) "usr/bin"
    if (Test-Path "$shdir/sh.exe") { $env:Path = "$shdir;$env:Path" }
    if (!(Get-Command sh.exe -ErrorAction SilentlyContinue)) { throw "Install Git for Windows (QEMU configure needs a POSIX shell)" }
}
$out = "$root/build/android-native"
$shaderc = "$root/build/android-shaderc/libs/c++_static/arm64-v8a/libshaderc.a"
if ($FixedFunctionOnly) {
    $shaderc = ""
} elseif (!(Test-Path -LiteralPath $shaderc)) {
    & "$PSScriptRoot/build_android_shaderc.ps1" -Sdk $Sdk -NdkVersion $NdkVersion -Api $Api -Jobs ([Math]::Min($Jobs,6))
    if (!(Test-Path -LiteralPath $shaderc)) { throw "Android shader compiler missing" }
}
& $cmake -S "$root/native-android" -B $out -G Ninja "-DCMAKE_MAKE_PROGRAM=$ninja" `
    "-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake" `
    "-DANDROID_ABI=arm64-v8a" "-DANDROID_PLATFORM=android-$Api" `
    "-DANDROID_STL=c++_static" "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON" `
    "-DCMAKE_BUILD_TYPE=Release" "-DCMAKE_CXX_FLAGS_RELEASE=-O1 -DNDEBUG" "-DNEO98_SHADERC_A=$shaderc"
if ($LASTEXITCODE) { throw "Android configuration failed ($LASTEXITCODE)" }
& $cmake --build $out --parallel $Jobs --target neo98_android neo98_android_smoke
if ($LASTEXITCODE) { throw "Android compilation failed ($LASTEXITCODE)" }
Write-Host "Native library: $out/libneo98_android.so"
Write-Host "Smoke executable: $out/neo98_android_smoke"
