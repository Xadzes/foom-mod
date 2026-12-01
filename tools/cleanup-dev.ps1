[CmdletBinding(SupportsShouldProcess, ConfirmImpact = 'Medium')]
param(
    [switch]$Apply,
    [switch]$Legacy,
    [string]$ManifestPath
)

$ErrorActionPreference = 'Stop'
$root = Get-Item -LiteralPath (Join-Path $PSScriptRoot '..')
$prefix = $root.FullName + [IO.Path]::DirectorySeparatorChar
$reparse = [IO.FileAttributes]::ReparsePoint

function Find-SafePath([string]$RelativePath) {
    $current = $root
    foreach ($name in ($RelativePath -split '/')) {
        if ($name -in '', '.', '..' -or ($name -match '[\\:]')) {
            throw "Invalid path component: $RelativePath"
        }
        $next = Join-Path $current.FullName $name
        $current = Get-Item -LiteralPath $next -Force -ErrorAction SilentlyContinue
        if (!$current) { return }
        if (!$current.FullName.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase) -or
                ($current.Attributes -band $reparse)) {
            throw "Path leaves the workspace or is a link: $next"
        }
    }
    return $current
}

function Get-TreeEntries($Entry) {
    if ($Entry.Attributes -band $reparse) { throw "Link inside cleanup target: $($Entry.FullName)" }
    if ($Entry.PSIsContainer) {
        foreach ($child in (Get-ChildItem -LiteralPath $Entry.FullName -Force)) { Get-TreeEntries $child }
    }
    $Entry
}

if (($root.Attributes -band $reparse) -or !(Find-SafePath 'gradlew.bat')) {
    throw 'Expected the FOOM workspace.'
}

# Keep logs, reports, player records and configs. Remove only generated chunk trees
# from worlds created in these dedicated test directories.
$testWorlds = @('build/dev-runs/game-test/world', 'build/dev-runs/profile/world')
if ($Legacy) {
    $testWorlds += 'build/game-test-run/world', 'build/crystal-ecology-0714/world',
        'build/fire-cluster-survey-0711/world', 'build/cluster-survey-consolidated-sable/world'
    $testWorlds += @(
        'baseline', 'baseline-measured', 'baseline-retry', 'config-check', 'final-a',
        'guard-final', 'guard-route', 'reference', 'release-a', 'release-b', 'sample-a', 'sample-b'
    ) | ForEach-Object { "build/wildlife-$_/world" }
    foreach ($run in 'cluster-survey', 'cluster-survey-35', 'cluster-survey-final', 'cluster-survey-stable', 'cluster-tuning') {
        foreach ($world in 'survey--82137-forward', 'survey-37121-forward', 'survey-37121-reverse', 'survey-9042026-forward') {
            $testWorlds += "build/$run/$world"
        }
    }
}

$targets = foreach ($world in $testWorlds) {
    foreach ($dimension in '', 'DIM-1/', 'DIM1/') {
        foreach ($store in 'region', 'entities', 'poi') { "$world/$dimension$store" }
    }
}

# Match archived build artifacts against the copies kept by the active checkout.
if ($Legacy) {
    foreach ($copy in 'stage-e6/checkout', 'stage-e6/verified', 'architecture-stage-c/extension', 'foom-0.5.1-source') {
        foreach ($jar in 'merged.jar', 'sources.jar', 'client-extra-aka-minecraft-resources.jar', 'plain') {
            $name = if ($jar -eq 'plain') { 'neoforge-21.1.266.jar' } else { "neoforge-21.1.266-$jar" }
            $relative = "build/$copy/build/moddev/artifacts/$name"
            $candidate = Find-SafePath $relative
            $original = Find-SafePath "build/moddev/artifacts/$name"
            if ($candidate -and $original -and $candidate.Length -eq $original.Length -and
                    (Get-FileHash -LiteralPath $candidate.FullName).Hash -eq (Get-FileHash -LiteralPath $original.FullName).Hash) {
                $targets += $relative
            }
        }
    }
    $targets += 'build/blockbench/art-stage/build/blockbench/studio-previews.json',
        'build/stage-e6/checkout/build/blockbench/art-stage/build/blockbench/studio-previews.json',
        'build/stage-e6/verified/build/blockbench/art-stage/build/blockbench/studio-previews.json'
}

