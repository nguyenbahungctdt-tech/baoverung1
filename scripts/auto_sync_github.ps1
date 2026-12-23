param(
    [string]$Message = "",
    [switch]$Watch,
    [int]$DebounceSeconds = 8
)

$ErrorActionPreference = "Stop"
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $RepoRoot

function Invoke-GitSync {
    param([string]$CommitMsg)

    $status = git status --porcelain
    if (-not $status) {
        Write-Host "[auto_sync] Khong co thay doi moi."
        return
    }

    if ([string]::IsNullOrWhiteSpace($CommitMsg)) {
        $CommitMsg = "Auto sync $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    }

    Write-Host "[auto_sync] Dang pull --rebase --autostash origin main..."
    git pull --rebase --autostash origin main
    if ($LASTEXITCODE -ne 0) {
        throw "git pull --rebase that bai."
    }

    git add -A
    git diff --cached --quiet
    if ($LASTEXITCODE -eq 0) {
        Write-Host "[auto_sync] Khong co file thay doi sau khi stage."
        return
    }

    $env:SKIP_AUTO_PUSH = "1"
    try {
        git commit -m $CommitMsg
        if ($LASTEXITCODE -ne 0) { throw "git commit that bai." }
    } finally {
        Remove-Item Env:SKIP_AUTO_PUSH -ErrorAction SilentlyContinue
    }

    Write-Host "[auto_sync] Dang push len origin main..."
    git push origin main
    if ($LASTEXITCODE -ne 0) { throw "git push that bai." }
    Write-Host "[auto_sync] Da dong bo thanh cong luc $(Get-Date -Format 'HH:mm:ss')."
}

if (-not $Watch) {
    Invoke-GitSync -CommitMsg $Message
    exit 0
}

Write-Host "[auto_sync] Dang theo doi thay doi trong: $RepoRoot (debounce ${DebounceSeconds}s, Ctrl+C de dung)"
$watcher = New-Object System.IO.FileSystemWatcher
$watcher.Path = $RepoRoot
$watcher.IncludeSubdirectories = $true
$watcher.EnableRaisingEvents = $true

$ignoreRegex = [regex]'\\(\.git|build|\.gradle|\.cxx|\.kotlin|app\\build)\\'
$script:pendingChange = $false
$script:lastEventTime = Get-Date

$onChange = {
    $fullPath = $Event.SourceEventArgs.FullPath
    if ($ignoreRegex.IsMatch($fullPath)) { return }
    $script:pendingChange = $true
    $script:lastEventTime = Get-Date
}

$createdSub = Register-ObjectEvent $watcher Created -Action $onChange
$changedSub = Register-ObjectEvent $watcher Changed -Action $onChange
$deletedSub = Register-ObjectEvent $watcher Deleted -Action $onChange
$renamedSub = Register-ObjectEvent $watcher Renamed -Action $onChange

try {
    while ($true) {
        Start-Sleep -Seconds 2
        if ($script:pendingChange) {
            $elapsed = ((Get-Date) - $script:lastEventTime).TotalSeconds
            if ($elapsed -ge $DebounceSeconds) {
                $script:pendingChange = $false
                try {
                    Invoke-GitSync -CommitMsg $Message
                } catch {
                    Write-Warning "[auto_sync] Loi dong bo: $_"
                }
            }
        }
    }
} finally {
    Unregister-Event -SourceIdentifier $createdSub.Name -ErrorAction SilentlyContinue
    Unregister-Event -SourceIdentifier $changedSub.Name -ErrorAction SilentlyContinue
    Unregister-Event -SourceIdentifier $deletedSub.Name -ErrorAction SilentlyContinue
    Unregister-Event -SourceIdentifier $renamedSub.Name -ErrorAction SilentlyContinue
    $watcher.Dispose()
}
