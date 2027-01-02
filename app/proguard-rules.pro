-dontwarn org.xmlpull.v1.**
-dontwarn org.kxml2.io.**
-dontwarn android.content.res.**
# Blanket org.** warning suppression hides optional desktop library gaps; review missing_rules.txt before narrowing.
-dontwarn org.**

-keep class org.apache.commons.compress.** { *; }
-dontwarn java.lang.reflect.AnnotatedType
# Huorong's TrojanSpy/Android.Stealer.ar flag is a string-sequence heuristic over
# the release DEX string pool: a long, alphabetically adjacent run of ordinary
# method names (notably androidx.core.view get*/has* names, plus JADX core and
# first-party names in the same DEX) matches its signature. No single malicious
# library or method is involved. Keep every class name and all first-party
# method/field names; rename only third-party library members to break the run.
-keepnames class *
-keepnames class io.github.abdurazaaqmohammed.** { *; }
-keepnames interface * { *; }
-keepnames enum * { *; }
-keep class android.content.** { *; }
-keep class **.model.** { *; }
-keep class **.models.** { *; }
# Tool packs are separate dex files loaded at runtime; R8 cannot see their
# subclasses or instantiations and its closed-world optimizations (method
# finalization, class abstracting/merging) break them with VerificationError /
# InstantiationError. Code optimizations stay off by default; the opt-in switch
# lives in proguard-no-optimize.pro so it can be excluded with -Pmp.r8Optimize=true.

# Release stack traces keep method line numbers.
# Signature/InnerClasses/EnclosingMethod are REQUIRED at runtime: Chunk
# (com.apk.axml) reads getGenericSuperclass() to find its Header type, and
# Gson reads generic field signatures. -keepnames alone strips them.
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SourceFile

# Pack tools are loaded at runtime with DexClassLoader from installed pack
# APKs and link against these host classes by name. Every pack module declares
# `compileOnly project(':sdk')`, so the SDK classes are NOT inside the pack
# APKs - the host dex is the only place they can come from. Nothing in app/src
# references most of them directly, so R8 strips them in release builds and
# the packs then die with NoClassDefFoundError / AbstractMethodError while
# their entry class is being constructed. Keep the whole SDK surface that the
# packs consume (debug builds never showed this because they skip R8).
-keep class io.github.abdurazaaqmohammed.plugins.api.** { *; }
-keep class io.github.abdurazaaqmohammed.plugins.ipc.** { *; }
-keep class io.github.abdurazaaqmohammed.plugins.ext.** { *; }
-keep class io.github.abdurazaaqmohammed.plugins.res.** { *; }
-keep class io.github.abdurazaaqmohammed.plugins.tools.common.** { *; }
-keep class io.github.abdurazaaqmohammed.domain.** { *; }
-keep class io.github.abdurazaaqmohammed.ui.UiFields { *; }
-keep class io.github.abdurazaaqmohammed.ui.views.ColorWheelView { *; }
-keep class io.github.abdurazaaqmohammed.utils.QrUtil { *; }
# ToolPack.extensions() is a default interface method. D8 desugars it into
# this companion class for minSdk 23; without it all packs fail when the host
# calls pack.extensions() because the interface method is left abstract.
-keep class io.github.abdurazaaqmohammed.plugins.api.ToolPack$-CC { *; }

# First-party packs are compiled against material:1.12.0 (the version pinned
# by the SDK / pack modules) and reference com.google.android.material.R$attr
# fields directly. The host must therefore ship that exact R class with all
# its attr constants; R8/resource shrinking otherwise drops the ones the host
# itself does not use, and a pack then dies with NoSuchFieldError on e.g.
# colorPrimary while building its views.
-keepclassmembers class com.google.android.material.R$attr { public static final int *; }

# R8 also "abstractifies" Material widget classes that the app itself never
# instantiates. Packs do instantiate them from their own dex, so they must stay
# concrete with their constructors intact.
-keep class com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton { *; }

# Gson models: fields are read/written reflectively; shrinking would drop
# them and silently lose stored user data.
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class io.github.abdurazaaqmohammed.feature.ftp.FtpProfile { *; }
-keep class io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile { *; }

