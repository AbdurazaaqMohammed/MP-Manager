param(
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$GradleCache = "$env:USERPROFILE/.gradle/caches/modules-2/files-2.1",
    [string]$AndroidJar = "$env:LOCALAPPDATA/Android/Sdk/platforms/android-37.0/android.jar"
)

$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
$reportDir = Join-Path $taskRoot 'build/reports/signing-terminal'
$classesDir = Join-Path $reportDir ('classes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classesDir -Force | Out-Null
$logPath = Join-Path $reportDir 'focused-tests.log'

function Find-CachedJar([string]$coordinate, [string]$fileName) {
    $cachedJars = @(Get-ChildItem -LiteralPath (Join-Path $GradleCache $coordinate) -Recurse -File -Filter $fileName)
    if ($cachedJars.Count -eq 0) { throw "Missing cached dependency: $coordinate/$fileName" }
    return $cachedJars[0].FullName
}

if (!$JavaHome) { throw 'Pass -JavaHome or set JAVA_HOME to JDK 21 or newer.' }
$javac = Join-Path $JavaHome 'bin/javac.exe'
$java = Join-Path $JavaHome 'bin/java.exe'
$dependencies = @(
    (Find-CachedJar 'org.bouncycastle/bcprov-jdk18on/1.86' 'bcprov-jdk18on-1.86.jar'),
    (Find-CachedJar 'junit/junit/4.13.2' 'junit-4.13.2.jar'),
    (Find-CachedJar 'org.hamcrest/hamcrest-core/1.3' 'hamcrest-core-1.3.jar'),
    (Find-CachedJar 'androidx.annotation/annotation/1.3.0' 'annotation-1.3.0.jar')
)
$classpath = $dependencies -join [IO.Path]::PathSeparator
$sources = @(
    'mp-core/src/main/java/mt/signature/generate/BouncyCastleKeystoreGenerator.java',
    'mp-core/src/main/java/io/github/abdurazaaqmohammed/feature/system/shell/TerminalKeyMapper.java',
    'mp-core/src/main/java/io/github/abdurazaaqmohammed/feature/system/shell/TerminalRunState.java',
    'app/src/test/java/android/text/TextUtils.java',
    'app/src/test/java/mt/signature/generate/BouncyCastleKeystoreGeneratorTest.java',
    'app/src/test/java/io/github/abdurazaaqmohammed/feature/system/shell/TerminalKeyMapperTest.java',
    'app/src/test/java/io/github/abdurazaaqmohammed/feature/system/shell/TerminalRunStateTest.java',
    'app/src/test/java/io/github/abdurazaaqmohammed/feature/system/shell/ShellScriptOptionHelperTest.java'
) | ForEach-Object { Join-Path $taskRoot $_ }
$compileArgs = @('--release', '17', '-encoding', 'UTF-8', '-d', $classesDir,
    '-cp', ($classpath + [IO.Path]::PathSeparator + $AndroidJar),
    '-sourcepath', (Join-Path $taskRoot 'mp-core/src/main/java')) + $sources

# Record exact native argv as JSON arrays so paths containing spaces remain unambiguous.
@{ executable = $javac; arguments = $compileArgs } | ConvertTo-Json -Depth 3 | Set-Content -LiteralPath $logPath -Encoding utf8
$ErrorActionPreference = 'Continue'
$compileOutput = & $javac @compileArgs 2>&1
$compileExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
$compileOutput | ForEach-Object { $_.ToString() } | Out-File -LiteralPath $logPath -Append -Encoding utf8
"javac exit: $compileExit" | Add-Content -LiteralPath $logPath -Encoding utf8
Write-Output "javac exit: $compileExit"
if ($compileExit -ne 0) {
    $compileOutput | Select-Object -Last 35 | Write-Output
    exit $compileExit
}

$testArgs = @('-cp', ($classesDir + [IO.Path]::PathSeparator + $classpath),
    'org.junit.runner.JUnitCore',
    'mt.signature.generate.BouncyCastleKeystoreGeneratorTest',
    'io.github.abdurazaaqmohammed.feature.system.shell.TerminalKeyMapperTest',
    'io.github.abdurazaaqmohammed.feature.system.shell.TerminalRunStateTest',
    'io.github.abdurazaaqmohammed.feature.system.shell.ShellScriptOptionHelperTest')
@{ executable = $java; arguments = $testArgs } | ConvertTo-Json -Depth 3 | Add-Content -LiteralPath $logPath -Encoding utf8
$ErrorActionPreference = 'Continue'
$testOutput = & $java @testArgs 2>&1
$testExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
$testOutput | ForEach-Object { $_.ToString() } | Add-Content -LiteralPath $logPath -Encoding utf8
$testOutput | Write-Output
"JUnit exit: $testExit" | Add-Content -LiteralPath $logPath -Encoding utf8
Write-Output "JUnit exit: $testExit"
Write-Output "Log: $logPath"
exit $testExit
