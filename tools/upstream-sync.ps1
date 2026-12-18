# Fetches MiruTime upstream and builds a branch whose tree already uses the
# EI Reader names, so `git merge upstream-mapped` only conflicts in files this
# fork customised. Usage: pwsh tools/upstream-sync.ps1 [-Ref upstream/main]
param(
    [string]$Ref = 'upstream/main'
)

$ErrorActionPreference = 'Stop'
Set-Location (git rev-parse --show-toplevel)

if (-not (git remote | Select-String -Pattern '^upstream$')) {
    git remote add upstream https://github.com/HnDK0/MiruTime.git
}
git fetch upstream --prune

$wt = Join-Path ([IO.Path]::GetTempPath()) ("ei-reader-upstream-" + [Guid]::NewGuid().ToString('N').Substring(0, 8))
git worktree add --detach $wt $Ref
try {
    $protected = @('README.md', 'CONTRIBUTING.md', 'SECURITY.md', 'ROADMAP.md', 'RELEASE.md', 'LICENSE')
    $utf8 = New-Object System.Text.UTF8Encoding($false)

    $files = git -C $wt ls-files
    foreach ($rel in $files) {
        $full = Join-Path $wt $rel
        if (-not (Test-Path $full -PathType Leaf)) { continue }
        $bytes = [System.IO.File]::ReadAllBytes($full)
        $probe = [System.Text.Encoding]::UTF8.GetString($bytes, 0, [Math]::Min($bytes.Length, 8192))
        if ($probe.Contains([char]0)) { continue }
        $text = [System.Text.Encoding]::UTF8.GetString($bytes)
        if ($text -notmatch '(?i)miru') { continue }

        if ($protected -contains $rel) {
            $text = $text.Replace('com.github.HnDK0.MiruTime', 'com.github.rickyond.ei-reader')
            $text = $text.Replace('dev.mirutime', 'dev.eireader').Replace('dev/mirutime', 'dev/eireader')
            $text = $text.Replace('mirutime-core', 'eireader-core').Replace('mirutime-data', 'eireader-data')
            $text = $text.Replace('@@MIRUTIME@@', 'MiruTime').Replace('MiruTime', '@@MIRUTIME@@')
            $text = [regex]::Replace($text, '\bMiru(?=[A-Z])', 'Ei')
            $text = [regex]::Replace($text, '\bMiru\b', 'EI')
            $text = $text.Replace('@@MIRUTIME@@', 'MiruTime')
        } else {
            $text = $text.Replace('com.github.HnDK0.MiruTime', 'com.github.rickyond.ei-reader')
            $text = $text.Replace('com/github/HnDK0/MiruTime', 'com/github/rickyond/ei-reader')
            $text = $text.Replace('github.com/HnDK0/MiruTime', 'github.com/rickyond/ei-reader')
            $text = $text.Replace('https://raw.githubusercontent.com/HnDK0/MiruTime/main/', 'https://raw.githubusercontent.com/rickyond/ei-reader/main/')
            $text = $text.Replace('MiruTime', 'EIReader').Replace('MIRUTIME', 'EI READER')
            $text = $text.Replace('Miru', 'Ei').Replace('miru', 'ei').Replace('MIRU', 'EI')
        }
        [System.IO.File]::WriteAllText($full, $text, $utf8)
    }

    foreach ($rel in ($files | ForEach-Object { $_ -replace '\\', '/' })) {
        $new = $rel
        if ($new -match '^mirutime-') { $new = 'eireader-' + $new.Substring('mirutime-'.Length) }
        $new = $new.Replace('/dev/mirutime/', '/dev/eireader/')
        $leaf = Split-Path $new -Leaf
        $parent = Split-Path $new -Parent
        if ($leaf -match 'Miru') { $new = Join-Path $parent ($leaf -replace 'Miru', 'Ei') }
        $new = $new -replace 'mirutime', 'eireader'
        $new = $new -replace '\\', '/'
        if ($new -ne $rel) {
            $destDir = Join-Path $wt (Split-Path $new -Parent)
            if (-not (Test-Path $destDir)) { New-Item -ItemType Directory -Path $destDir -Force | Out-Null }
            git -C $wt mv -- $rel $new
        }
    }

    git -C $wt add -A
    git -C $wt commit -q -m 'chore: map upstream MiruTime names to EI Reader'
    git -C $wt branch -f upstream-mapped HEAD
} finally {
    git worktree remove --force $wt 2>$null
}

Write-Host 'Branch upstream-mapped siap. Jalankan: git merge upstream-mapped'
