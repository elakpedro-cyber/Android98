param(
    [Parameter(Mandatory=$true)][string]$NativeLibDir,
    [Parameter(Mandatory=$true)][string]$UiApk,
    [string]$SdkDir,
    [string]$JdkDir,
    [string]$InstallerAsset,
    [string]$GraphicsProbeAsset,
    [string]$GraphicsProbesDir,
    [string]$OutputApk
)
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
if (!$SdkDir) { $SdkDir = Join-Path $Root 'build/android-sdk' }
if (!$OutputApk) { $OutputApk = Join-Path $Root 'build/android-apk/Neo98-arm64.apk' }
if (!$JdkDir) {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin/keytool.exe"))) { $JdkDir=$env:JAVA_HOME }
    else {
        $jdkCommand=Get-Command keytool.exe -ErrorAction SilentlyContinue
        if ($jdkCommand) { $JdkDir=Split-Path -Parent (Split-Path -Parent $jdkCommand.Source) }
        else {
            $jdkCandidate=Get-ChildItem (Join-Path $env:ProgramFiles "Java") -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue |
                Where-Object { Test-Path (Join-Path $_.FullName "bin/keytool.exe") } | Sort-Object Name -Descending | Select-Object -First 1
            if ($jdkCandidate) { $JdkDir=$jdkCandidate.FullName }
        }
    }
}
if (!$JdkDir) { throw "JDK not found; specify -JdkDir." }
$tools = Join-Path $SdkDir 'build-tools/35.0.0'
$work = Join-Path $Root 'build/android-apk'
$rawApk = Join-Path $work 'unsigned.apk'
$aligned = Join-Path $work 'aligned.apk'
$key = Join-Path $work 'neo98-debug.p12'
function Run([string]$program, [string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE -ne 0) { throw "$program failed with exit code $LASTEXITCODE" }
}
foreach ($dir in @($work,(Split-Path -Parent $OutputApk))) {
    if ($dir) { New-Item -ItemType Directory -Path $dir -Force | Out-Null }
}
if ($InstallerAsset -and !(Test-Path -LiteralPath $InstallerAsset -PathType Leaf)) { throw "Installer asset ZIP missing" }
if ($GraphicsProbeAsset -and !(Test-Path -LiteralPath $GraphicsProbeAsset -PathType Leaf)) { throw "Graphics test program missing" }
$nativeLibraries = @(Get-ChildItem -LiteralPath $NativeLibDir -File -Filter '*.so')
if (!($nativeLibraries | Where-Object Name -eq 'libneo98_android.so')) {
    throw 'Missing libneo98_android.so. Refusing to package a shell-only build.'
}
foreach ($library in $nativeLibraries) {
    $fs = [IO.File]::OpenRead($library.FullName)
    try {
        $header = [byte[]]::new(20)
        if ($fs.Read($header,0,20) -ne 20 -or $header[0] -ne 0x7f -or $header[1] -ne 0x45 -or $header[2] -ne 0x4c -or $header[3] -ne 0x46 -or $header[4] -ne 2 -or $header[5] -ne 1 -or $header[16] -ne 3 -or $header[17] -ne 0 -or $header[18] -ne 0xb7 -or $header[19] -ne 0) {
            throw "Not an AArch64 little-endian shared ELF: $($library.Name)"
        }
        # Check actual ELF LOAD segment alignment, separately from ZIP alignment.
        $reader=[IO.BinaryReader]::new($fs)
        $fs.Position=32; $programOffset=$reader.ReadUInt64()
        $fs.Position=54; $programSize=$reader.ReadUInt16(); $programCount=$reader.ReadUInt16()
        if ($programSize -lt 56 -or $programCount -lt 1 -or $programOffset+[uint64]$programSize*$programCount -gt [uint64]$fs.Length) {
            throw "Invalid ELF program header table: $($library.Name)"
        }
        $loadCount=0
        for($i=0;$i -lt $programCount;$i++){
            $start=[long]($programOffset+[uint64]$programSize*$i)
            $fs.Position=$start
            if ($reader.ReadUInt32() -ne 1) { continue }
            $loadCount++
            $fs.Position=$start+8; $offset=$reader.ReadUInt64(); $vaddr=$reader.ReadUInt64()
            $fs.Position=$start+48; $alignment=$reader.ReadUInt64()
            if ($alignment -lt 16384 -or ($offset % 16384) -ne ($vaddr % 16384)) {
                throw "ELF LOAD is not 16 KiB page aligned: $($library.Name)"
            }
        }
        if ($loadCount -eq 0) { throw "No ELF LOAD segments: $($library.Name)" }

    } finally { $fs.Dispose() }
}
if (!(Test-Path -LiteralPath $UiApk -PathType Leaf)) { throw "Gradle unsigned UI APK missing. Build :app:assembleStandardRelease or :app:assembleQaRelease first." }
Copy-Item -LiteralPath (Resolve-Path -LiteralPath $UiApk).Path -Destination $rawApk -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z=[IO.Compression.ZipFile]::Open($rawApk,[IO.Compression.ZipArchiveMode]::Update)
try {
    if (!$z.GetEntry('classes.dex') -or !$z.GetEntry('AndroidManifest.xml')) { throw 'Gradle APK has no app DEX or manifest.' }
    if ($z.Entries | Where-Object { $_.FullName.StartsWith('lib/arm64-v8a/libneo98') -or $_.FullName.StartsWith('assets/neo98-installer') }) { throw 'UI APK already contains Neo98 runtime payload.' }
    if ($InstallerAsset) {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z,(Resolve-Path -LiteralPath $InstallerAsset).Path,'assets/neo98-installer.zip',[IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    }
    if ($GraphicsProbeAsset) {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z,(Resolve-Path -LiteralPath $GraphicsProbeAsset).Path,'assets/D3D6HAL.EXE',[IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
    if ($GraphicsProbesDir) {
        foreach ($name in @('DDRAWVID.EXE','D3D5HAL.EXE','D3D7HAL.EXE','D3D8HAL.EXE','D3D9HAL.EXE','GL11ICD.EXE','GDIHAL.EXE','INPUTPAD.EXE','NETCHECK.EXE','LANCHK16.EXE')) {
            $probe=Join-Path $GraphicsProbesDir $name
            if(!(Test-Path -LiteralPath $probe -PathType Leaf)){throw "Required probe missing: $name"}
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z,(Resolve-Path -LiteralPath $probe).Path,('assets/probes/'+$name),[IO.Compression.CompressionLevel]::Optimal) | Out-Null
        }
    }
    foreach ($library in $nativeLibraries) {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z,$library.FullName,('lib/arm64-v8a/'+$library.Name),[IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    }
} finally { $z.Dispose() }
Run (Join-Path $tools 'zipalign.exe') @('-f','-P','16','4',$rawApk,$aligned)
if (!(Test-Path -LiteralPath $key)) {
    # Local development signer only. Never treat this as a release-signing credential.
    Run (Join-Path $JdkDir "bin/keytool.exe") @('-genkeypair','-keystore',$key,'-storetype','PKCS12','-storepass','android','-keypass','android','-alias','neo98debug','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=Neo98 Android Development')
}
Run (Join-Path $tools 'apksigner.bat') @('sign','--ks',$key,'--ks-key-alias','neo98debug','--ks-pass','pass:android','--key-pass','pass:android','--out',$OutputApk,$aligned)
Run (Join-Path $tools 'apksigner.bat') @('verify','--verbose','--print-certs',$OutputApk)
Run (Join-Path $tools 'zipalign.exe') @('-c','-P','16','4',$OutputApk)
Run (Join-Path $tools 'aapt.exe') @('dump','badging',$OutputApk)
Get-FileHash -Algorithm SHA256 -LiteralPath $OutputApk



