param(
    [string]$Cache = "$env:USERPROFILE/.gradle/caches/modules-2/files-2.1",
    [string]$Output = "$env:LOCALAPPDATA/Temp/opencode/mp-storage-host",
    [string[]]$TestClasses = @(
        'io.github.abdurazaaqmohammed.feature.files.network.s3.S3SignerTest',
        'io.github.abdurazaaqmohammed.feature.files.network.s3.S3RemoteClientTest',
        'io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocolRegistryTest',
        'io.github.abdurazaaqmohammed.util.archive.ArchiveEntryCreationTest'
    )
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$Output = Join-Path $Output ('run-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $Output | Out-Null
function CachedJar([string]$module, [string]$version, [string]$name) {
    $files = @(Get-ChildItem -LiteralPath (Join-Path $Cache "$module/$version") -Recurse -File -Filter $name)
    if ($files.Count -ne 1) { throw "Expected one cached $module $version $name, found $($files.Count)" }
    return $files[0].FullName
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$okhttp = Join-Path $Output 'okhttp-5.5.0.jar'
$aar = @(Get-ChildItem -LiteralPath (Join-Path $Cache 'com.squareup.okhttp3/okhttp-android/5.5.0') -Recurse -File -Filter '*.aar')
if ($aar.Count -ne 1) { throw 'Expected cached OkHttp Android 5.5.0 AAR' }
$zip = [IO.Compression.ZipFile]::OpenRead($aar[0].FullName)
try {
    [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'), $okhttp, $true)
} finally { $zip.Dispose() }
$classpath = @(
    $okhttp
    (CachedJar 'com.squareup.okio/okio-jvm' '3.18.1' 'okio-jvm-3.18.1.jar')
    (CachedJar 'com.squareup.okhttp3/mockwebserver' '5.5.0' 'mockwebserver-5.5.0.jar')
    (CachedJar 'com.squareup.okhttp3/mockwebserver3' '5.5.0' 'mockwebserver3-5.5.0.jar')
    (CachedJar 'org.jetbrains.kotlin/kotlin-stdlib' '2.5.0' 'kotlin-stdlib-2.5.0.jar')
    (CachedJar 'junit/junit' '4.13.2' 'junit-4.13.2.jar')
    (CachedJar 'org.hamcrest/hamcrest-core' '1.3' 'hamcrest-core-1.3.jar')
    (CachedJar 'net.lingala.zip4j/zip4j' '2.11.6' 'zip4j-2.11.6.jar')
    (CachedJar 'com.hierynomus/smbj' '0.14.0' 'smbj-0.14.0.jar')
    (CachedJar 'com.hierynomus/asn-one' '0.6.0' 'asn-one-0.6.0.jar')
    (CachedJar 'com.github.mwiede/jsch' '2.28.8' 'jsch-2.28.8.jar')
    (CachedJar 'org.slf4j/slf4j-api' '2.0.17' 'slf4j-api-2.0.17.jar')
) -join [IO.Path]::PathSeparator
$mpCore = Join-Path $repo 'mp-core/src/main/java/io/github/abdurazaaqmohammed'
$mpData = Join-Path $repo 'mp-data/src/main/java/io/github/abdurazaaqmohammed'
$mpUi = Join-Path $repo 'mp-ui/src/main/java/io/github/abdurazaaqmohammed'
$tests = Join-Path $repo 'app/src/test/java/io/github/abdurazaaqmohammed'
$sources = @(
    "$repo/app/src/test/java/android/util/Log.java"
    "$mpCore/domain/network/common/RemoteClient.java"
    "$mpCore/domain/network/common/RemoteSpace.java"
    "$mpCore/domain/network/common/RemoteEntry.java"
    "$mpCore/domain/network/common/RemotePath.java"
    "$mpCore/feature/files/network/NetworkProtocol.java"
    "$mpCore/feature/files/network/NetworkProfile.java"
    "$mpCore/feature/files/network/NetworkProtocolRegistry.java"
    "$mpCore/feature/files/network/WebDavNetworkProtocol.java"
    "$mpData/data/network/webdav/WebDavClient.java"
    "$mpCore/feature/files/network/SmbNetworkProtocol.java"
    "$mpCore/feature/files/network/SmbClient.java"
    "$mpCore/feature/files/network/TimedSocketFactory.java"
    "$mpCore/feature/files/network/AnonymousNtlmAuthenticator.java"
    "$mpCore/feature/files/network/SftpNetworkProtocol.java"
    "$mpData/data/network/sftp/SftpClient.java"
    "$mpCore/feature/files/network/s3/S3NetworkProtocol.java"
    "$mpData/data/network/s3/S3Signer.java"
    "$mpData/data/network/s3/S3RemoteClient.java"
    "$mpCore/util/archive/ArchiveEntryCreation.java"
    "$mpCore/util/io/TransferControl.java"
    "$mpCore/util/io/TransferCancelledException.java"
    "$tests/feature/files/network/NetworkProtocolRegistryTest.java"
    "$tests/feature/files/network/s3/S3SignerTest.java"
    "$tests/feature/files/network/s3/S3RemoteClientTest.java"
    "$tests/util/archive/ArchiveEntryCreationTest.java"
)
# The Android OkHttp artifact explicitly selects its JVM fallback at SDK_INT=0.
# The app's regular unit-test Build stub is 35 for APK tests, so this isolated
# harness uses its own stub; production/test source is never rewritten.
$buildStub = Join-Path $Output 'Build.java'
[IO.File]::WriteAllText($buildStub, 'package android.os; public final class Build { public static final class VERSION { public static final int SDK_INT = 0; } }')
$sources += $buildStub
# Only Android's generated resource integer constants are stubbed. Registry,
# protocol descriptors, profile dispatch, and all client source compile as-is.
$resourceNames = @($sources | ForEach-Object {
    [regex]::Matches([IO.File]::ReadAllText($_), 'R\.string\.(\w+)') | ForEach-Object { $_.Groups[1].Value }
} | Sort-Object -Unique)
$resourceStub = Join-Path $Output 'R.java'
$resourceFields = for ($i = 0; $i -lt $resourceNames.Count; $i++) {
    "public static final int $($resourceNames[$i]) = $($i + 1);"
}
[IO.File]::WriteAllText($resourceStub, ('package io.github.abdurazaaqmohammed.MPManager; public final class R { public static final class string { ' + ($resourceFields -join ' ') + ' } }'))
$sources += $resourceStub
& javac --release 17 -encoding UTF-8 -cp $classpath -d $Output @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed: $LASTEXITCODE" }
& java "-Djava.io.tmpdir=$Output" -cp "$Output$([IO.Path]::PathSeparator)$classpath" org.junit.runner.JUnitCore @TestClasses
if ($LASTEXITCODE -ne 0) { throw "JUnit failed: $LASTEXITCODE" }
# Parse Android integration sources without resolving framework types. The
# parent owns Android compilation/runtime; this catches syntax damage locally.
$parser = Join-Path $Output 'StorageSourceParser.java'
[IO.File]::WriteAllText($parser, @'
import com.sun.source.util.JavacTask;
import javax.tools.*;
import java.util.*;
public class StorageSourceParser {
    public static void main(String[] paths) throws Exception {
        DiagnosticCollector<JavaFileObject> errors = new DiagnosticCollector<>();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(errors, null, null)) {
            JavacTask task = (JavacTask) compiler.getTask(null, files, errors,
                List.of("--release", "17", "-proc:none"), null, files.getJavaFileObjects(paths));
            task.parse();
            for (Diagnostic<?> diagnostic : errors.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) throw new AssertionError(diagnostic);
            }
            System.out.println("Android integration syntax OK (" + paths.length + " files; type/runtime validation deferred)");
        }
    }
}
'@)
& java $parser `
    "$mpUi/ui/apk/ApkResultHandler.java" `
    "$mpUi/ui/main/FileOperationsHelper.java" `
    "$mpUi/ui/main/MainActivity.java" `
    "$mpUi/ui/network/NetworkConnectionsDialog.java" `
    "$repo/app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/main/ArchiveEntryCreationInstrumentedTest.java"
if ($LASTEXITCODE -ne 0) { throw "Android source parse failed: $LASTEXITCODE" }
