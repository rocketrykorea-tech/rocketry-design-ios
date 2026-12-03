#requires -Version 7
# TeaVM puts every resource file (motor database, examples, texts: about 9 MB) as one object literal
# inside the small function that reads a resource. That function is called often, so Safari's
# optimizing compiler (DFG) compiles it, which takes seconds and gigabytes of memory: on an iPad the
# page is stopped while the engine starts, and the app only shows its spinner. Measured with Bun
# (JavaScriptCore) on 2026-12-03: engine start 2.6 s and 5.3 GB before, 0.4 s and 0.2 GB after.
# This moves the literal into its own function, which runs once. Nothing else changes.
param([Parameter(Mandatory)][string]$Path, [Parameter(Mandatory)][string]$Output)
$ErrorActionPreference = 'Stop'
$js = [IO.File]::ReadAllText($Path)
$found = [regex]::Matches($js, 'if\(([\w$]+)===null\)\1=\{(?=\n")')
if ($found.Count -ne 1) { throw "Expected one resource table, found $($found.Count)" }
$open = $found[0].Index + $found[0].Length - 1
$i = $open; $depth = 0
while ($true) {
    if ($i -ge $js.Length) { throw 'The resource table does not end' }
    $c = $js[$i]
    if ($c -eq '"') {
        $i = $js.IndexOfAny([char[]]'"\', $i + 1)
        while ($js[$i] -eq '\') { $i = $js.IndexOfAny([char[]]'"\', $i + 2) }
    } elseif ($c -eq '{') { $depth++ }
    elseif ($c -eq '}') { if (--$depth -eq 0) { break } }
    $i++
}
if ($js[$i + 1] -ne ';') { throw 'Unexpected text after the resource table' }
$table = $js.Substring($open, $i - $open + 1)
if ($table.Length -lt 1MB) { throw "The resource table is only $($table.Length) characters" }
$name = $found[0].Groups[1].Value
$js = $js.Substring(0, $found[0].Index) + "if($name===null)$name=rocketryEngineResources()" + $js.Substring($i + 1)
$line = $js.IndexOf("`n")
if ($js.Substring(0, $line).Trim() -ne '"use strict";') { throw 'Unexpected first line' }
$js = $js.Substring(0, $line + 1) + "function rocketryEngineResources(){return $table;}`n" + $js.Substring($line + 1)
[IO.File]::WriteAllText($Output, $js, [Text.UTF8Encoding]::new($false))
Write-Output ('PASS engine resources: {0:N1} MB moved out of the resource reader' -f ($table.Length / 1MB))
