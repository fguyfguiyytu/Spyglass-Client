param(
    [ValidateSet('dev', 'build', 'test')]
    [string]$Action = 'dev'
)

$ErrorActionPreference = 'Stop'
$workspaceRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$launcherRoot = Join-Path $workspaceRoot 'launcher'
if (-not (Test-Path -LiteralPath $launcherRoot -PathType Container)) {
    Write-Error "Launcher project directory not found: $launcherRoot"
    exit 1
}

function Resolve-FirstExisting {
    param([string[]]$Candidates, [string]$ChildPath)
    foreach ($candidate in $Candidates) {
        if ([string]::IsNullOrWhiteSpace($candidate)) {
            continue
        }
        $resolved = Join-Path $candidate $ChildPath
        if (Test-Path -LiteralPath $resolved -PathType Leaf) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }
    return $null
}

$nodeHome = Resolve-FirstExisting -Candidates @(
    $env:SPYGLASS_NODE_HOME,
    'D:\spyglass-toolchain\node-v22.24.0-win-x64',
    (Join-Path $env:ProgramFiles 'nodejs'),
    (Join-Path $env:LOCALAPPDATA 'Programs\nodejs')
) -ChildPath 'npm.cmd'
if (-not $nodeHome) {
    $npmCommand = Get-Command npm.cmd -ErrorAction SilentlyContinue
    if ($npmCommand -and $npmCommand.Source) {
        $nodeHome = Split-Path -Parent $npmCommand.Source
    }
}
if (-not $nodeHome) {
    Write-Error 'Node.js 22 LTS / npm was not found. Install Node.js or set SPYGLASS_NODE_HOME.'
    exit 1
}
$npm = Join-Path $nodeHome 'npm.cmd'

$cargoHome = Resolve-FirstExisting -Candidates @(
    $env:CARGO_HOME,
    'D:\spyglass-toolchain\cargo',
    (Join-Path $env:USERPROFILE '.cargo')
) -ChildPath 'bin\cargo.exe'
if (-not $cargoHome) {
    Write-Error 'Rust / Cargo was not found. Install Rust stable (MSVC) or set CARGO_HOME.'
    exit 1
}
$cargoBin = Join-Path $cargoHome 'bin'

if (-not $env:RUSTUP_HOME) {
    if (Test-Path -LiteralPath 'D:\spyglass-toolchain\rustup' -PathType Container) {
        $env:RUSTUP_HOME = 'D:\spyglass-toolchain\rustup'
    } elseif (Test-Path -LiteralPath (Join-Path $env:USERPROFILE '.rustup') -PathType Container) {
        $env:RUSTUP_HOME = Join-Path $env:USERPROFILE '.rustup'
    }
}
$env:CARGO_HOME = $cargoHome
$env:PATH = "$nodeHome;$cargoBin;$env:PATH"

Set-Location -LiteralPath $launcherRoot
Write-Host "[spyglass] Node: $nodeHome"
Write-Host "[spyglass] Cargo: $cargoHome"
Write-Host "[spyglass] Launcher: $launcherRoot"

if (-not (Test-Path -LiteralPath (Join-Path $launcherRoot 'node_modules') -PathType Container)) {
    Write-Host '[spyglass] Installing locked npm dependencies...'
    & $npm ci --no-audit --no-fund
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }
}

switch ($Action) {
    'dev' {
        Write-Host '[spyglass] Starting Spyglass Launcher (Tauri 2 + Vite)...'
        & $npm run tauri:dev
        exit $LASTEXITCODE
    }
    'build' {
        Write-Host '[spyglass] Building Spyglass Launcher release executable...'
        & $npm run tauri:build -- --no-bundle
        exit $LASTEXITCODE
    }
    'test' {
        Write-Host '[spyglass] Running Spyglass Launcher typecheck and tests...'
        & $npm run check
        exit $LASTEXITCODE
    }
}
