# Builds Aurora without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Works on Windows PowerShell 5.1 and PowerShell 7 (Linux CI).
# Signing: set AURORA_KEYSTORE (path to .jks) and AURORA_KS_PASS. Without them, the APK is left unsigned.
param(
    [string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }),
    [string]$BuildTools = '34.0.0',
    [string]$Platform = 'android-35',
    [int]$VersionCode = 1,
    [string]$VersionName = '1.0'
)
$ErrorActionPreference = 'Stop'

$onWindows = $env:OS -eq 'Windows_NT'
$exe = if ($onWindows) { '.exe' } else { '' }
$bat = if ($onWindows) { '.bat' } else { '' }
$bt = Join-Path (Join-Path $Sdk 'build-tools') $BuildTools
$androidJar = Join-Path (Join-Path (Join-Path $Sdk 'platforms') $Platform) 'android.jar'
$javac = if ($env:JAVA_HOME) { Join-Path (Join-Path $env:JAVA_HOME 'bin') "javac$exe" } else { (Get-Command javac).Source }

$root = $PSScriptRoot
$app = Join-Path $root 'app'
$out = Join-Path $root 'build'
$gen = Join-Path $out 'gen'
$classes = Join-Path $out 'classes'

function Run([string]$what, [scriptblock]$cmd) {
    & $cmd
    if ($LASTEXITCODE -ne 0) { throw "$what failed (exit $LASTEXITCODE)" }
}

if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force $gen, $classes | Out-Null

Run 'aapt2 compile' { & (Join-Path $bt "aapt2$exe") compile --dir (Join-Path $app 'res') -o (Join-Path $out 'res.zip') }
Run 'aapt2 link' {
    & (Join-Path $bt "aapt2$exe") link -I $androidJar --manifest (Join-Path $app 'AndroidManifest.xml') `
        --java $gen --min-sdk-version 23 --target-sdk-version 30 `
        --version-code $VersionCode --version-name $VersionName `
        -o (Join-Path $out 'unaligned.apk') (Join-Path $out 'res.zip')
}

$sources = Get-ChildItem (Join-Path $app 'src'), $gen -Recurse -Filter *.java | ForEach-Object { $_.FullName }
Run 'javac' { & $javac --release 11 -classpath $androidJar -encoding UTF-8 -d $classes $sources }

$classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName }
Run 'd8' { & (Join-Path $bt "d8$bat") --release --min-api 23 --lib $androidJar --output $out $classFiles }

try { Add-Type -AssemblyName System.IO.Compression.FileSystem } catch { }
$zip = [System.IO.Compression.ZipFile]::Open((Join-Path $out 'unaligned.apk'), 'Update')
try {
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, (Join-Path $out 'classes.dex'), 'classes.dex') | Out-Null
} finally { $zip.Dispose() }

$aligned = Join-Path $out 'aligned.apk'
Run 'zipalign' { & (Join-Path $bt "zipalign$exe") -f -p 4 (Join-Path $out 'unaligned.apk') $aligned }

if ($env:AURORA_KEYSTORE -and $env:AURORA_KS_PASS) {
    $final = Join-Path $out 'Aurora.apk'
    Run 'apksigner' { & (Join-Path $bt "apksigner$bat") sign --ks $env:AURORA_KEYSTORE --ks-pass env:AURORA_KS_PASS --out $final $aligned }
    Remove-Item $aligned
    Write-Host "Built and signed: $final"
} else {
    $final = Join-Path $out 'Aurora-unsigned.apk'
    Move-Item $aligned $final
    Write-Host "Built unsigned: $final (set AURORA_KEYSTORE and AURORA_KS_PASS to sign)"
}
Remove-Item (Join-Path $out 'unaligned.apk')
