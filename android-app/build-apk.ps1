$ErrorActionPreference = "Stop"

$SdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$BuildTools = Join-Path $SdkRoot "build-tools\35.0.0"
$Platform = Join-Path $SdkRoot "platforms\android-35\android.jar"

$AppDir = $PSScriptRoot
$RepoRoot = Split-Path -Parent $AppDir
$BuildDir = Join-Path $AppDir "build"
$DistDir = Join-Path $RepoRoot "dist"

$JavaBin = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin" } else { "C:\Program Files\Java\jdk-21.0.12.1\bin" }
$Javac = Join-Path $JavaBin "javac.exe"
$Keytool = Join-Path $JavaBin "keytool.exe"

$Aapt2 = Join-Path $BuildTools "aapt2.exe"
$D8 = Join-Path $BuildTools "d8.bat"
$Zipalign = Join-Path $BuildTools "zipalign.exe"
$Apksigner = Join-Path $BuildTools "apksigner.bat"

if (-not (Test-Path $Platform)) { throw "android.jar not found at $Platform" }
if (-not (Test-Path $Aapt2)) { throw "aapt2.exe not found at $Aapt2" }

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path (Join-Path $BuildDir "compiled_res"), (Join-Path $BuildDir "gen"), (Join-Path $BuildDir "classes"), (Join-Path $BuildDir "dex"), $DistDir | Out-Null

Write-Host "[1/4] Compilando recursos XML com aapt2..."
& $Aapt2 compile --dir (Join-Path $AppDir "res") -o (Join-Path $BuildDir "compiled_res\res.zip")
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

$UnalignedApk = Join-Path $BuildDir "unaligned.apk"
& $Aapt2 link `
    -I $Platform `
    --manifest (Join-Path $AppDir "AndroidManifest.xml") `
    --java (Join-Path $BuildDir "gen") `
    -o $UnalignedApk `
    (Join-Path $BuildDir "compiled_res\res.zip")
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[2/4] Compilando Java com javac..."
$Sources = Get-ChildItem -Recurse -Filter "*.java" -Path (Join-Path $AppDir "src"), (Join-Path $BuildDir "gen") | ForEach-Object { $_.FullName }
$SourcesFile = Join-Path $BuildDir "sources.txt"
$Sources | Set-Content -Path $SourcesFile -Encoding ASCII
& $Javac --release 11 -cp $Platform -d (Join-Path $BuildDir "classes") "@$SourcesFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[3/4] Convertendo bytecode para DEX com d8..."
$Classes = Get-ChildItem -Recurse -Filter "*.class" -Path (Join-Path $BuildDir "classes") | ForEach-Object { $_.FullName }
$ClassesFile = Join-Path $BuildDir "classes.txt"
$Classes | Set-Content -Path $ClassesFile -Encoding ASCII
& $D8 --lib $Platform --min-api 26 --output (Join-Path $BuildDir "dex") "@$ClassesFile"
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[4/4] Empacotando, alinhando e assinando APK..."
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$DexPath = Join-Path $BuildDir "dex\classes.dex"
$ZipArchive = [System.IO.Compression.ZipFile]::Open($UnalignedApk, [System.IO.Compression.ZipArchiveMode]::Update)
$Existing = $ZipArchive.GetEntry("classes.dex")
if ($Existing) { $Existing.Delete() }
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($ZipArchive, $DexPath, "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
$ZipArchive.Dispose()

$AlignedApk = Join-Path $BuildDir "aligned.apk"
& $Zipalign -f 4 $UnalignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$Keystore = Join-Path $AppDir "release.keystore"
if (-not (Test-Path $Keystore)) {
    & $Keytool -genkeypair -v `
        -keystore $Keystore `
        -storepass vlcsync123 -keypass vlcsync123 `
        -alias vlcsync -keyalg RSA -keysize 2048 -validity 10000 `
        -dname "CN=AMusicasSync, OU=Media, O=AMusicas, L=BR, ST=BR, C=BR"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

$OutApk = Join-Path $DistDir "AMusicas-VLC-Sync.apk"
& $Apksigner sign `
    --ks $Keystore `
    --ks-pass pass:vlcsync123 `
    --key-pass pass:vlcsync123 `
    --out $OutApk `
    $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed" }

& $Apksigner verify -v $OutApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

Get-Item $OutApk | Select-Object FullName, Length
