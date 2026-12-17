# Publishes a HearthTube release on GitHub (theSiegs/HearthTube): a pre-release by default, a stable release with -Stable.
# Each has its own GitHub release and update feed (hearthtube.json):
#   pre-releases     tag "latest"  https://github.com/theSiegs/HearthTube/releases/download/latest/hearthtube.json
#   stable releases  tag "stable"  https://github.com/theSiegs/HearthTube/releases/download/stable/hearthtube.json
# TVs running HearthTube check the stable feed, and the pre-release one too with About > Include pre-releases (copies
# from before that setting check only "latest"); Hearth's updater picks by version from both. Downloader can install
# from the APK links.
#
# Versions are release dates: 2026.10.10, and a second release that day 2026.10.10.2 (versionCode yyMMddNN, 26101001
# and 26101002). smarttubetv\src\hearthtube\release_version.txt holds the last one as yyyy.MM.dd.N; this script moves it
# to today and smarttubetv\build.gradle makes versionName and versionCode from it. Release names keep the version last
# ("HearthTube 2026.10.10", "HearthTube pre-release 2026.10.10"): Hearth reads it from there when a release has no feed.
#
# Usage:  .\release.ps1 -Notes "What changed"            a pre-release
#         .\release.ps1 -Notes "What changed" -Stable    a stable release
#         .\release.ps1 -DryRun [-Stable]     build, sign and write the files, but publish nothing
#         .\release.ps1 -Notes "..." -Trailer "Assisted-by: AI"   adds a trailer to the release commit
# Needs:  GitHub CLI (winget install GitHub.cli), signed in once with: gh auth login
#         The release key and this PC's Android debug key: see Signing below.
param(
    [string]$Notes = "HearthTube update",
    [string]$Trailer = "",
    [switch]$Stable,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$repo = 'theSiegs/HearthTube'
$branch = 'master'
$tag = if ($Stable) { 'stable' } else { 'latest' }
$base = "https://github.com/$repo/releases/download/$tag"
$abis = 'armeabi-v7a', 'arm64-v8a', 'x86'
$versionFile = 'smarttubetv\src\hearthtube\release_version.txt'
$apkDir = 'smarttubetv\build\outputs\apk\hearthtube\release'
# HearthTube on phones and tablets (hearthtubemobile): built and published with the TV app, signed by Gradle with
# Hearth's key alone (it never had the debug-key era, so no lineage). It updates itself from its own feed on the same
# tag (common's PhoneUpdater): hearthtube-mobile.json, the APKs hearthtube-mobile_<abi>.apk.
$mobileApkDir = 'hearthtubemobile\build\outputs\apk\release'

# Signing. HearthTube's first releases were debug builds, signed with this PC's Android debug key (SHA-256 6748528f...).
# Releases are now release builds signed with Hearth's release key (CN=Hearth, O=theSiegs, SHA-256 243bf074...), and
# APK Signature Scheme v3 key rotation lets the copies already installed take them as updates: the lineage file below
# is the proof, signed with the debug key, that Hearth's key replaces it (made once with "apksigner rotate", the debug
# key keeping its installed-data and permission capabilities, no rollback). Android 9 and later check the v3
# signature (Hearth's key plus the lineage); older versions check v1/v2, still made with the debug key.
# EVERY FUTURE RELEASE MUST BE SIGNED THIS WAY, WITH THIS LINEAGE AND BOTH KEYS. Without it, every TV with HearthTube
# refuses the update (INSTALL_FAILED_UPDATE_INCOMPATIBLE) until HearthTube is uninstalled, losing its data. Never
# recreate or replace the lineage; keep it, the debug key and Hearth's key backed up.
# The release key's values: keystore.properties (git-ignored, in this folder) with storeFile, storePassword, keyAlias
# and keyPassword, or with one signingPropertiesFile=<path> line pointing at a file that has them (here: Hearth's
# git-ignored local.properties, so the passwords live in one place); smarttubetv\build.gradle reads them the same way.
# They're never printed: the passwords reach apksigner through environment variables only.
$lineage = 'smarttubetv\src\hearthtube\signing\hearthtube.lineage'
$debugKeystore = "$env:USERPROFILE\.android\debug.keystore"
$rotationMinSdk = 28 # Android 9, the first with v3 signatures

function Read-Properties([string]$path) {
    $props = @{}
    foreach ($line in [System.IO.File]::ReadAllLines($path)) {
        $line = $line.TrimStart()
        if ($line -eq '' -or $line.StartsWith('#') -or $line.StartsWith('!')) { continue }
        $at = $line.IndexOfAny([char[]]'=:')
        if ($at -lt 1) { continue }
        $props[$line.Substring(0, $at).Trim()] = $line.Substring($at + 1).TrimStart()
    }
    return $props
}

# A .properties value as Java (and so Gradle) reads it: \t, \n, \uXXXX, and a backslash before anything else drops
function ConvertFrom-PropertyEscapes([string]$value) {
    return [regex]::Replace($value, '\\(u[0-9a-fA-F]{4}|.)', [System.Text.RegularExpressions.MatchEvaluator] {
        param($match)
        $escaped = $match.Groups[1].Value
        if ($escaped.Length -eq 5) { return [string][char][Convert]::ToInt32($escaped.Substring(1), 16) }
        switch -CaseSensitive ($escaped) { 't' { "`t" } 'n' { "`n" } 'r' { "`r" } 'f' { "`f" } default { $escaped } }
    })
}

function Get-ReleaseKey {
    if (-not (Test-Path 'keystore.properties' -PathType Leaf)) {
        throw "No release key: create keystore.properties here (git-ignored), see Signing in release.ps1."
    }
    $props = Read-Properties (Resolve-Path 'keystore.properties')
    if ($props['signingPropertiesFile']) {
        $pointed = ConvertFrom-PropertyEscapes $props['signingPropertiesFile']
        if (-not (Test-Path $pointed -PathType Leaf)) { throw "keystore.properties: signingPropertiesFile not found." }
        $props = Read-Properties $pointed
    }
    $key = @{}
    foreach ($name in 'storeFile', 'storePassword', 'keyAlias', 'keyPassword') {
        if (-not $props[$name]) { throw "The release key's $name is missing (keystore.properties)." }
        $key[$name] = ConvertFrom-PropertyEscapes $props[$name]
    }
    # Like smarttubetv\build.gradle: relative to smarttubetv, and a Windows path with single backslashes as written
    $store = $key.storeFile
    if (-not [System.IO.Path]::IsPathRooted($store)) { $store = Join-Path "$PSScriptRoot\smarttubetv" $store }
    if (-not (Test-Path $store -PathType Leaf) -and (Test-Path $props['storeFile'] -PathType Leaf)) { $store = $props['storeFile'] }
    if (-not (Test-Path $store -PathType Leaf)) { throw "The release key's storeFile wasn't found." }
    $key.storeFile = $store
    return $key
}

# The SHA-256 digests of the certificates apksigner lists ("<label>... certificate SHA-256 digest: <hex>"), in order
function Get-CertDigests([string[]]$output, [string]$label) {
    $output | Select-String "$label.*certificate SHA-256 digest: ([0-9a-f]{64})" |
        ForEach-Object { $_.Matches[0].Groups[1].Value }
}

if (-not $DryRun) {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
        throw "GitHub CLI not found. Install it with: winget install GitHub.cli   then sign in with: gh auth login"
    }
    if (git status --porcelain) {
        throw "Commit your changes first, so the release matches what's on GitHub."
    }
    # The release is tagged on $branch but built from, and pushed with, the checked-out branch: they must be the same
    $current = git branch --show-current
    if ($current -ne $branch) {
        throw "A release is cut from $branch, but this is $current. Switch with: git switch $branch"
    }
}