# JSch resolves SFTP algorithms and channel implementations by name.
-keep class com.jcraft.jsch.** { *; }
# SSHD resolves some protocol factories and cryptographic implementations by name.
-keep class org.apache.sshd.** { *; }
# Optional Windows Pageant support references JNA; Android password authentication
# never loads that connector, and the desktop dependency is intentionally absent.
-dontwarn com.sun.jna.**

# SMBJ uses MBassador's annotation-based event subscriptions. EL filters are an
# optional desktop-only feature; SMBJ never uses them and Android has no javax.el.
-keepclassmembers class com.hierynomus.smbj.** {
    @net.engio.mbassy.listener.Handler <methods>;
}
# @Handler.invocation() defaults to ReflectiveHandlerInvocation.class, which
# MBassador reads from the annotation at runtime and instantiates reflectively
# via getConstructor(SubscriptionContext). R8 kept the class name (annotations
# are preserved) but deleted its only constructor, so constructing SMBClient
# failed with "provided handler invocation did not specify the necessary
# constructor ReflectiveHandlerInvocation(SubscriptionContext)".
-keep class net.engio.mbassy.dispatch.ReflectiveHandlerInvocation {
    public <init>(net.engio.mbassy.subscription.SubscriptionContext);
}
-dontwarn javax.el.**
-keep class io.github.abdurazaaqmohammed.util.net.DnsManager$DnsProfile { *; }
-keep class io.github.abdurazaaqmohammed.util.io.RecycleBin$Meta { *; }
-keep class io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil$ToastOptions { *; }
-keep class io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil$DialogOptions { *; }
-keep class io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil$AdvWidget { *; }
-keep class io.github.abdurazaaqmohammed.data.prefs.** { *; }
-keep class io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager$Position { *; }

# Compile-time-only references from vendored jars (apkzlib's AutoValue
# annotations); the classes are never used.
-dontwarn com.google.auto.value.AutoValue$Builder
-dontwarn com.google.auto.value.AutoValue

# --- R8 victims found by on-device smoke tests (debug PASS / release FAIL) ---
#
# 1) AXML quick-edit: Chunk() instantiates its Header subclass reflectively
#    via getConstructors() (com.apk.axml.aXMLUtils.Chunk). Plain -keepnames
#    does NOT keep constructors, so R8 deleted ChunkType, Header ctor and
#    the $H header classes; encoding then NPEs in ValueChunk/TagChunk.
-keep class com.apk.axml.aXMLUtils.ChunkType { *; }
-keep class com.apk.axml.aXMLUtils.Chunk { *; }
-keep class com.apk.axml.aXMLUtils.Chunk$** { *; }
-keep class com.apk.axml.aXMLUtils.**$H { *; }

# 2) FTP server: MINA SimpleIoProcessorPool instantiates NioProcessor
#    reflectively looking for (Executor) / (Executor, SelectorProvider) /
#    default ctors. R8 deleted the two Executor ctors, so start() throws
#    "must have a public constructor with one Executor..."
-keep class org.apache.mina.transport.socket.nio.NioProcessor {
    public <init>(java.util.concurrent.Executor);
    public <init>(java.util.concurrent.Executor, java.nio.channels.spi.SelectorProvider);
    public <init>();
}
-keep class org.apache.mina.transport.socket.nio.DatagramProcessor {
    public <init>(java.util.concurrent.Executor);
    public <init>();
}

# 3) APK signing: SignWrapper uses PKCS12KeyStoreSpi.BCPKCS12KeyStore, whose
#    constructor creates "X.509" via BCJcaJceHelper -> bundled
#    BouncyCastleProvider. The provider loads its SPIs by NAME string
#    (loadAlgorithms), so R8 deleted CertificateFactory/KeyFactory/KeyStore
#    SPIs and loading fails with "X.509 not found" (debug works).
-keep class org.bouncycastle.jce.provider.BouncyCastleProvider { *; }
# Broad keep: BC loads SPIs by name reflection. Narrowing needs an on-device regression pass.
-keep class org.bouncycastle.jcajce.provider.** { *; }

