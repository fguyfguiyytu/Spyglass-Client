param(
    [string]$Task = 'runClient',
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ExtraArgs
)

$ErrorActionPreference = 'Stop'
$workspaceRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$projectRoot = Join-Path $workspaceRoot 'client-mod'
if (-not (Test-Path -LiteralPath $projectRoot -PathType Container)) {
    Write-Error "Client Mod project directory not found: $projectRoot"
    exit 1
}
Set-Location -LiteralPath $projectRoot

function Test-Jdk8Home {
    param([string]$Candidate)
    if ([string]::IsNullOrWhiteSpace($Candidate)) {
        return $false
    }
    $java = Join-Path $Candidate 'bin\java.exe'
    if (-not (Test-Path -LiteralPath $java -PathType Leaf)) {
        return $false
    }
    $releaseFile = Join-Path $Candidate 'release'
    if (Test-Path -LiteralPath $releaseFile -PathType Leaf) {
        $release = Get-Content -LiteralPath $releaseFile -Raw -ErrorAction SilentlyContinue
        if ($release -match 'JAVA_VERSION="1\.8[._]') {
            return $true
        }
        if ($release -match 'JAVA_VERSION="') {
            return $false
        }
    }
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $versionOutput = (& $java -version 2>&1 | Out-String)
        return ($versionOutput -match '"1\.8\.')
    } catch {
        return $false
    } finally {
        $ErrorActionPreference = $previousPreference
    }
}

$candidates = New-Object System.Collections.Generic.List[string]
if ($env:SPYGLASS_JAVA_HOME) {
    $candidates.Add($env:SPYGLASS_JAVA_HOME)
}
if ($env:JAVA_HOME) {
    $candidates.Add($env:JAVA_HOME)
}
$javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
if ($javaCommand -and $javaCommand.Source) {
    $javaBin = Split-Path -Parent $javaCommand.Source
    $candidates.Add((Split-Path -Parent $javaBin))
}

# Common JDK 8 install locations on Windows, plus a local workstation fallback.
$patterns = @(
    (Join-Path $env:ProgramFiles 'Java\jdk1.8*'),
    (Join-Path $env:ProgramFiles 'Eclipse Adoptium\jdk8*'),
    (Join-Path $env:ProgramFiles 'Microsoft\jdk-8*'),
    (Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium\jdk8*'),
    (Join-Path $projectRoot '.jdk8')
)
foreach ($pattern in $patterns) {
    if ($pattern -and (Test-Path -LiteralPath $pattern)) {
        foreach ($directory in (Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue)) {
            $candidates.Add($directory.FullName)
        }
    }
}
$candidates.Add('D:\javamczb\untitled\toolchain\jdk8u504-b01')

$jdkHome = $null
foreach ($candidate in $candidates) {
    if (Test-Jdk8Home $candidate) {
        $jdkHome = (Resolve-Path -LiteralPath $candidate).Path
        break
    }
}

if (-not $jdkHome) {
    Write-Error ('Spyglass Client requires JDK 8. Set JAVA_HOME or SPYGLASS_JAVA_HOME to a JDK 8 installation, then run again.')
    exit 1
}

$env:JAVA_HOME = $jdkHome
Write-Host "[spyglass] Using JAVA_HOME=$env:JAVA_HOME"

$gradlew = Join-Path $projectRoot 'gradlew.bat'
if (-not (Test-Path -LiteralPath $gradlew -PathType Leaf)) {
    Write-Error "Gradle wrapper not found: $gradlew"
    exit 1
}

$arguments = @('--no-daemon', '--console=plain', $Task)
if ($ExtraArgs) {
    $arguments += $ExtraArgs
}

& $gradlew @arguments
exit $LASTEXITCODE
