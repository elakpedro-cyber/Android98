# SPDX-License-Identifier: GPL-2.0-or-later
param([string]$Sdk="$PSScriptRoot/../build/android-sdk",[int]$Jobs=4,[int]$Api=28,
      [string]$Output="$PSScriptRoot/../build/fex-android",
      [switch]$EnableLto,[switch]$ProfileGenerate,[string]$ProfileUse="")
$ErrorActionPreference="Stop"
$root=(Resolve-Path "$PSScriptRoot/..").Path
$source="$root/build/fex-host/source"
if(!(Test-Path "$source/FEXCore/include/FEXCore/Core/Context.h")){
    $wsl=(wsl.exe wslpath -a ($root.Replace('\','/'))).Trim()
    & wsl.exe bash -lc "cd '$wsl' && python3 -c 'from tools.build_fex_host import prepare_source; prepare_source()'"
    if($LASTEXITCODE){throw "Pinned FEX source preparation failed"}
}
& python "$root/tools/prepare_fex_android.py"
if($LASTEXITCODE){throw "Android FEX source adaptation failed"}
$shim="$root/build/fex-host/host-tools"
New-Item -ItemType Directory -Force $shim|Out-Null
$python=(Get-Command python.exe).Source
[IO.File]::WriteAllText("$shim/python3.cmd", "@echo off`r`n`"$python`" %*`r`n")
$git=(Get-Command git.exe).Source
$env:PATH="$shim;$(Join-Path (Split-Path (Split-Path $git)) 'usr/bin');$env:PATH"
$sdk=(Resolve-Path $Sdk).Path.Replace('\','/')
$cmake="$sdk/cmake/3.22.1/bin/cmake.exe";$ndk="$sdk/ndk/27.2.12479018"
$b=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output).Replace('\','/')
if($ProfileGenerate -and $ProfileUse){throw "Choose profile generation or profile use, not both"}
$lto=if($EnableLto){"ON"}else{"OFF"}
$profileFlags=""
if($ProfileGenerate){$profileFlags="-fprofile-instr-generate"}
if($ProfileUse){$profileFlags="-fprofile-instr-use="+(Resolve-Path -LiteralPath $ProfileUse).Path.Replace('\','/')}
& $cmake -S $source -B $b -G Ninja "-DCMAKE_MAKE_PROGRAM=$sdk/cmake/3.22.1/bin/ninja.exe" "-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake" "-DANDROID_ABI=arm64-v8a" "-DANDROID_PLATFORM=android-$Api" "-DANDROID_STL=c++_static" "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON" -DCMAKE_BUILD_TYPE=Release -DBUILD_TESTING=OFF -DBUILD_THUNKS=OFF -DBUILD_FEXCONFIG=OFF -DBUILD_FEX_LINUX_TESTS=OFF -DBUILD_STEAM_SUPPORT=OFF -DENABLE_FEX_ALLOCATOR=OFF -DENABLE_JEMALLOC_GLIBC_ALLOC=OFF -DENABLE_ASSERTIONS=OFF -DENABLE_VIXL_DISASSEMBLER=OFF -DENABLE_VIXL_SIMULATOR=OFF -DENABLE_CCACHE=OFF "-DENABLE_LTO=$lto" "-DCMAKE_C_FLAGS=$profileFlags" "-DCMAKE_CXX_FLAGS=$profileFlags" -DENABLE_OFFLINE_TELEMETRY=OFF -DTUNE_CPU=none -DOVERRIDE_HASH=e2f973fe931e6dc2ce523795e51ca1ac3ca85816 -DOVERRIDE_VERSION=Neo98-Android
if($LASTEXITCODE){throw "FEX Android configuration failed"}
& $cmake --build $b --parallel $Jobs --target FEXCore FEXCore_Base JemallocDummy softfloat_3e cephes_128bit tiny-json
if($LASTEXITCODE){throw "FEX Android compilation failed"}
Write-Host "Pinned FEX Android ARM64 libraries: $b"