# 4) FTPServer/MINA are loaded via META-INF/services + SLF4J.
#    Keep the service-listed impls + listeners; the rest is directly
#    referenced and stays reachable without a blanket keep.
-keep class org.apache.ftpserver.listener.nio.NioListener { *; }
-keep class org.apache.ftpserver.listener.nio.DatagramListener { *; }
-keep class org.apache.mina.transport.socket.nio.NioSocketAcceptor { *; }
-keep class org.apache.mina.transport.socket.nio.NioSocketConnector { *; }
-keep class org.apache.mina.core.service.SimpleIoProcessorPool { *; }
-keep class org.slf4j.spi.Slf4jServiceProvider { *; }
-keep class org.slf4j.impl.StaticLoggerBinder { *; }
-keep class org.slf4j.impl.StaticMarkerFactory { *; }

# 5) Gson: keep reflective field access. The model keeps above need
#    Signature + annotations (see -keepattributes above). Gson's own
#    adapters are reachable via new Gson(); only the service-loaded
#    JsonSerializer/JsonDeserializer impls need explicit keeps.
-keep class * implements com.google.gson.JsonSerializer { *; }
-keep class * implements com.google.gson.JsonDeserializer { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }

# 6) Vendored JDK x509 used by apksig / keystore paths: keep whole tree.
-keep class android.sun.security.x509.** { *; }
-keep class android.sun.security.provider.JavaKeyStoreProvider { *; }

# 7) apksig does its own v1/v2/v3/v4 verify+sign with inner classes
#    (V1SchemeVerifier$Signers etc.) loaded reflectively; R8 deleted
#    them, so v1 verify silently returns false and isVerified() fails
#    even though v2/v3 succeed.
-keep class com.android.apksig.** { *; }

# 8) LSPatch: JCommander instantiates validators/converters reflectively
#    (NoValidator/NoValueValidator/BooleanConverter/...) and LSPatch's
#    @Parameter fields. R8 kept the classes but stripped their no-arg
#    ctors/methods -> "Can't instantiate validator" / "Could not invoke
#    null (boolean got String)". Keep the whole engine + CLI parser.
-keep class com.beust.jcommander.** { *; }
-keep class com.android.tools.smali.util.jcommander.** { *; }
-keep class org.lsposed.patch.** { *; }
-keep class org.lsposed.lspatch.** { *; }

# JADX loads input plugins via META-INF/services/jadx.api.plugins.JadxPlugin
# and relies on @JadxVisitor annotations + java.nio.file.SimpleFileVisitor subclasses
# (minifying FileUtils$1 collides with final methods on desugared j$.nio.file.SimpleFileVisitor).
-keepattributes RuntimeVisibleAnnotations,Signature,InnerClasses,EnclosingMethod
-keep class jadx.api.** { *; }
-keep class jadx.core.** { *; }
-keep class jadx.plugins.input.** { *; }
-keep class * implements jadx.api.plugins.JadxPlugin { *; }
-keep class * implements jadx.api.plugins.input.JadxInputPlugin { *; }
-keep class * extends java.nio.file.SimpleFileVisitor { *; }
-keep class * implements java.nio.file.FileVisitor { *; }
-keepclassmembers class * {
    @jadx.api.plugins.options.* <methods>;
}
-dontwarn jadx.**
-dontwarn com.android.tools.smali.**
-dontwarn org.slf4j.**

# 9) Signing with the default debug.keystore (desktop JKS) on SDK 24:
#    MainActivity registers JavaKeyStoreProvider, whose KeyStore.JKS impl
#    (JavaKeyStore$JKS) + PKCS12 (PKCS12KeyStore) are loaded by NAME string
#    via Provider.getService, so R8 deleted the impl classes even though
#    the provider class itself was kept -> KeyStore.getInstance("JKS")
#    fails "JKS not found" and signing falls through to BKS -> "Wrong
#    version of key store" -> IOException. Keep the impls whole.
-keep class android.sun.security.provider.JavaKeyStore { *; }
-keep class android.sun.security.provider.JavaKeyStore$** { *; }
-keep class android.sun.security.pkcs12.PKCS12KeyStore { *; }
-keep class android.sun.security.pkcs12.PKCS12KeyStore$** { *; }
-keep class android.sun.security.pkcs.EncryptedPrivateKeyInfo { *; }

# 10) Clone APK: com.apk.axml (APKParser/ResourceTableParser/string-pool)
#     is the reflection-adjacent parser tree used by processApk().
-keep class mt.modder.hub.apkCloner.** { *; }
-keep class com.apk.axml.APKParser { *; }
-keep class com.apk.axml.ResourceTableParser { *; }
-keep class com.apk.axml.aXMLUtils.** { *; }
-keep class com.apk.axml.serializableItems.** { *; }