$plan = foreach ($target in $targets) {
    $entry = Find-SafePath $target
    if (!$entry) { continue }
    $entries = @(Get-TreeEntries $entry)
    [pscustomobject]@{
        Target = $target
        Entries = $entries
        Bytes = ($entries | Where-Object { !$_.PSIsContainer } | Measure-Object Length -Sum).Sum
    }
}

foreach ($target in $plan) { Write-Host ('{0,16:N0}  {1}' -f $target.Bytes, $target.Target) }
$total = ($plan | Measure-Object Bytes -Sum).Sum
Write-Host ('{0:N0} bytes in {1} targets' -f $total, @($plan | Where-Object { $_ }).Count)
if (!$Apply) { Write-Host 'Preview only. Use -Apply to delete these entries.'; return }

$approved = @($plan | Where-Object {
    $PSCmdlet.ShouldProcess((Join-Path $root.FullName $_.Target), 'Delete listed temporary entries')
})
if (!$approved.Count) { return }
$manifest = [Collections.Generic.List[object]]::new()
if ($ManifestPath) {
    # Keep a log outside of the cleanup paths. CreateNew prevents replacing any existing file.
    if (![IO.Path]::IsPathRooted($ManifestPath)) { $ManifestPath = Join-Path $root.FullName $ManifestPath }
    $manifestPathFull = [IO.Path]::GetFullPath($ManifestPath)
    $diagnostics = Find-SafePath 'build/diagnostics'
    if (!$diagnostics -or !$manifestPathFull.StartsWith($diagnostics.FullName + '\', [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Place the manifest under build/diagnostics.'
    }
    $parent = [IO.Path]::GetDirectoryName($manifestPathFull).Substring($prefix.Length).Replace('\', '/')
    if (!(Find-SafePath $parent)) { throw 'Create the manifest directory first.' }
}

function Assert-NoGameProcess {
    $java = @(Get-Process java, javaw -ErrorAction SilentlyContinue)
    if (!$java.Count) { return }
    $daemons = @()
    if (Get-Command jps -ErrorAction SilentlyContinue) {
        $daemons = @(jps -l | ForEach-Object {
            if ($_ -match '^(\d+) org\.gradle\.launcher\.daemon\.bootstrap\.GradleDaemon$') { [int]$Matches[1] }
        })
    }
    if ($java | Where-Object Id -NotIn $daemons) {
        throw 'A Java process could be using a test world. Close Minecraft and wait for active builds to finish.'
    }
}

Assert-NoGameProcess
if ($ManifestPath) {
    $manifestFile = [IO.File]::Open($manifestPathFull, [IO.FileMode]::CreateNew)
    $manifestFile.Dispose()
}
try {
    foreach ($target in $approved) {
        Assert-NoGameProcess
        # Delete bottom-up without recursive removal. New or replaced linked entries are never traversed.
        foreach ($entry in $target.Entries) {
            $relative = $entry.FullName.Substring($prefix.Length).Replace('\', '/')
            $current = Find-SafePath $relative
            if (!$current) { continue }
            if ($current.PSIsContainer) {
                [IO.Directory]::Delete($current.FullName, $false)
            } else {
                $bytes = $current.Length
                [IO.File]::Delete($current.FullName)
                $manifest.Add([pscustomobject]@{ Path = $relative; Bytes = $bytes })
            }
        }
    }
} finally {
    if ($ManifestPath) { $manifest | Export-Csv -LiteralPath $manifestPathFull -NoTypeInformation }
    Write-Host ('Removed {0} files, {1:N0} bytes' -f $manifest.Count, ($manifest | Measure-Object Bytes -Sum).Sum)
}
