# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# Leaf's Windows update (docs/fork/auto-update.md, section 18). Leaf writes this script into its updates folder and
# starts it with Windows PowerShell as it quits. The LEAF_UPDATE_* variables say what to do. Each step goes to the
# log, and a line "failed: <reason>" in it is what the next start of Leaf tells the user.
#
# - setup: once Leaf has quit, runs the release's installer without its pages (Windows asks for permission, as the
#   installer writes to Program Files), checks the version that it installed, and starts Leaf as the user.
# - portable: once Leaf has quit, swaps the folder that Leaf runs from for the unpacked release, starts the new Leaf,
#   and puts the old folder back when the new Leaf doesn't start. The new Leaf deletes the old folder once it runs.
#
# Keep it ASCII and Windows PowerShell 5.1's: that is the PowerShell that every Windows 10 and 11 has, and it reads a
# script without a byte order mark in the system's code page.

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

function Get-Setting([string] $name) {
    return [Environment]::GetEnvironmentVariable($name)
}

# Leaf runs the script this way before it offers to restart, to know that PowerShell may run it here
if ((Get-Setting 'LEAF_UPDATE_CHECK') -eq '1') {
    'ok'
    exit 0
}

function Get-Seconds([string] $name, [int] $default) {
    $seconds = 0
    if ([int]::TryParse((Get-Setting $name), [ref] $seconds)) {
        return $seconds
    }
    return $default
}

