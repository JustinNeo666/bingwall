param(
    [switch]$SkipBuild,
    [string]$Apk = "",
    [string]$Gradle = "",
    [string]$Aapt2 = "",
    [switch]$IncludeSource
)

$ErrorActionPreference = "Stop"
$python = if ($env:PYTHON) { $env:PYTHON } else { "python" }
$arguments = @()
if ($SkipBuild) { $arguments += "--skip-build" }
if ($Apk) { $arguments += @("--apk", $Apk) }
if ($Gradle) { $arguments += @("--gradle", $Gradle) }
if ($Aapt2) { $arguments += @("--aapt2", $Aapt2) }
if ($IncludeSource) { $arguments += "--include-source" }

& $python (Join-Path $PSScriptRoot "package-release.py") @arguments
exit $LASTEXITCODE
