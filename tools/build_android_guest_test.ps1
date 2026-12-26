# SPDX-License-Identifier: GPL-2.0-or-later
# Link the compiled APK runtime objects statically against the same Android
# platform library. This executable is for QEMU-user validation, not shipping.
param([string]$Sdk = "$PSScriptRoot/../build/android-sdk",
      [string]$NdkVersion = "27.2.12479018", [int]$Api = 28)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/..").Path
$out = "$root/build/android-native"
$llvm = "$(Resolve-Path $Sdk)/ndk/$NdkVersion/toolchains/llvm/prebuilt/windows-x86_64"
$clang = "$llvm/bin/clang++.exe"
$flags = @("--target=aarch64-none-linux-android$Api","--sysroot=$llvm/sysroot")
$obj = "$out/android_log_stderr.o"
& $clang @flags -c "$root/native-android/android_log_stderr.cpp" -o $obj
if ($LASTEXITCODE) { throw "Could not compile test log adapter" }
$objects = @(Get-ChildItem -LiteralPath "$out/CMakeFiles/neo98_android.dir" -Recurse -File -Filter '*.o' | ForEach-Object FullName)
$main = "$out/CMakeFiles/neo98_android_smoke.dir/android_smoke.cpp.o"
if ($objects.Length -lt 200 -or !(Test-Path -LiteralPath $main)) {throw "Build the full Android runtime first"}
$rsp = "$out/static-guest.rsp"
@($main,$obj) + $objects + @("$out/unicorn/libunicorn.a","$out/unicorn/libx86_64-softmmu.a","$out/unicorn/libunicorn-common.a") |
    ForEach-Object { '"' + $_.Replace('\','/') + '"' } | Set-Content -Encoding ascii $rsp
& $clang @flags -static -static-libstdc++ '-Wl,-z,max-page-size=16384' '-Wl,--gc-sections' "@$rsp" -ldl -lz -lm -latomic -o "$out/neo98_android_static_guest"
if ($LASTEXITCODE) { throw "Static guest test link failed ($LASTEXITCODE)" }
Write-Host "$out/neo98_android_static_guest"
