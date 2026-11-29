$ErrorActionPreference = 'Stop'

$repoRoot = (git rev-parse --show-toplevel 2>$null)
if ($LASTEXITCODE -ne 0 -or -not $repoRoot) {
    throw 'Run this command from the Mori repository.'
}

$repoHooks = Join-Path $repoRoot '.githooks'
foreach ($hookName in @('pre-commit', 'commit-msg', 'pre-push', 'run-gate')) {
    if (-not (Test-Path -LiteralPath (Join-Path $repoHooks $hookName) -PathType Leaf)) {
        throw "Missing Mori hook $hookName."
    }
}

$currentHooks = git -C $repoRoot config --get core.hooksPath 2>$null
if ($currentHooks -and $currentHooks -ne '.githooks') {
    throw 'An existing hooks path is configured. Review it before changing the repository configuration.'
}

$defaultHooks = git -C $repoRoot rev-parse --path-format=absolute --git-path hooks
if (-not $currentHooks -and (Test-Path -LiteralPath $defaultHooks)) {
    $custom = @(Get-ChildItem -LiteralPath $defaultHooks -File | Where-Object { $_.Extension -ne '.sample' })
    if ($custom.Count -gt 0) {
        throw 'Non-sample hooks exist in the default directory. Review them before switching.'
    }
}

git -C $repoRoot config --local core.hooksPath .githooks
if ($LASTEXITCODE -ne 0) { throw 'Could not configure the local hook path.' }
