#requires -Version 7
# Makes the web version of Rocketry Design (build/app): the iOS app's pages (work/ios/web + the converted engine) as a web
# page that can be installed and used offline (a PWA). It is meant for https://rocketrykorea-tech.github.io/rocketry-design/app/
# and works in any folder of a site. Run work/ios/Build-Engine-iOS.ps1 first (see work/ios/README.md).
# Publishing it is a separate step that needs permission each time.
param([string]$Android = (Join-Path $PSScriptRoot '../android'), [string]$Version = '2.4.2')
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
# Beside work/ios here; inside the iOS source (rocketry-design-ios) in the public repository.
$ios = if (Test-Path (Join-Path $here '../ios/Make-Web.ps1')) { Join-Path $here '../ios' } else { Join-Path $here '..' }
& (Join-Path $ios 'Make-Web.ps1') -Android $Android
$pages = Join-Path $ios 'app/Web'
$out = Join-Path $here 'build/app'
if (Test-Path $out) { Remove-Item -LiteralPath $out -Recurse -Force -Confirm:$false }
New-Item -ItemType Directory -Force $out | Out-Null
Copy-Item (Join-Path $pages '*') $out

# ---- Icons: rounded for browsers and desktops, the full square where the system cuts its own shape
Add-Type -AssemblyName System.Drawing
$source = [Drawing.Image]::FromFile((Resolve-Path (Join-Path $ios 'app/RocketryDesign/Assets.xcassets/AppIcon.appiconset/icon-1024.png')))
function Save-Icon([int]$size, [string]$name, [bool]$rounded) {
    $bitmap = [Drawing.Bitmap]::new($size, $size, [Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [Drawing.Graphics]::FromImage($bitmap)
    $g.SmoothingMode = 'AntiAlias'; $g.InterpolationMode = 'HighQualityBicubic'; $g.PixelOffsetMode = 'HighQuality'
    if ($rounded) {
        $d = $size * 0.4; $s = $size - 0.5
        $path = [Drawing.Drawing2D.GraphicsPath]::new()
        $path.AddArc(0, 0, $d, $d, 180, 90); $path.AddArc($s - $d, 0, $d, $d, 270, 90)
        $path.AddArc($s - $d, $s - $d, $d, $d, 0, 90); $path.AddArc(0, $s - $d, $d, $d, 90, 90); $path.CloseFigure()
        $g.SetClip($path)
    }
    $g.DrawImage($source, 0, 0, $size, $size)
    $g.Dispose()
    $bitmap.Save((Join-Path $out $name), [Drawing.Imaging.ImageFormat]::Png)
    $bitmap.Dispose()
}
Save-Icon 32 'icon-32.png' $true
Save-Icon 192 'icon-192.png' $true
Save-Icon 512 'icon-512.png' $true
Save-Icon 512 'icon-maskable-512.png' $false
Save-Icon 180 'apple-touch-icon.png' $false
$source.Dispose()

# ---- The manifest
$manifest = [ordered]@{
    name = 'Rocketry Design'
    short_name = 'Rocketry Design'
    description = 'Design model rockets and predict their flights. Based on OpenRocket.'
    id = './'
    start_url = './'
    scope = './'
    display = 'standalone'
    background_color = '#f2f4fa'
    theme_color = '#364592'
    icons = @(
        [ordered]@{ src = 'icon-192.png'; sizes = '192x192'; type = 'image/png'; purpose = 'any' },
        [ordered]@{ src = 'icon-512.png'; sizes = '512x512'; type = 'image/png'; purpose = 'any' },
        [ordered]@{ src = 'icon-maskable-512.png'; sizes = '512x512'; type = 'image/png'; purpose = 'maskable' })
    file_handlers = @([ordered]@{ action = './'; accept = [ordered]@{ 'application/octet-stream' = @('.ork') } })
}
Set-Content (Join-Path $out 'manifest.webmanifest') ($manifest | ConvertTo-Json -Depth 6) -Encoding utf8NoBOM

# ---- The page: what an installable page needs, and nothing loaded from other sites
$index = Join-Path $out 'index.html'
$html = Get-Content $index -Raw
$csp = "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data:; manifest-src 'self'; worker-src 'self'; connect-src 'self'; form-action 'none'; base-uri 'none'"
$html = [regex]::Replace($html, '<meta http-equiv="Content-Security-Policy" content="[^"]*">', "<meta http-equiv=`"Content-Security-Policy`" content=`"$csp`">")
if (!$html.Contains("manifest-src 'self'")) { throw 'The page has no Content-Security-Policy to change' }
$head = @"
<meta name="version" content="$Version">
<meta name="description" content="Design model rockets and predict their flights, in your browser. Based on OpenRocket; not an official OpenRocket app.">
<meta name="theme-color" content="#364592">
<link rel="manifest" href="manifest.webmanifest">
<link rel="icon" href="icon-32.png" sizes="32x32">
<link rel="apple-touch-icon" href="apple-touch-icon.png">
"@
$html = $html.Replace('<title>Rocketry Design</title>', "<title>Rocketry Design</title>`n$head")
# Not a phone app here: let people zoom the page.
$html = $html.Replace(', maximum-scale=1', '')
Set-Content $index $html -NoNewline -Encoding utf8NoBOM

# ---- Offline: the service worker keeps every file; a new version has a new cache name
$files = Get-ChildItem $out -File | Sort-Object Name
$hash = [Security.Cryptography.SHA256]::Create()
$all = [IO.MemoryStream]::new()
foreach ($file in $files) { $bytes = [IO.File]::ReadAllBytes($file.FullName); $all.Write($bytes, 0, $bytes.Length) }
$digest = [Convert]::ToHexString($hash.ComputeHash($all.ToArray())).Substring(0, 12).ToLower()
$list = (@('./') + ($files | ForEach-Object { $_.Name })) | ConvertTo-Json -Compress
Set-Content (Join-Path $out 'sw.js') @"
// SPDX-License-Identifier: GPL-3.0-or-later
// Generated by work/web/Make-Site.ps1. Keeps the app's files so that it opens without the internet.
'use strict';
const CACHE = 'rocketry-design-$Version-$digest';
const FILES = $list;
self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.addAll(FILES)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(names => Promise.all(names.filter(n => n.startsWith('rocketry-design-') && n !== CACHE).map(n => caches.delete(n))))
    .then(() => self.clients.claim()));
});
// The kept files first; only the app's own address. The engine never asks the internet for anything.
self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET' || new URL(request.url).origin !== location.origin) return;
  event.respondWith(caches.match(request, { ignoreSearch: true }).then(found => found || fetch(request)));
});
"@ -Encoding utf8NoBOM

$size = (Get-ChildItem $out -File | Measure-Object Length -Sum).Sum / 1MB
Write-Output ('PASS web app {0} ({1}): {2} files, {3:N1} MB in {4}' -f $Version, $digest, (Get-ChildItem $out -File).Count, $size, (Resolve-Path $out))