$kind = Get-Setting 'LEAF_UPDATE_KIND'
$leafPid = [int] (Get-Setting 'LEAF_UPDATE_PID')
$folder = (Get-Setting 'LEAF_UPDATE_FOLDER').TrimEnd('\')
$from = Get-Setting 'LEAF_UPDATE_FROM'
$to = Get-Setting 'LEAF_UPDATE_TO'
$log = Get-Setting 'LEAF_UPDATE_LOG'
$reopen = (Get-Setting 'LEAF_UPDATE_REOPEN') -ne '0'
# Tests start Leaf with a stand-in, which notes it
$startCommand = Get-Setting 'LEAF_UPDATE_START'
$waitQuit = Get-Seconds 'LEAF_UPDATE_WAIT_QUIT' 120
$waitUnlock = Get-Seconds 'LEAF_UPDATE_WAIT_UNLOCK' 30
$waitStart = Get-Seconds 'LEAF_UPDATE_WAIT_START' 30
$waitSlowStart = Get-Seconds 'LEAF_UPDATE_WAIT_SLOW_START' 120
$leafExe = Join-Path $folder 'Leaf.exe'

function Say([string] $text) {
    [IO.File]::AppendAllText($log, (Get-Date).ToString('HH:mm:ss') + ' ' + $text + "`r`n")
}

function Get-Reason($record) {
    $exception = $record.Exception
    while ($null -ne $exception.InnerException) {
        $exception = $exception.InnerException
    }
    return $exception.Message
}

function Test-Running([int] $id) {
    try {
        $null = [Diagnostics.Process]::GetProcessById($id)
        return $true
    } catch {
        return $false
    }
}

# Whether Leaf runs from its folder. jpackage's launcher starts a copy of itself, which runs Java, and waits for it:
# both are Leaf.exe, and both hold the folder
function Test-LeafRuns {
    $prefix = $folder + '\'
    foreach ($process in [Diagnostics.Process]::GetProcessesByName('Leaf')) {
        $path = $null
        try {
            $path = $process.MainModule.FileName
        } catch {
        }
        if ($path -and $path.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) {
            return $true
        }
    }
    return $false
}

# Starts Leaf again, unless it quit for good (When Leaf quits)
function Start-Leaf {
    if (-not $reopen) {
        return
    }
    # The new Leaf doesn't need what told this script what to do
    foreach ($name in @(Get-ChildItem Env: | Where-Object { $_.Name -like 'LEAF_UPDATE_*' } | ForEach-Object { $_.Name })) {
        [Environment]::SetEnvironmentVariable($name, $null)
    }
    try {
        if ($startCommand) {
            & $startCommand $leafExe
        } else {
            Start-Process -FilePath $leafExe -WorkingDirectory $folder
        }
        Say "started $leafExe"
    } catch {
        Say "Leaf couldn't start ${leafExe}: $(Get-Reason $_)"
    }
}

# Renames a folder, trying again while a file in it is in use (another program, a virus scan), for $waitUnlock seconds
function Move-Folder([string] $source, [string] $target) {
    $clock = [Diagnostics.Stopwatch]::StartNew()
    while ($true) {
        try {
            [IO.Directory]::Move($source, $target)
            return $true
        } catch {
            if ($clock.Elapsed.TotalSeconds -ge $waitUnlock) {
                Say "moving $source to $target failed: $(Get-Reason $_)"
                return $false
            }
            Start-Sleep -Milliseconds 500
        }
    }
}

# The version in jpackage's configuration file, which every Leaf has: java-options=-Djpackage.app-version=1.11.0
function Get-InstalledVersion {
    $cfg = Join-Path $folder 'app\Leaf.cfg'
    if (-not (Test-Path -LiteralPath $cfg -PathType Leaf)) {
        return $null
    }
    $key = '-Djpackage.app-version='
    foreach ($line in [IO.File]::ReadAllLines($cfg)) {
        $at = $line.IndexOf($key)
        if ($at -ge 0) {
            return $line.Substring($at + $key.Length).Trim()
        }
    }
    return $null
}

# The installer: whether it installed Leaf $to
function Install-Setup {
    $setup = Get-Setting 'LEAF_UPDATE_SETUP'
    $expected = Get-Setting 'LEAF_UPDATE_SHA256'
    $setupLog = Get-Setting 'LEAF_UPDATE_SETUP_LOG'
    $file = $null

    try {
        # Held open, so that nothing changes it between the check of its SHA-256 and the end of the install
        try {
            $file = [IO.File]::Open($setup, [IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::Read)
        } catch {
            Say "failed: Leaf couldn't open the installer of Leaf ${to}: $(Get-Reason $_)"
            return $false
        }
        $sha256 = [Security.Cryptography.SHA256]::Create()
        $actual = ([BitConverter]::ToString($sha256.ComputeHash($file)) -replace '-', '').ToLowerInvariant()
        if ($actual -ne $expected) {
            Say "failed: The installer of Leaf $to changed after Leaf checked it."
            return $false
        }

        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $setup
        $info.Arguments = '/SILENT /SUPPRESSMSGBOXES /NORESTART /NOCLOSEAPPLICATIONS /LOG="' + $setupLog + '"'
        $info.UseShellExecute = $true
        $info.WorkingDirectory = Split-Path -Parent $setup
        Say "running the installer: $setup $($info.Arguments)"
        try {
            $process = [Diagnostics.Process]::Start($info)
        } catch {
            Say "failed: Leaf couldn't start the installer of Leaf ${to}: $(Get-Reason $_)"
            return $false
        }
        if ($null -eq $process) {
            Say "failed: Windows didn't start the installer of Leaf $to."
            return $false
        }
        $process.WaitForExit()
        $code = $process.ExitCode
        Say "the installer ended with exit code $code"

        # Inno Setup: 2 when the administrator prompt was declined (RespawnSetupElevated), as a silent install has no
        # page to cancel
        if ($code -eq 2) {
            Say "failed: Windows wasn't given permission to install Leaf $to."
            return $false
        }
        if ($code -ne 0) {
            Say "failed: The installer of Leaf $to stopped with exit code $code."
            return $false
        }
        $installed = Get-InstalledVersion
        if ($installed -ne $to) {
            Say "failed: The installer ended, but $folder has Leaf $installed, not $to."
            return $false
        }
        return $true
    } finally {
        if ($null -ne $file) {
            $file.Dispose()
        }
    }
}

# The portable ZIP: swaps the folders, starts the new Leaf, and puts the old folder back when it doesn't start
function Install-Portable {
    $prepared = Get-Setting 'LEAF_UPDATE_PREPARED'
    $old = Get-Setting 'LEAF_UPDATE_OLD'
    $failed = Get-Setting 'LEAF_UPDATE_FAILED'

    if (-not (Move-Folder $folder $old)) {
        Say "failed: Leaf couldn't move $folder aside, as a file in it is in use."
        Start-Leaf
        exit 1
    }
    if (-not (Move-Folder $prepared $folder)) {
        if (Move-Folder $old $folder) {
            Say "failed: Leaf couldn't move Leaf $to into $folder."
            Start-Leaf
        } else {
            Say "failed: Leaf couldn't move Leaf $to into $folder, nor Leaf $from back. Leaf $from is in $old."
        }
        exit 1
    }
    Say "Leaf $to is in place"

    if (-not $reopen) {
        Say "Leaf $to deletes Leaf $from when it first starts"
        exit 0
    }
    Start-Leaf

    # The new Leaf deletes the old folder once it runs. One that's still starting is waited for, not undone
    $clock = [Diagnostics.Stopwatch]::StartNew()
    while (Test-Path -LiteralPath $old) {
        $seconds = $clock.Elapsed.TotalSeconds
        if ($seconds -ge $waitStart) {
            $runs = Test-LeafRuns
            if ($runs -and $seconds -lt $waitStart + $waitSlowStart) {
                # Still starting
            } elseif ($runs) {
                Say "Leaf $to runs, and hasn't deleted Leaf $from yet"
                exit 0
            } else {
                $isBack = (Move-Folder $folder $failed) -and (Move-Folder $old $folder)
                if ($isBack) {
                    Say "failed: Leaf $to didn't start."
                    Start-Leaf
                } else {
                    Say "failed: Leaf $to didn't start, and Leaf couldn't put Leaf $from back. Leaf $from is in $old."
                }
                exit 1
            }
        }
        Start-Sleep -Milliseconds 250
    }
    Say "updated to Leaf $to"
}

try {
    Say "installing Leaf $to over Leaf $from in $folder ($kind)"

    # 1. Leaf quits: the process that asked, and every Leaf that runs from the folder
    $clock = [Diagnostics.Stopwatch]::StartNew()
    while ((Test-Running $leafPid) -or (Test-LeafRuns)) {
        if ($clock.Elapsed.TotalSeconds -ge $waitQuit) {
            if (Test-Running $leafPid) {
                Say "failed: Leaf $from didn't quit."
            } else {
                Say "failed: Another Leaf from $folder is still open."
                Start-Leaf
            }
            exit 1
        }
        Start-Sleep -Milliseconds 250
    }
    Say "Leaf $from quit"

    # 2. The install
    if ($kind -eq 'setup') {
        if (-not (Install-Setup)) {
            Start-Leaf
            exit 1
        }
        Say "Leaf $to is in place"
        Start-Leaf
        Say "updated to Leaf $to"
    } elseif ($kind -eq 'portable') {
        Install-Portable
    } else {
        Say "failed: Leaf doesn't know how to install $kind."
        exit 1
    }
} catch {
    Say "failed: $(Get-Reason $_)"
    Start-Leaf
    exit 1
}
exit 0
