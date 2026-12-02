#requires -Version 7
# Checks the converted engine against the same classes on the PC. Run Build-Engine-iOS.ps1 first (any
# -Main), because this uses its staged JAR.
param([Parameter(Mandatory)][string]$Core, [Parameter(Mandatory)][string]$EngineJar, [Parameter(Mandatory)][string]$Jdk,
      [string]$Android = (Join-Path $PSScriptRoot '../android'))
$ErrorActionPreference = 'Stop'
$number = '-?\d\.\d+e[+-]\d+'
function Test-Close([string]$a, [string]$b, [double]$limit) {
    if (($a -replace $number, '#') -cne ($b -replace $number, '#')) { return $false }
    $x = @([regex]::Matches($a, $number).Value); $y = @([regex]::Matches($b, $number).Value)
    for ($k = 0; $k -lt $x.Count; $k++) {
        $p = [double]::Parse($x[$k], [cultureinfo]::InvariantCulture); $q = [double]::Parse($y[$k], [cultureinfo]::InvariantCulture)
        if ([Math]::Abs($p - $q) -gt $limit * [Math]::Max([Math]::Abs($p), 1e-6)) { return $false }
    }
    $true
}
$java = Join-Path $Jdk 'bin/java.exe'
$build = Join-Path $PSScriptRoot 'build'
$out = [Console]::OutputEncoding
[Console]::OutputEncoding = [Text.Encoding]::UTF8
try {
    $close = 0
    foreach ($main in 'Compare', 'FullCheck') {
        & (Join-Path $PSScriptRoot 'Build-Engine-iOS.ps1') -Core $Core -EngineJar $EngineJar -Jdk $Jdk -Android $Android -Main $main -Output "$main.js" -SkipShared 2>$null |
            Where-Object { $_ -match '^PASS conversion' }
        if ($main -eq 'Compare') {
            & $java -cp (Join-Path $build 'staged.jar') EngineCheck
            if ($LASTEXITCODE) { throw 'The replacements differ from the JDK' }
        }
        $pattern = '^(FORMAT|UUID|COLLATOR|CMD|FLIGHT|COMPARE|SELFTEST|FULLCHECK)'
        $pc = @(& $java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp (Join-Path $build 'staged.jar') $main 2>$null | Where-Object { $_ -match $pattern })
        $raw = (& (Join-Path $PSScriptRoot 'Run-Js.ps1') -Script (Join-Path $build "js/$main.js") -Seconds 400) -split "`r?`n"
        $js = @($raw | Where-Object { $_ -match $pattern })
        Set-Content (Join-Path $build "$main-pc.txt") $pc
        Set-Content (Join-Path $build "$main-js.txt") $raw
        if (!$pc -or $pc[-1] -notmatch '^(COMPARE DONE|FULLCHECK PASS)') { throw "$main did not finish on the PC" }
        # These three examples fly close to their stability limit: on the PC, moving the launch site by
        # nanometres already changes their flight summary by 8, 0.7 and 0.05 % (probe/Sensitivity.java).
        # The likely cause is the last digit of sin, pow and the like in JavaScript, so only these may differ,
        # by 0.05 % at most. All other lines must be equal (numbers: seven digits).
        for ($i = 0; $i -lt [Math]::Min($pc.Count, $js.Count); $i++) {
            if ($pc[$i] -cne $js[$i] -and $pc[$i] -match '^FLIGHT (tubefin|winglets|wide) ' -and (Test-Close $pc[$i] $js[$i] 5e-4)) { $js[$i] = $pc[$i]; $close++ }
        }
        $different = @(for ($i = 0; $i -lt [Math]::Max($pc.Count, $js.Count); $i++) { if ($pc[$i] -cne $js[$i]) { "PC: $($pc[$i])`nJS: $($js[$i])" } })
        if ($different) { throw "$main differs in $($different.Count) of $($pc.Count) lines:`n$($different | Select-Object -First 12 | Join-String -Separator "`n")" }
        Write-Output "PASS ${main}: $($pc.Count) lines match ($close within 0.05 %, see above; the rest are equal)"
        $close = 0
    }
} finally { [Console]::OutputEncoding = $out }
