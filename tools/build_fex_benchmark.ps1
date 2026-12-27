# SPDX-License-Identifier: GPL-2.0-or-later
param(
 [string]$Output="$PSScriptRoot/../build/fex-universal-bench",
 [string]$FexBuild="$PSScriptRoot/../build/fex-android",
 [string]$BridgeObject="",
 [string]$NativeBuild="$PSScriptRoot/../build/android-native",
 [switch]$StaticHarness,
 [string[]]$LinkFlags=@()
)
$ErrorActionPreference="Stop"
$root=(Resolve-Path "$PSScriptRoot/..").Path
$ndk=(Resolve-Path "$root/build/android-sdk/ndk/27.2.12479018").Path
$bin="$ndk/toolchains/llvm/prebuilt/windows-x86_64/bin"
$clang="$bin/clang++.exe"
$Output=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
$FexBuild=(Resolve-Path $FexBuild).Path
$NativeBuild=(Resolve-Path $NativeBuild).Path
New-Item -ItemType Directory -Force $Output|Out-Null
function Check { if($LASTEXITCODE){throw "Command failed: $LASTEXITCODE"} }
& "$bin/clang.exe" --target=i686-linux-android28 -c "$root/native-android/fex_bench_guest.S" -o "$Output/guest.o"
Check
$header="#pragma once"
foreach($name in @('integer','x87','sse','copy','gate')){
    & "$bin/llvm-objcopy.exe" -O binary "--only-section=.bench_$name" "$Output/guest.o" "$Output/$name.bin"
    Check
    $bytes=[IO.File]::ReadAllBytes("$Output/$name.bin")
    if(!$bytes.Length){throw "Empty guest section $name"}
    $header+=[Environment]::NewLine+"inline constexpr unsigned char bench_$name[] = {"+(($bytes|ForEach-Object {"0x{0:x2}" -f $_})-join ',')+"};"
}
[IO.File]::WriteAllText("$Output/fex_bench_guest.h",$header)
& $clang --target=aarch64-linux-android28 -std=c++17 -O2 -fno-emulated-tls -I"$root/src" -I"$Output" -c "$root/native-android/android_fex_benchmark.cpp" -o "$Output/benchmark.o"
Check
if(!$BridgeObject){
 $BridgeObject=(Get-ChildItem "$NativeBuild/CMakeFiles/neo98_fex_host.dir" -Recurse -Filter 'host_fex_cpu.cpp.o'|Select-Object -First 1).FullName
}
$cpuObjects=@(Get-ChildItem "$NativeBuild/CMakeFiles/neo98_android_fex_tests.dir" -Recurse -Filter 'x86*.cpp.o'|ForEach-Object {$_.FullName})
if(!$BridgeObject -or $cpuObjects.Count -ne 3){throw "Missing built baseline bridge or CPU objects"}
$libs=@('FEXCore/Source/libFEXCore.a','FEXCore/Source/libFEXCore_Base.a','FEXCore/Source/libJemallocDummy.a','External/fmt/libfmt.a','External/xxhash/cmake_unofficial/libxxhash.a','External/SoftFloat-3e/libsoftfloat_3e.a','External/cephes/libcephes_128bit.a','External/tiny-json/libtiny-json.a')|ForEach-Object {"$FexBuild/$_"}
$unicorn=@("$NativeBuild/unicorn/libunicorn.a","$NativeBuild/unicorn/libx86_64-softmmu.a","$NativeBuild/unicorn/libunicorn-common.a")
$link=@('--target=aarch64-linux-android28','-Wl,-z,max-page-size=16384','-Wl,--gc-sections')+$LinkFlags+@("$Output/benchmark.o",$BridgeObject)+$cpuObjects+@('-Wl,--start-group')+$libs+$unicorn+@('-Wl,--end-group','-ldl','-lm','-latomic')
& $clang @link -static-libstdc++ -llog -o "$Output/neo98_fex_benchmark"
Check
if($StaticHarness){
 & $clang --target=aarch64-linux-android28 -std=c++17 -O2 -c "$root/native-android/android_log_stderr.cpp" -o "$Output/log.o"
 Check
 & $clang @link -static "$Output/log.o" -o "$Output/neo98_fex_benchmark_static"
 Check
}
Write-Host "Benchmark: $Output/neo98_fex_benchmark"
