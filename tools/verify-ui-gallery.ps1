param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][string]$EvidenceDirectory,
    [string[]]$Classes = @('ComponentGalleryLegacyInstrumentedTest'),
    [switch]$Build
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$package = 'io.github.abdurazaaqmohammed.MPManager.editorregression'
if ((Test-Path $EvidenceDirectory) -and (Get-ChildItem -Force $EvidenceDirectory | Select-Object -First 1)) {
    throw 'Use a new or empty evidence directory so old captures cannot be mistaken for this run'
}
New-Item -ItemType Directory -Force $EvidenceDirectory | Out-Null
$evidence = (Resolve-Path $EvidenceDirectory).Path
Push-Location $repo
try {
    if ($Build) {
        $ErrorActionPreference = 'Continue'
        try {
            & .\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain *> (Join-Path $evidence 'build.log')
            $buildExit = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = 'Stop'
        }
        if ($buildExit -ne 0) { throw 'Gallery APK build failed; see build.log' }
    }
    $boot = & $adb -s $Serial shell getprop sys.boot_completed
    if ($LASTEXITCODE -ne 0 -or "$boot".Trim() -ne '1') { throw "$Serial has not completed boot" }
    $selected = ($Classes | ForEach-Object {
        if ($_ -notmatch '^\w+(#\w+)?$') { throw "Expected a component test class or Class#method: $_" }
        "io.github.abdurazaaqmohammed.ui.common.components.$_"
    }) -join ','
    @(
        "Commit: $(git rev-parse HEAD)"
        "Serial: $Serial"
        "API: $(& $adb -s $Serial shell getprop ro.build.version.sdk)"
        "Classes: $selected"
        "Command: adb -s $Serial shell am instrument -w -e class $selected $package.test/androidx.test.runner.AndroidJUnitRunner"
    ) | Set-Content (Join-Path $evidence 'run.txt')
    foreach ($apk in @('app/build/outputs/apk/lite/debug/app-lite-debug.apk',
                       'app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk')) {
        $aapt = Get-ChildItem (Join-Path $sdk 'build-tools') -Recurse -Filter aapt.exe |
                Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
        if (!$aapt) { throw 'Android build-tools aapt.exe is required to verify APK isolation' }
        $expectedPackage = if ($apk -match 'androidTest') { "$package.test" } else { $package }
        $badging = & $aapt dump badging $apk
        if ($LASTEXITCODE -ne 0 -or ($badging -join "`n") -notmatch
                ("package: name='" + [regex]::Escape($expectedPackage) + "'")) {
            throw "Refusing to install APK outside the isolated regression package: $apk"
        }
        "$apk SHA256: $((Get-FileHash $apk -Algorithm SHA256).Hash)" |
                Add-Content (Join-Path $evidence 'run.txt')
        & $adb -s $Serial install -r $apk
        if ($LASTEXITCODE -ne 0) { throw "Installation failed: $apk" }
    }
    # Clear known gallery outputs; preserve unrelated suites' external files.
    $captureFolders = @('gallery_legacy', 'gallery_matrix', 'gallery_feedback', 'popup_review',
                         'form_reference', 'list_reference')
    foreach ($folder in $captureFolders) {
        & $adb -s $Serial shell rm -rf "/sdcard/Android/data/$package/files/$folder"
        if ($LASTEXITCODE -ne 0) { throw "Could not clear previous captures: $folder" }
    }
    & $adb -s $Serial shell "rm -f /sdcard/Android/data/$package/files/component_gallery_*.png"
    if ($LASTEXITCODE -ne 0) { throw 'Could not clear previous core gallery captures' }
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $adb -s $Serial shell am instrument -w -e class $selected "$package.test/androidx.test.runner.AndroidJUnitRunner" 2>&1
        $runnerExit = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = 'Stop'
    }
    $output | Set-Content (Join-Path $evidence 'instrumentation.log')
    $output | Write-Output
    # Pull may include unrelated historical files. Only the manifest's known,
    # cleared gallery paths are fresh capture evidence for this invocation.
    $manifest = @(foreach ($folder in $captureFolders) {
        & $adb -s $Serial shell "if [ -d /sdcard/Android/data/$package/files/$folder ]; then find /sdcard/Android/data/$package/files/$folder -type f; fi"
        if ($LASTEXITCODE -ne 0) { throw "Could not inventory captures: $folder" }
    })
    $manifest += @(& $adb -s $Serial shell "find /sdcard/Android/data/$package/files -maxdepth 1 -name 'component_gallery_*.png'")
    if ($LASTEXITCODE -ne 0) { throw 'Could not inventory core gallery captures' }
    @($manifest) | Set-Content (Join-Path $evidence 'capture-manifest.txt')
    # adb prints successful pull progress on stderr. Windows PowerShell 5 must
    # not turn that progress into a terminating NativeCommandError.
    $ErrorActionPreference = 'Continue'
    try {
        $pullOutput = & $adb -s $Serial pull "/sdcard/Android/data/$package/files" (Join-Path $evidence 'screens') 2>&1
        $pullExit = $LASTEXITCODE
        $pullOutput | Set-Content (Join-Path $evidence 'pull.log')
    } finally {
        $ErrorActionPreference = 'Stop'
    }
    if ($pullExit -ne 0) { throw 'Evidence pull failed; see pull.log' }
    # adb can return zero even when AndroidJUnitRunner fails.
    if ($runnerExit -ne 0 -or ($output -join "`n") -notmatch 'OK \([1-9]\d* tests?\)' -or
            ($output -join "`n") -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed') {
        throw "Gallery instrumentation failed; adb exit $runnerExit; see instrumentation.log"
    }
    'Runner and evidence pull exit 0' | Add-Content (Join-Path $evidence 'run.txt')
} finally {
    Pop-Location
}