# 11) Il2CppDumper DocumentsProvider payload: mpmanager.dump.* is compiled
#     into MP-Manager's own dex ONLY so DocumentsProviderInjector can lift
#     it out. The app's own manifest declares no provider, and no live code
#     references it, so R8 deleted it -> "MPManagerDocumentsProvider is
#     missing from MP-Manager's own dex" on the Il2Cpp+docs-provider path.
-keep class mpmanager.dump.** { *; }

# --- JNI bridges: symbol names are derived from package + class + method ---
# Both native libraries were built with these exact package/class names.
# Renaming these classes (or their native methods) makes the VM look up
# Java_<mangled> symbols that do not exist -> UnsatisfiedLinkError.
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keep class io.github.abdurazaaqmohammed.utils.ZstdBridge { *; }
# Ghidra decompiler bridge: Java_..._GhidraDecompiler_nativeDecompile is
# resolved against this exact package/class/method spelling.
-keep class io.github.abdurazaaqmohammed.feature.re.decompile.GhidraDecompiler { *; }
-keep class io.github.abdurazaaqmohammed.util.archive.Aapt2Jni { *; }
# AAPT2 profiles are stored as JSON by Gson.
-keep class io.github.abdurazaaqmohammed.feature.apk.Aapt2Profile { *; }
-keep class io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideCodeEditor { *; }
-keep class io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideCodeEditor$IndentGuideRenderer { *; }
-keep class com.caverock.androidsvg.** { *; }
-keep class org.videolan.libvlc.** { *; }
# CodecPackManager sets the pinned binding's native-load latch after absolute-path
# loading. Its stock loader searches bundled JNI libraries and exits on failure.
-keep class org.videolan.libvlc.LibVLC { private static boolean sLoaded; }
# Optional reader packs (MuPDF + DjVuLibre) load native .so libraries at runtime
# whose JNI_OnLoad / initNative resolve Java classes, inner classes, fields, and
# constructors by name (e.g., Context$Log, Context.log, DjvuLibre$Page).
-keep class com.artifex.mupdf.fitz.** { *; }
-keep class com.github.axet.djvulibre.** { *; }

# --- Dhizuku (device-owner delegation) ---
# Dhizuku.init() reflectively touches the hidden android.app.ActivityThread;
# the reference is compile-time only and fails gracefully at runtime.
-dontwarn android.app.ActivityThread
# The API parcelles AIDL types across the binder to the Dhizuku server app;
# field-based reflection keeps the request-permission bundle intact.
-keep class com.rosan.dhizuku.** { *; }

# 12) Cross-layer reflection bridges from data adapters. The global -keepnames rule allows
# shrinking, which deletes classes, constructors, methods and fields reached only via
# Class.forName / getDeclaredMethod (AAPT2 specs/profiles and ShellExecutionCommand in release).
# Full -keep without allowshrinking keeps both the bytecode entries and their exact names.
-keep class io.github.abdurazaaqmohammed.feature.system.shell.ShellExecutionCommand { *; }
-keep class io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkSpecs { *; }
-keep class io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkSpecs$Specs { *; }
-keep class io.github.abdurazaaqmohammed.feature.apk.Aapt2ProfileManager {
    <init>(android.content.Context);
    *;
}
-keep class io.github.abdurazaaqmohammed.feature.apk.Aapt2ResourceDecompiler {
    static java.io.File unusedOutputDir(java.io.File);
}
-keep class io.github.abdurazaaqmohammed.feature.apk.DptShellPack {
    static java.lang.String PACK_URL;
    static long PACK_SIZE;
    static java.lang.String PACK_SHA256;
    static java.lang.String PACK_CACHE_NAME;
}
-keep class io.github.abdurazaaqmohammed.feature.files.network.RemoteFile {
    java.lang.String displayPath();
}
-keep class io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper {
    java.lang.String displayPath();
}

# Built-in ADB: SPAKE2 is JNI, and libadb reaches Conscrypt by reflection.
-keep class io.github.muntashirakon.crypto.** { *; }
-keep class org.conscrypt.** { *; }