$env:JAVA_HOME = "$env:USERPROFILE\dev\tools\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

# Check the keys before building: apksigner 0.9+ (build-tools 33+) for --rotation-min-sdk-version
$key = Get-ReleaseKey
if (-not (Test-Path $debugKeystore -PathType Leaf)) { throw "This PC's Android debug key wasn't found: $debugKeystore" }
if (-not (Test-Path $lineage -PathType Leaf)) { throw "The key-rotation lineage is missing: $lineage" }
$apksigner = Get-ChildItem "$env:ANDROID_HOME\build-tools\*\apksigner.bat" |
    Sort-Object { try { [version]$_.Directory.Name } catch { [version]'0.0' } } | Select-Object -Last 1
if (-not $apksigner -or [version]$apksigner.Directory.Name -lt [version]'33.0') {
    throw "apksigner from build-tools 33 or later is needed (Android SDK Manager)."
}
$apksigner = $apksigner.FullName
$lineageDigests = @(Get-CertDigests (& $apksigner lineage --in $lineage --print-certs) 'in lineage')
if ($LASTEXITCODE -ne 0 -or $lineageDigests.Count -lt 2) { throw "The key-rotation lineage can't be read: $lineage" }

# Each release must have a higher versionCode than the one before (on both channels), or TVs won't offer it: today's
# date, numbered after the last release when that was today too. A date before the last release's (a wrong clock) stops.
$last = (Get-Content $versionFile -TotalCount 1).Trim()
if ($last -notmatch '^(\d{4})\.(\d{2})\.(\d{2})\.(\d{1,2})$') { throw "$versionFile should hold yyyy.MM.dd.N, not: $last" }
$lastDay = [int]"$($Matches[1])$($Matches[2])$($Matches[3])"
$lastNumber = [int]$Matches[4]
$now = Get-Date
$today = $now.ToString('yyyy.MM.dd', [System.Globalization.CultureInfo]::InvariantCulture)
$day = [int]$now.ToString('yyyyMMdd', [System.Globalization.CultureInfo]::InvariantCulture)
if ($lastDay -gt $day) { throw "The last release ($last) is dated after today ($today). Is this PC's clock right?" }
$number = if ($lastDay -eq $day) { $lastNumber + 1 } else { 1 }
if ($number -gt 99) { throw "99 releases today already: the versionCode (yyMMddNN) has no room for more." }
$expectedName = if ($number -eq 1) { $today } else { "$today.$number" }

