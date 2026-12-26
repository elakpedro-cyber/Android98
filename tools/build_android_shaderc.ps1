# SPDX-License-Identifier: GPL-2.0-or-later
param(
    [string]$Sdk = "$PSScriptRoot/../build/android-sdk",
    [string]$NdkVersion = "27.2.12479018",
    [int]$Api = 28,
    [int]$Jobs = 6
)
$ErrorActionPreference = "Stop"
$root = (Resolve-Path "$PSScriptRoot/..").Path.Replace('\','/')
$ndk = (Resolve-Path "$Sdk/ndk/$NdkVersion").Path.Replace('\','/')
$out = "$root/build/android-shaderc"
New-Item -ItemType Directory -Force $out | Out-Null
@"
APP_ABI := arm64-v8a
APP_PLATFORM := android-$Api
APP_STL := c++_static
APP_OPTIM := release
"@ | Set-Content -Encoding ascii "$out/Application.mk"
$log = "$root/build/android-shaderc-build.log"
$ErrorActionPreference = "Continue"
& "$ndk/ndk-build.cmd" "-j$Jobs" "NDK_PROJECT_PATH=$out" "APP_BUILD_SCRIPT=$ndk/sources/third_party/shaderc/Android.mk" "NDK_APPLICATION_MK=$out/Application.mk" "NDK_OUT=$out/obj" "NDK_APP_LIBS_OUT=$out/libs" "libshaderc_combined" 2>&1 | Tee-Object $log
$result = $LASTEXITCODE
$ErrorActionPreference = "Stop"
if ($result) {
    # NDK r27's Windows makefile quotes the MRI script, causing only the final
    # archive combine to fail. Never reinterpret an actual source build error.
    if (!(Select-String -LiteralPath $log -SimpleMatch 'unknown command: "create' -Quiet)) {
        throw "NDK shaderc compilation failed ($result)"
    }
    & python "$root/tools/combine_android_shaderc.py" --ndk $ndk --out $out
    if ($LASTEXITCODE) { throw "NDK shaderc archive combine failed" }
}
if (!(Test-Path -LiteralPath "$out/libs/c++_static/arm64-v8a/libshaderc.a")) { throw "Combined shaderc archive missing" }
