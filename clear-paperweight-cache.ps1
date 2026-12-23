[CmdletBinding()]
param(
    # Also delete downloaded Paper dev-bundle zips from Maven cache
    [switch]$IncludeDevBundles,

    # Re-run Gradle automatically after clearing the cache
    [switch]$Rebuild,

    # Pass -Ppaperweight.experimental.genSources=true when rebuilding
    [switch]$GenSources,

    # Optional single module to test (e.g. "v1_17_R1"); defaults to full assemble
    [string]$Module = ""
)

$ErrorActionPreference = "Stop"

# Run relative to the script directory (or current directory if pasted interactively)
$RepoRoot = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }
Push-Location $RepoRoot

try {
    Write-Host "Stopping Gradle daemons..." -ForegroundColor Cyan
    if (Test-Path ".\gradlew.bat") {
        & .\gradlew.bat --stop
    }

    $GlobalPaperweightCache = Join-Path $env:USERPROFILE ".gradle\caches\paperweight-userdev"
    if (Test-Path $GlobalPaperweightCache) {
        Write-Host "Removing global cache: $GlobalPaperweightCache" -ForegroundColor Yellow
        Remove-Item -Recurse -Force $GlobalPaperweightCache
    } else {
        Write-Host "Global paperweight cache not found (already clean)." -ForegroundColor DarkGray
    }

    Write-Host "Removing per-module paperweight project caches..." -ForegroundColor Yellow
    Get-ChildItem -Directory -Path $RepoRoot -Filter "v*" | ForEach-Object {
        $ModuleCache = Join-Path $_.FullName ".gradle\caches\paperweight"
        if (Test-Path $ModuleCache) {
            Write-Host "  Removing $ModuleCache"
            Remove-Item -Recurse -Force $ModuleCache
        }
    }

    if ($IncludeDevBundles) {
        $DevBundleCache = Join-Path $env:USERPROFILE ".gradle\caches\modules-2\files-2.1\io.papermc.paper\dev-bundle"
        if (Test-Path $DevBundleCache) {
            Write-Host "Removing Maven dev-bundle cache: $DevBundleCache" -ForegroundColor Yellow
            Remove-Item -Recurse -Force $DevBundleCache
        }
    }

    Write-Host "Paperweight cache cleared." -ForegroundColor Green

    if ($Rebuild) {
        $GradleArgs = @()
        if ($Module) {
            $GradleArgs += ":$Module`:paperweightUserdevSetup"
        } else {
            $GradleArgs += "assemble"
        }

        $GradleArgs += "--rerun-tasks"
        if ($IncludeDevBundles) {
            $GradleArgs += "--refresh-dependencies"
        }
        if ($GenSources) {
            $GradleArgs += "-Ppaperweight.experimental.genSources=true"
        }

        Write-Host "Running: .\gradlew.bat $($GradleArgs -join ' ')" -ForegroundColor Cyan
        & .\gradlew.bat @GradleArgs
        if ($LASTEXITCODE -ne 0) {
            exit $LASTEXITCODE
        }
    }
} finally {
    Pop-Location
}
