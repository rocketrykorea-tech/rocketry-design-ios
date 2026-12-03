#requires -Version 7
# Puts the app's web files together in work/ios/app/Web: the screens, the converted engine, icons made
# from the Android vector icons, and the license texts. Also checks texts and company links.
# Run Build-Engine-iOS.ps1 -Main rocketry.offline.Bridge -Output engine.js first.
# -Android: the shared Android sources, as for Build-Engine-iOS.ps1.
param([string]$Android = (Join-Path $PSScriptRoot '../android'))
$ErrorActionPreference = 'Stop'
$android = $Android
$web = Join-Path $PSScriptRoot 'web'
$out = Join-Path $PSScriptRoot 'app/Web'
$engine = Join-Path $PSScriptRoot 'build/js/engine.js'
if (!(Test-Path $engine)) { throw 'The engine has not been converted' }

# ---- Texts: every tr("…", "…") must be in the table, in all languages, with the same Korean text as in the Android app.
$code = Get-Content (Join-Path $web 'app.js') -Raw
$rows = @{}
$lines = Get-Content (Join-Path $android 'l10n/texts.tsv') -Encoding utf8
$languages = @($lines[0] -split "`t")
foreach ($line in $lines | Select-Object -Skip 1) { $cells = $line -split "`t"; if ($cells[0]) { $rows[$cells[0].Trim()] = $cells } }
$java = (Get-ChildItem (Join-Path $android 'mobile'), (Join-Path $android 'src') -Filter '*.java' | ForEach-Object { Get-Content $_ -Raw }) -join "`n"
$korean = [Collections.Generic.Dictionary[string, string]]::new([StringComparer]::Ordinal)
foreach ($m in [regex]::Matches($java, '\btr\(\s*"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"')) { $korean[$m.Groups[1].Value] = $m.Groups[2].Value }
$problems = @()
$used = [regex]::Matches($code, "\btr\(\s*'((?:[^'\\]|\\.)*)',\s*'((?:[^'\\]|\\.)*)'\s*\)")
$calls = [regex]::Matches($code, '(?<!function )\btr\(').Count
if ($used.Count -ne $calls) { $problems += "$calls texts, but only $($used.Count) could be read" }
foreach ($m in $used) {
    $english = $m.Groups[1].Value
    $same = [string]::Empty
    if (!$korean.TryGetValue($english, [ref]$same)) { $problems += "Not in the Android app: $english"; continue }
    if ($same -cne $m.Groups[2].Value) { $problems += "Other Korean text: $english" }
    $cells = $rows[$english.Trim()]
    foreach ($language in 'ja', 'zh_CN', 'es', 'fr', 'de') {
        $column = [array]::IndexOf($languages, $language)
        if ($column -lt 1) { throw "No column $language" }
        if (!$cells -or $cells.Count -le $column -or !$cells[$column].Trim()) { $problems += "No ${language}: $english" }
    }
}
# ---- Company links: the same as in the Android app.
$company = Get-Content (Join-Path $android 'mobile/CompanyPage.java') -Raw
$site = [regex]::Match($company, 'String SITE = "([^"]+)"').Groups[1].Value
if (!$code.Contains("const SITE = '$site'")) { $problems += 'Other website' }
$links = [regex]::Matches($company, '(?:String |, )([A-Z_]+) = (SITE \+ )?"([^"]+)"') | Where-Object { $_.Groups[1].Value -ne 'SITE' }
# The iOS app names its own source code; everything else is the same as in the Android app.
if (!$code.Contains("SOURCE: 'https://github.com/rocketrykorea-tech/rocketry-design-ios'")) { $problems += 'The iOS source link' }
foreach ($m in $links | Where-Object { $_.Groups[1].Value -ne 'SOURCE' }) {
    $expected = "$($m.Groups[1].Value): " + $(if ($m.Groups[2].Success) { 'SITE + ' }) + "'$($m.Groups[3].Value)'"
    if (!$code.Contains($expected)) { $problems += "Other link: $expected" }
}
if ($links.Count -lt 12) { $problems += "Only $($links.Count) company links found" }
if ($problems) { throw ($problems | Select-Object -Unique | Join-String -Separator "`n") }

