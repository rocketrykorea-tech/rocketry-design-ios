#requires -Version 7
# Runs a converted script in headless Edge (a temporary profile, no network) and prints its console output.
param([Parameter(Mandatory)][string]$Script, [int]$Seconds = 120)
$ErrorActionPreference = 'Stop'
$edge = @("${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe", "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe") |
    Where-Object { Test-Path $_ } | Select-Object -First 1
if (!$edge) { throw 'Edge was not found' }
$file = Get-Item -LiteralPath $Script
$work = Join-Path ([IO.Path]::GetTempPath()) "rocketry-js-$([Guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force $work | Out-Null
try {
    Copy-Item -LiteralPath $file.FullName (Join-Path $work 'script.js')
    @'
<!doctype html><meta charset="utf-8"><pre id="out"></pre><script>
Error.stackTraceLimit = 60;
const out = document.getElementById('out');
const add = (...a) => { out.textContent += a.map(String).join(' ') + '\n'; };
console.log = add; console.info = add; console.warn = add; console.error = add;
addEventListener('error', e => add('JS ERROR', e.message, e.error && e.error.stack));
addEventListener('unhandledrejection', e => add('JS REJECTED', e.reason && e.reason.stack || e.reason));
</script><script src="script.js"></script><script>
try { main([], e => add(e ? 'MAIN FAILED ' + e.message + '\n' + (e.stack || e) : 'MAIN RETURNED')); } catch (e) { add('MAIN THREW', e.stack || e); }
</script>
'@ | Set-Content (Join-Path $work 'index.html') -Encoding utf8NoBOM
    $url = ([Uri](Join-Path $work 'index.html')).AbsoluteUri
    $result = Join-Path $work 'dom.txt'
    $process = Start-Process $edge -PassThru -WindowStyle Hidden -RedirectStandardOutput $result -RedirectStandardError (Join-Path $work 'err.txt') -ArgumentList @(
        '--headless=new', '--disable-gpu', '--no-first-run', '--disable-extensions', '--disable-background-networking',
        '--host-resolver-rules="MAP * ~NOTFOUND"', "--user-data-dir=`"$work\profile`"", "--timeout=$($Seconds * 1000)", "--virtual-time-budget=$($Seconds * 1000)", '--dump-dom', "`"$url`"")
    if (!$process.WaitForExit(($Seconds + 30) * 1000)) { $process.Kill($true); throw 'Edge did not finish' }
    $dom = Get-Content -LiteralPath $result -Raw -Encoding utf8
    if ($dom -match '(?s)<pre id="out">(.*?)</pre>') { [Net.WebUtility]::HtmlDecode($Matches[1]).TrimEnd() } else { throw "No output: $dom" }
} finally {
    Start-Sleep -Milliseconds 500
    Remove-Item -LiteralPath $work -Recurse -Force -Confirm:$false -ErrorAction SilentlyContinue
}