# The build reads the new version from the file. A dry run, and a failed build, put the last one back afterwards.
$versionPath = Join-Path $PSScriptRoot $versionFile
$lastText = [System.IO.File]::ReadAllText($versionPath)
Set-Content $versionFile "$today.$number" -Encoding ascii

# Gradle writes warnings to stderr; with output redirected by the caller (*>&1) PowerShell would turn those into errors
# and stop the script here, leaving the version file changed. So errors don't stop it while Gradle runs: its exit code
# decides.
$ErrorActionPreference = 'Continue'
& .\gradlew.bat :smarttubetv:assembleHearthtubeRelease :hearthtubemobile:assembleRelease "-PhearthtubeStable=$(if ($Stable) { 'true' } else { 'false' })"
$buildExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($DryRun -or $buildExit -ne 0) { [System.IO.File]::WriteAllText($versionPath, $lastText) }
if ($buildExit -ne 0) { exit $buildExit }

# Anything failing from here to the commit puts the last version back, so the tree stays clean for the next try
try {
# The version as built (the Android Gradle plugin's list of the APKs it made)
$built = (Get-Content "$apkDir\output-metadata.json" -Raw | ConvertFrom-Json).elements
$versionName = $built[0].versionName
$versionCode = [int]$built[0].versionCode
if ($versionName -ne $expectedName -or @($built | Where-Object { $_.versionName -ne $versionName -or $_.versionCode -ne $versionCode }).Count) {
    throw "The build made version $versionName ($versionCode), not ${expectedName}: see readHearthTubeVersion in smarttubetv\build.gradle."
}
# The SmartTube version it's built on (defaultConfig in smarttubetv\build.gradle), for the release notes
$baseName = [regex]::Match((Get-Content smarttubetv\build.gradle -Raw), 'versionName "([^"]+)"').Groups[1].Value

# Fixed file names, so the links used by Downloader and the update feed never change
$dist = Join-Path $env:TEMP "hearthtube-release-$tag"
Remove-Item $dist -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $dist | Out-Null

$env:HEARTHTUBE_DEBUG_KEY_PASS = 'android' # the Android SDK's standard debug key password
$env:HEARTHTUBE_STORE_PASS = $key.storePassword
$env:HEARTHTUBE_KEY_PASS = $key.keyPassword
try {
    foreach ($abi in $abis + 'universal') {
        $apk = Join-Path $apkDir "HearthTube_${versionName}_$abi.apk"
        if (-not (Test-Path $apk -PathType Leaf)) { throw "Not built: $apk" }
        $signed = "$dist\hearthtube_$abi.apk"

        # Oldest signer first (v2, Android 8), then Hearth's key with the lineage (v3, Android 9+)
        & $apksigner sign --in $apk --out $signed --v4-signing-enabled false `
            --ks $debugKeystore --ks-key-alias androiddebugkey `
            --ks-pass env:HEARTHTUBE_DEBUG_KEY_PASS --key-pass env:HEARTHTUBE_DEBUG_KEY_PASS `
            --next-signer --ks $key.storeFile --ks-key-alias $key.keyAlias `
            --ks-pass env:HEARTHTUBE_STORE_PASS --key-pass env:HEARTHTUBE_KEY_PASS `
            --lineage $lineage --rotation-min-sdk-version $rotationMinSdk
        if ($LASTEXITCODE -ne 0) { throw "Signing failed: $apk" }

        # The apps need Android 12+ (minSdk 31), which reads v3: Hearth's key with the whole lineage
        $verified = & $apksigner verify -v $signed
        if ($LASTEXITCODE -ne 0) { throw "Doesn't verify: $signed" }
        # No v1 (JAR) or v2: Android 12+ checks v3
        $schemes = ,'v3 scheme (APK Signature Scheme v3): true'
        foreach ($scheme in $schemes) {
            if (-not ($verified -match [regex]::Escape("Verified using $scheme"))) { throw "Not signed with ${scheme}: $signed" }
        }
        $newAndroid = @(Get-CertDigests (& $apksigner verify --print-certs --min-sdk-version $rotationMinSdk $signed) 'V3')
        $apkLineage = @(Get-CertDigests (& $apksigner lineage --in $signed --print-certs) 'in lineage')
        if ($newAndroid.Count -ne 1 -or $newAndroid[0] -ne $lineageDigests[-1] -or
                ($apkLineage -join ',') -ne ($lineageDigests -join ',')) {
            throw "Not signed with Hearth's key, the debug key and the lineage: $signed"
        }
    }
} finally {
    Remove-Item Env:HEARTHTUBE_DEBUG_KEY_PASS, Env:HEARTHTUBE_STORE_PASS, Env:HEARTHTUBE_KEY_PASS -ErrorAction SilentlyContinue
}
Write-Host "Signed with Hearth's key ($($lineageDigests[-1].Substring(0, 8))...), rotated from the debug key ($($lineageDigests[0].Substring(0, 8))...)"

# The phone and tablet app: signed by Gradle with Hearth's key; checked here that it is, and that it's this version
$mobileBuilt = (Get-Content "$mobileApkDir\output-metadata.json" -Raw | ConvertFrom-Json).elements
if (@($mobileBuilt | Where-Object { $_.versionName -ne $versionName -or $_.versionCode -ne $versionCode }).Count) {
    throw "The phone app was built as another version than $versionName ($versionCode)."
}
foreach ($abi in $abis + 'universal') {
    $apk = Join-Path $mobileApkDir "hearthtubemobile-$abi-release.apk"
    if (-not (Test-Path $apk -PathType Leaf)) { throw "Not built: $apk" }
    # apksigner names a single signer "Signer #1" or, newer ones, by scheme ("V2 Signer", "V3 Signer": the same key)
    $digests = @(Get-CertDigests (& $apksigner verify --print-certs $apk) '(?:Signer #1|V\d+ Signer)' | Select-Object -Unique)
    if ($LASTEXITCODE -ne 0 -or $digests.Count -ne 1 -or $digests[0] -ne $lineageDigests[-1]) {
        throw "The phone app isn't signed with Hearth's key: $apk"
    }
    Copy-Item $apk "$dist\hearthtube-mobile_$abi.apk"
}
$mobilePackage = [ordered]@{ downloadUrlList = @("$base/hearthtube-mobile_universal.apk") }
foreach ($abi in $abis) { $mobilePackage["downloadUrlList_$abi"] = @("$base/hearthtube-mobile_$abi.apk") }
$mobileFeed = [ordered]@{ package = $mobilePackage }
$mobileFeed[$versionName] = [ordered]@{ versionCode = $versionCode; changelog = @($Notes) }
[System.IO.File]::WriteAllText("$dist\hearthtube-mobile.json", ($mobileFeed | ConvertTo-Json -Depth 5), (New-Object System.Text.UTF8Encoding $false))

# Update feed read by the app (format: SharedModules\appupdatechecker2 AppVersionChecker), its links on this tag
$package = [ordered]@{ downloadUrlList = @("$base/hearthtube_universal.apk") }
foreach ($abi in $abis) { $package["downloadUrlList_$abi"] = @("$base/hearthtube_$abi.apk") }
$feed = [ordered]@{ package = $package }
$feed[$versionName] = [ordered]@{ versionCode = $versionCode; changelog = @($Notes) }
# No BOM: the app's JSON parser rejects it
[System.IO.File]::WriteAllText("$dist\hearthtube.json", ($feed | ConvertTo-Json -Depth 5), (New-Object System.Text.UTF8Encoding $false))

# For the commit and the release: the version last in the title (Hearth reads it from there when a release has no
# feed), the SmartTube version it's built on in the notes
$title = if ($Stable) { "HearthTube $versionName" } else { "HearthTube pre-release $versionName" }
$releaseNotes = "$Notes`n`nBased on SmartTube $baseName."

Write-Host "$title (versionCode $versionCode, tag $tag, based on SmartTube $baseName), files in $dist"

if ($DryRun) {
    Write-Host "Dry run: nothing published."
    exit 0
}
} catch {
    [System.IO.File]::WriteAllText($versionPath, $lastText)
    throw
}

# Record the version in git first, so the release points at the exact code it was built from
# git and gh print progress to stderr; a caller that redirects output (*>&1) would make PowerShell stop at the first
# line, half way through a release. Their exit codes decide instead.
$ErrorActionPreference = 'Continue'
git add $versionFile
if ($Trailer) {
    git commit -m $title -m $Trailer
} else {
    git commit -m $title
}
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
git push
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$ErrorActionPreference = 'Stop'

# Replace the previous release on this tag (tools print to stderr when there's none yet; that's fine)
$ErrorActionPreference = 'Continue'
gh release delete $tag --repo $repo --yes --cleanup-tag 2>&1 | Out-Null

# The old release is gone by now, so a dropped connection is tried again before giving up
$kind = if ($Stable) { '--latest' } else { '--prerelease' }
for ($try = 1; $try -le 3; $try++) {
    gh release create $tag (Get-ChildItem $dist).FullName --repo $repo --target $branch `
        --title $title --notes $releaseNotes $kind
    if ($LASTEXITCODE -eq 0) { break }
    if ($try -lt 3) { Write-Host "Publishing failed; trying again in 10 seconds ($try of 3)."; Start-Sleep 10 }
}
if ($LASTEXITCODE -ne 0) {
    Write-Host "Publishing failed and the old release is deleted: the update feed is empty until this is done. The files are in $dist; the version $versionName is already committed and pushed."
    exit $LASTEXITCODE
}
$ErrorActionPreference = 'Stop'

Write-Host ""
Write-Host "Published. Downloader link (any TV; most Google TV sticks are 32-bit): $base/hearthtube_universal.apk"