# ---- Icons
$culture = [cultureinfo]::InvariantCulture
$androidName = 'http://schemas.android.com/apk/res/android'
$script:gradients = 0
function Get-Attribute($node, [string]$name) { $node.GetAttribute($name, $androidName) }
function Get-Paint([string]$argb, [string]$kind, [bool]$tinted) {
    if ($argb -notmatch '^#(?:([0-9A-Fa-f]{2}))?([0-9A-Fa-f]{6})$') { throw "Unexpected colour $argb" }
    $alpha = if ($Matches[1]) { [Convert]::ToInt32($Matches[1], 16) / 255 } else { 1 }
    $color = if ($tinted -and $Matches[2] -eq '000000') { 'currentColor' } else { '#' + $Matches[2] }
    " $kind=`"$color`"" + $(if ($alpha -lt 1) { " $kind-opacity=`"$($alpha.ToString('0.###', $culture))`"" })
}
function Convert-Node($node, [bool]$tinted) {
    $text = ''
    foreach ($child in $node.ChildNodes) {
        if ($child.NodeType -ne 'Element') { continue }
        if ($child.LocalName -eq 'group') {
            $number = { param($name, $default) $v = Get-Attribute $child $name; if ($v) { $v } else { $default } }
            $text += "<g transform=`"translate($(& $number 'translateX' 0) $(& $number 'translateY' 0)) scale($(& $number 'scaleX' 1) $(& $number 'scaleY' 1))`">$(Convert-Node $child $tinted)</g>"
        } elseif ($child.LocalName -eq 'path') {
            $path = "<path d=`"$(Get-Attribute $child 'pathData')`""
            $gradient = $child.GetElementsByTagName('gradient') | Select-Object -First 1
            $before = ''
            if ($gradient) {
                if ((Get-Attribute $gradient 'type') -ne 'radial') { throw 'Unexpected gradient' }
                $id = "gradient$($script:gradients++)"
                $stops = foreach ($item in $gradient.GetElementsByTagName('item')) { "<stop offset=`"$(Get-Attribute $item 'offset')`" stop-color=`"#$((Get-Attribute $item 'color').Substring(3))`"/>" }
                $before = "<defs><radialGradient id=`"$id`" gradientUnits=`"userSpaceOnUse`" cx=`"$(Get-Attribute $gradient 'centerX')`" cy=`"$(Get-Attribute $gradient 'centerY')`" r=`"$(Get-Attribute $gradient 'gradientRadius')`">$(-join $stops)</radialGradient></defs>"
                $path += " fill=`"url(#$id)`""
            } else {
                $fill = Get-Attribute $child 'fillColor'
                $path += if ($fill) { Get-Paint $fill 'fill' $tinted } else { ' fill="none"' }
            }
            if ((Get-Attribute $child 'fillType') -eq 'evenOdd') { $path += ' fill-rule="evenodd"' }
            $stroke = Get-Attribute $child 'strokeColor'
            if ($stroke) {
                $path += (Get-Paint $stroke 'stroke' $tinted) + " stroke-width=`"$(Get-Attribute $child 'strokeWidth')`""
                foreach ($pair in @{ strokeLineCap = 'stroke-linecap'; strokeLineJoin = 'stroke-linejoin'; strokeAlpha = 'stroke-opacity' }.GetEnumerator()) {
                    $value = Get-Attribute $child $pair.Key
                    if ($value) { $path += " $($pair.Value)=`"$value`"" }
                }
            }
            $text += "$before$path/>"
        } else { throw "Unexpected <$($child.Name)>" }
    }
    $text
}
$icons = [ordered]@{}
$files = @(Get-ChildItem (Join-Path $android 'mobile/res/drawable') -Filter '*.xml') + (Get-Item (Join-Path $android 'mobile/res/drawable-night/brand_logo.xml'))
foreach ($file in $files) {
    if ($file.BaseName -like 'app_icon*') { continue }
    $xml = [xml]::new()
    $xml.Load($file.FullName)
    $root = $xml.DocumentElement
    $name = if ($file.Directory.Name -eq 'drawable-night') { 'brand_logo_dark' } else { $file.BaseName }
    $icons[$name] = [ordered]@{
        w = [double]::Parse((Get-Attribute $root 'viewportWidth'), $culture)
        h = [double]::Parse((Get-Attribute $root 'viewportHeight'), $culture)
        body = Convert-Node $root ($name -match '^(ic|part)_')
    }
}
foreach ($m in [regex]::Matches($code, "'((?:ic|logo|brand)_[a-z_]+)'")) { if (!$icons.Contains($m.Groups[1].Value)) { throw "No icon $($m.Groups[1].Value)" } }

# ---- Licenses: the GPL, the engine's libraries (as in the Android app) and the converter's runtime.
$license = foreach ($name in (Join-Path $android 'licenses/LICENSE.TXT'), (Join-Path $android 'licenses/THIRD_PARTY.TXT'), (Join-Path $PSScriptRoot 'licenses/THIRD_PARTY_IOS.TXT')) {
    if (!(Test-Path $name)) { throw "Missing license $name" }
    (Get-Content $name -Raw).Replace("`r`n", "`n")
}
$license = $license -join "`n`n`n"
foreach ($part in 'GNU GENERAL PUBLIC LICENSE', 'Apache License', 'TeaVM', 'JZlib') { if (!$license.Contains($part)) { throw "The licenses lack $part" } }

if (Test-Path $out) { Remove-Item -LiteralPath $out -Recurse -Force -Confirm:$false }
New-Item -ItemType Directory -Force $out | Out-Null
foreach ($name in 'index.html', 'style.css', 'draw.js', 'app.js') { Copy-Item (Join-Path $web $name) $out }
# Without this the engine needs gigabytes while it starts in Safari, and an iPad never gets past the spinner.
& (Join-Path $PSScriptRoot 'Split-EngineResources.ps1') -Path $engine -Output (Join-Path $out 'engine.js')
$header = "// SPDX-License-Identifier: GPL-3.0-or-later`n// Generated by Make-Web.ps1.`n"
Set-Content (Join-Path $out 'icons.js') ($header + 'const ICONS = ' + ($icons | ConvertTo-Json -Depth 4 -Compress) + ";`n") -NoNewline -Encoding utf8NoBOM
Set-Content (Join-Path $out 'licenses.js') ($header + 'const LICENSES = ' + ($license | ConvertTo-Json) + ";`n") -NoNewline -Encoding utf8NoBOM
$size = (Get-ChildItem $out | Measure-Object Length -Sum).Sum / 1MB
Write-Output ('PASS web files: {0} texts in 7 languages, {1} links, {2} icons, {3:N1} MB in {4}' -f $used.Count, $links.Count, $icons.Count, $size, $out)
