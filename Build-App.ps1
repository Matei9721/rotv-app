param(
    [ValidateSet('Debug', 'Release')][string]$Configuration = 'Release',
    [string]$JavaHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
if (!$JavaHome) { $JavaHome = Join-Path $env:ProgramFiles 'Android/Android Studio/jbr' }
if (!(Test-Path -LiteralPath (Join-Path $JavaHome 'bin/java.exe'))) {
    throw 'Set JAVA_HOME or pass -JavaHome with Android Studio''s jbr directory.'
}
$env:JAVA_HOME = $JavaHome
Push-Location $PSScriptRoot
try {
    & ./gradlew.bat "assemble$Configuration" "test${Configuration}UnitTest" "lint$Configuration" --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
    $variant = $Configuration.ToLowerInvariant()
    $apk = Join-Path $PSScriptRoot "app/build/outputs/apk/$variant/app-$variant.apk"
    if (!(Test-Path -LiteralPath $apk)) { throw "Signed APK was not produced: $apk" }
    New-Item -ItemType Directory -Path outputs -Force | Out-Null
    Copy-Item -LiteralPath $apk -Destination outputs/RomanianOnlineTv.apk -Force
    Write-Host "APK: $PSScriptRoot/outputs/RomanianOnlineTv.apk"
} finally {
    Pop-Location
}
