package io.github.abdurazaaqmohammed.domain.loginjection;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.apk.LogFilterRules;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.domain.loginjection.LogInjector;

/**
 * Generates and assembles the {@code Lmpmanager/inject/AutoLog;} helper class
 * once per log-injection run when file output is enabled.
 */
final class AutoLogHelperTemplate {

    private static final int HELPER_API = 23;

    private AutoLogHelperTemplate() {
    }

    static ClassDef build(String level, boolean logToLogcat, String logPathTemplate,
                          String packageName, File workDir) throws IOException {
        String resolvedLevel = normalizeLevel(level);
        String resolvedPath = logPathTemplate == null || logPathTemplate.trim().isEmpty()
                ? LogInjector.DEFAULT_LOG_PATH : logPathTemplate.trim();
        String resolvedPkg = LogInjector.sanitizePackageName(packageName);

        String smaliSource = generateSmali(resolvedLevel, logToLogcat, resolvedPath, resolvedPkg);
        File parent = workDir != null ? workDir : Files.createTempDirectory("autolog-work").toFile();
        File helperDir = new File(parent, "autolog_helper_" + System.nanoTime());
        if (!helperDir.mkdirs() && !helperDir.isDirectory()) {
            throw new IOException("Cannot create helper build directory: " + helperDir);
        }
        try {
            File smaliFile = new File(helperDir, "AutoLog.smali");
            File dexFile = new File(helperDir, "autolog.dex");
            Files.write(smaliFile.toPath(), smaliSource.getBytes(StandardCharsets.UTF_8));

            SmaliOptions options = new SmaliOptions();
            options.apiLevel = HELPER_API;
            options.jobs = 1;
            options.outputDexFile = dexFile.getAbsolutePath();
            if (!Smali.assemble(options, Collections.singletonList(smaliFile.getAbsolutePath()))) {
                throw new IOException("Failed to assemble AutoLog helper");
            }
            DexFile loaded = DexFileFactory.loadDexFile(dexFile, Opcodes.forApi(HELPER_API));
            for (ClassDef def : loaded.getClasses()) {
                if (LogInjector.HELPER_TYPE.equals(def.getType())) {
                    return ImmutableClassDef.of(def);
                }
            }
            throw new IOException("Assembled helper dex did not contain " + LogInjector.HELPER_TYPE);
        } finally {
            FileUtils.deleteTree(helperDir, null);
            if (workDir == null) FileUtils.deleteTree(parent, null);
        }
    }

    static String generateSmali(String level, boolean logToLogcat,
                                String logPathTemplate, String packageName) {
        String resolvedLevel = normalizeLevel(level);
        String upperLevel = resolvedLevel.toUpperCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(4096);
        sb.append(".class public Lmpmanager/inject/AutoLog;\n");
        sb.append(".super Ljava/lang/Thread;\n\n");
        sb.append(".field private static volatile QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n");
        sb.append(".field private static final LOG_PATH:Ljava/lang/String; = \"")
                .append(escapeSmaliString(logPathTemplate)).append("\"\n");
        sb.append(".field private static final PKG:Ljava/lang/String; = \"")
                .append(escapeSmaliString(packageName)).append("\"\n");
        sb.append(".field private static final LEVEL:Ljava/lang/String; = \"")
                .append(upperLevel).append("\"\n\n");

        appendClinitAndEnqueue(sb);
        appendPublicHelpers(sb, resolvedLevel, logToLogcat);
        appendFileWriter(sb);
        return sb.toString();
    }

    private static void appendClinitAndEnqueue(StringBuilder sb) {
        sb.append(".method static constructor <clinit>()V\n"
                + "    .locals 2\n\n"
                + "    :try_start\n"
                + "    new-instance v0, Ljava/util/concurrent/LinkedBlockingQueue;\n"
                + "    const/16 v1, 0x1000\n"
                + "    invoke-direct {v0, v1}, Ljava/util/concurrent/LinkedBlockingQueue;-><init>(I)V\n"
                + "    sput-object v0, Lmpmanager/inject/AutoLog;->QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n\n"
                + "    new-instance v0, Lmpmanager/inject/AutoLog;\n"
                + "    invoke-direct {v0}, Lmpmanager/inject/AutoLog;-><init>()V\n\n"
                + "    const-string v1, \"MPAutoLog\"\n"
                + "    invoke-virtual {v0, v1}, Ljava/lang/Thread;->setName(Ljava/lang/String;)V\n\n"
                + "    const/4 v1, 0x1\n"
                + "    invoke-virtual {v0, v1}, Ljava/lang/Thread;->setDaemon(Z)V\n"
                + "    invoke-virtual {v0, v1}, Ljava/lang/Thread;->setPriority(I)V\n"
                + "    invoke-virtual {v0}, Ljava/lang/Thread;->start()V\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_init\n\n"
                + "    :catch_init\n"
                + "    return-void\n"
                + ".end method\n\n"
                + ".method private constructor <init>()V\n"
                + "    .locals 0\n"
                + "    invoke-direct {p0}, Ljava/lang/Thread;-><init>()V\n"
                + "    return-void\n"
                + ".end method\n\n"
                + ".method private static enqueue(Ljava/lang/String;Ljava/lang/String;)V\n"
                + "    .locals 4\n\n"
                + "    sget-object v0, Lmpmanager/inject/AutoLog;->QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n"
                + "    if-nez v0, :cond_q_ok\n"
                + "    return-void\n"
                + "    :cond_q_ok\n\n"
                + "    if-nez p0, :cond_tag_ok\n"
                + "    const-string p0, \"MP\"\n"
                + "    :cond_tag_ok\n"
                + "    if-nez p1, :cond_msg_ok\n"
                + "    const-string p1, \"\"\n"
                + "    :cond_msg_ok\n"
                + "    :try_start\n"
                + "    const/4 v1, 0x3\n"
                + "    new-array v1, v1, [Ljava/lang/Object;\n"
                + "    invoke-static {}, Ljava/lang/System;->currentTimeMillis()J\n"
                + "    move-result-wide v2\n"
                + "    invoke-static {v2, v3}, Ljava/lang/Long;->valueOf(J)Ljava/lang/Long;\n"
                + "    move-result-object v2\n"
                + "    const/4 v3, 0x0\n"
                + "    aput-object v2, v1, v3\n"
                + "    const/4 v3, 0x1\n"
                + "    aput-object p0, v1, v3\n"
                + "    const/4 v3, 0x2\n"
                + "    aput-object p1, v1, v3\n"
                + "    invoke-virtual {v0, v1}, Ljava/util/concurrent/LinkedBlockingQueue;->offer(Ljava/lang/Object;)Z\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_enq\n\n"
                + "    :catch_enq\n"
                + "    return-void\n"
                + ".end method\n\n");
    }

    private static void appendPublicHelpers(StringBuilder sb, String level, boolean logToLogcat) {
        sb.append(".method public static d(Ljava/lang/String;Ljava/lang/String;)V\n"
                + "    .locals 0\n"
                + "    invoke-static {p0, p1}, Lmpmanager/inject/AutoLog;->enqueue(Ljava/lang/String;Ljava/lang/String;)V\n");
        if (logToLogcat) {
            sb.append("    invoke-static {p0, p1}, Landroid/util/Log;->")
                    .append(level).append("(Ljava/lang/String;Ljava/lang/String;)I\n");
        }
        sb.append("    return-void\n.end method\n\n");

        appendTypedHelper(sb, "i", "I", false, level, logToLogcat);
        appendTypedHelper(sb, "j", "J", true, level, logToLogcat);
        appendTypedHelper(sb, "f", "F", false, level, logToLogcat);
        appendTypedHelper(sb, "x", "D", true, level, logToLogcat);
        appendObjectHelper(sb, level, logToLogcat);
    }

    private static void appendTypedHelper(StringBuilder sb, String name, String valueType,
                                          boolean wide, String level, boolean logToLogcat) {
        sb.append(".method public static ").append(name)
                .append("(Ljava/lang/String;Ljava/lang/String;").append(valueType).append(")V\n"
                + "    .locals 1\n"
                + "    new-instance v0, Ljava/lang/StringBuilder;\n"
                + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
                + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n");
        if (wide) {
            sb.append("    invoke-virtual {v0, p2, p3}, Ljava/lang/StringBuilder;->append(")
                    .append(valueType).append(")Ljava/lang/StringBuilder;\n");
        } else {
            sb.append("    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(")
                    .append(valueType).append(")Ljava/lang/StringBuilder;\n");
        }
        sb.append("    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v0\n"
                + "    invoke-static {p0, v0}, Lmpmanager/inject/AutoLog;->enqueue(Ljava/lang/String;Ljava/lang/String;)V\n");
        if (logToLogcat) {
            // Keep the Android Log call second-to-last (before return-void) to preserve existing test invariants.
            sb.append("    invoke-static {p0, v0}, Landroid/util/Log;->")
                    .append(level).append("(Ljava/lang/String;Ljava/lang/String;)I\n");
        }
        sb.append("    return-void\n.end method\n\n");
    }

    private static void appendObjectHelper(StringBuilder sb, String level, boolean logToLogcat) {
        sb.append(".method public static l(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)V\n"
                + "    .locals 2\n"
                + "    :try_start\n"
                + "    invoke-static {p2}, Ljava/lang/String;->valueOf(Ljava/lang/Object;)Ljava/lang/String;\n"
                + "    move-result-object v1\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_str\n"
                + "    goto :after_str\n\n"
                + "    :catch_str\n"
                + "    const-string v1, \"<error>\"\n\n"
                + "    :after_str\n"
                + "    new-instance v0, Ljava/lang/StringBuilder;\n"
                + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
                + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v0\n"
                + "    invoke-static {p0, v0}, Lmpmanager/inject/AutoLog;->enqueue(Ljava/lang/String;Ljava/lang/String;)V\n");
        if (logToLogcat) {
            // Keep the Android Log call second-to-last (before return-void) to preserve existing test invariants.
            sb.append("    invoke-static {p0, v0}, Landroid/util/Log;->")
                    .append(level).append("(Ljava/lang/String;Ljava/lang/String;)I\n");
        }
        sb.append("    return-void\n.end method\n\n");
    }

    private static void appendFileWriter(StringBuilder sb) {
        sb.append(".method private static resolveSdcard()Ljava/lang/String;\n"
                + "    .locals 2\n\n"
                + "    :try_start\n"
                + "    invoke-static {}, Landroid/os/Environment;->getExternalStorageDirectory()Ljava/io/File;\n"
                + "    move-result-object v0\n"
                + "    if-eqz v0, :cond_fallback\n"
                + "    invoke-virtual {v0}, Ljava/io/File;->getPath()Ljava/lang/String;\n"
                + "    move-result-object v1\n"
                + "    if-eqz v1, :cond_fallback\n"
                + "    invoke-virtual {v1}, Ljava/lang/String;->length()I\n"
                + "    move-result v0\n"
                + "    if-lez v0, :cond_fallback\n"
                + "    return-object v1\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_sd\n\n"
                + "    :catch_sd\n"
                + "    :cond_fallback\n"
                + "    const-string v0, \"/sdcard\"\n"
                + "    return-object v0\n"
                + ".end method\n\n"
                + ".method private static currentApp()Landroid/content/Context;\n"
                + "    .locals 4\n\n"
                + "    const/4 v0, 0x0\n"
                + "    :try_start_at\n"
                + "    const-string v1, \"android.app.ActivityThread\"\n"
                + "    invoke-static {v1}, Ljava/lang/Class;->forName(Ljava/lang/String;)Ljava/lang/Class;\n"
                + "    move-result-object v1\n"
                + "    const-string v2, \"currentApplication\"\n"
                + "    invoke-virtual {v1, v2, v0}, Ljava/lang/Class;->getMethod(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;\n"
                + "    move-result-object v1\n"
                + "    invoke-virtual {v1, v0, v0}, Ljava/lang/reflect/Method;->invoke(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;\n"
                + "    move-result-object v1\n"
                + "    instance-of v2, v1, Landroid/content/Context;\n"
                + "    if-eqz v2, :try_ag\n"
                + "    check-cast v1, Landroid/content/Context;\n"
                + "    return-object v1\n"
                + "    :try_end_at\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_at .. :try_end_at} :try_ag\n\n"
                + "    :try_ag\n"
                + "    :try_start_ag\n"
                + "    const-string v1, \"android.app.AppGlobals\"\n"
                + "    invoke-static {v1}, Ljava/lang/Class;->forName(Ljava/lang/String;)Ljava/lang/Class;\n"
                + "    move-result-object v1\n"
                + "    const-string v2, \"getInitialApplication\"\n"
                + "    invoke-virtual {v1, v2, v0}, Ljava/lang/Class;->getMethod(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;\n"
                + "    move-result-object v1\n"
                + "    invoke-virtual {v1, v0, v0}, Ljava/lang/reflect/Method;->invoke(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;\n"
                + "    move-result-object v1\n"
                + "    instance-of v2, v1, Landroid/content/Context;\n"
                + "    if-eqz v2, :ret_null\n"
                + "    check-cast v1, Landroid/content/Context;\n"
                + "    return-object v1\n"
                + "    :try_end_ag\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_ag .. :try_end_ag} :ret_null\n\n"
                + "    :ret_null\n"
                + "    return-object v0\n"
                + ".end method\n\n"
                + ".method private static tryOpen(Ljava/lang/String;)Ljava/io/FileOutputStream;\n"
                + "    .locals 4\n\n"
                + "    const/4 v0, 0x0\n"
                + "    if-nez p0, :cond_nonnull\n"
                + "    return-object v0\n"
                + "    :cond_nonnull\n"
                + "    :try_start\n"
                + "    new-instance v1, Ljava/io/File;\n"
                + "    invoke-direct {v1, p0}, Ljava/io/File;-><init>(Ljava/lang/String;)V\n"
                + "    invoke-virtual {v1}, Ljava/io/File;->getParentFile()Ljava/io/File;\n"
                + "    move-result-object v2\n"
                + "    if-eqz v2, :cond_parent_ok\n"
                + "    invoke-virtual {v2}, Ljava/io/File;->mkdirs()Z\n"
                + "    :cond_parent_ok\n"
                + "    new-instance v2, Ljava/io/FileOutputStream;\n"
                + "    const/4 v3, 0x1\n"
                + "    invoke-direct {v2, v1, v3}, Ljava/io/FileOutputStream;-><init>(Ljava/io/File;Z)V\n"
                + "    return-object v2\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_open\n\n"
                + "    :catch_open\n"
                + "    return-object v0\n"
                + ".end method\n\n"
                + ".method private static openStream()Ljava/io/FileOutputStream;\n"
                + "    .locals 7\n\n"
                + "    invoke-static {}, Lmpmanager/inject/AutoLog;->resolveSdcard()Ljava/lang/String;\n"
                + "    move-result-object v0\n\n"
                + "    new-instance v1, Ljava/text/SimpleDateFormat;\n"
                + "    const-string v2, \"yyyyMMdd_HHmmss\"\n"
                + "    sget-object v3, Ljava/util/Locale;->US:Ljava/util/Locale;\n"
                + "    invoke-direct {v1, v2, v3}, Ljava/text/SimpleDateFormat;-><init>(Ljava/lang/String;Ljava/util/Locale;)V\n\n"
                + "    new-instance v2, Ljava/util/Date;\n"
                + "    invoke-direct {v2}, Ljava/util/Date;-><init>()V\n"
                + "    invoke-virtual {v1, v2}, Ljava/text/SimpleDateFormat;->format(Ljava/util/Date;)Ljava/lang/String;\n"
                + "    move-result-object v1\n\n"
                + "    sget-object v2, Lmpmanager/inject/AutoLog;->LOG_PATH:Ljava/lang/String;\n"
                + "    const-string v3, \"[SDCARD]\"\n"
                + "    invoke-virtual {v2, v3, v0}, Ljava/lang/String;->replace(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/lang/String;\n"
                + "    move-result-object v2\n"
                + "    const-string v3, \"[PACKAGE]\"\n"
                + "    sget-object v4, Lmpmanager/inject/AutoLog;->PKG:Ljava/lang/String;\n"
                + "    invoke-virtual {v2, v3, v4}, Ljava/lang/String;->replace(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/lang/String;\n"
                + "    move-result-object v2\n"
                + "    const-string v3, \"[TIME]\"\n"
                + "    invoke-virtual {v2, v3, v1}, Ljava/lang/String;->replace(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/lang/String;\n"
                + "    move-result-object v2\n"
                + "    const/16 v3, 0x5c\n"
                + "    const/16 v5, 0x2f\n"
                + "    invoke-virtual {v2, v3, v5}, Ljava/lang/String;->replace(CC)Ljava/lang/String;\n"
                + "    move-result-object v2\n"
                + "    const-string v3, \"//\"\n"
                + "    const-string v5, \"/\"\n"
                + "    invoke-virtual {v2, v3, v5}, Ljava/lang/String;->replace(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/lang/String;\n"
                + "    move-result-object v2\n\n"
                + "    invoke-static {v2}, Lmpmanager/inject/AutoLog;->tryOpen(Ljava/lang/String;)Ljava/io/FileOutputStream;\n"
                + "    move-result-object v3\n"
                + "    if-eqz v3, :try_ctx_wait\n"
                + "    return-object v3\n\n"
                + "    :try_ctx_wait\n"
                + "    const/4 v5, 0x0\n"
                + "    const/16 v6, 0xf\n"
                + "    :ctx_loop\n"
                + "    invoke-static {}, Lmpmanager/inject/AutoLog;->currentApp()Landroid/content/Context;\n"
                + "    move-result-object v2\n"
                + "    if-nez v2, :ctx_done\n"
                + "    add-int/lit8 v5, v5, 0x1\n"
                + "    if-ge v5, v6, :ctx_done\n"
                + "    :try_start_sleep\n"
                + "    const-wide/16 v2, 0x64\n"
                + "    invoke-static {v2, v3}, Ljava/lang/Thread;->sleep(J)V\n"
                + "    :try_end_sleep\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_sleep .. :try_end_sleep} :ctx_loop\n"
                + "    goto :ctx_loop\n\n"
                + "    :ctx_done\n"
                + "    if-eqz v2, :try_legacy_ext\n\n"
                + "    :try_start_ctx_ext\n"
                + "    const-string v3, \"mp_logs\"\n"
                + "    invoke-virtual {v2, v3}, Landroid/content/Context;->getExternalFilesDir(Ljava/lang/String;)Ljava/io/File;\n"
                + "    move-result-object v3\n"
                + "    if-eqz v3, :try_ctx_int\n"
                + "    new-instance v5, Ljava/lang/StringBuilder;\n"
                + "    invoke-direct {v5}, Ljava/lang/StringBuilder;-><init>()V\n"
                + "    invoke-virtual {v5, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v6, \".log\"\n"
                + "    invoke-virtual {v5, v6}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v5}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v5\n"
                + "    new-instance v6, Ljava/io/File;\n"
                + "    invoke-direct {v6, v3, v5}, Ljava/io/File;-><init>(Ljava/io/File;Ljava/lang/String;)V\n"
                + "    invoke-virtual {v6}, Ljava/io/File;->getPath()Ljava/lang/String;\n"
                + "    move-result-object v3\n"
                + "    invoke-static {v3}, Lmpmanager/inject/AutoLog;->tryOpen(Ljava/lang/String;)Ljava/io/FileOutputStream;\n"
                + "    move-result-object v3\n"
                + "    if-eqz v3, :try_ctx_int\n"
                + "    return-object v3\n"
                + "    :try_end_ctx_ext\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_ctx_ext .. :try_end_ctx_ext} :try_ctx_int\n\n"
                + "    :try_ctx_int\n"
                + "    :try_start_ctx_int\n"
                + "    invoke-virtual {v2}, Landroid/content/Context;->getFilesDir()Ljava/io/File;\n"
                + "    move-result-object v3\n"
                + "    if-eqz v3, :try_legacy_ext\n"
                + "    new-instance v5, Ljava/lang/StringBuilder;\n"
                + "    invoke-direct {v5}, Ljava/lang/StringBuilder;-><init>()V\n"
                + "    const-string v6, \"mp_logs/\"\n"
                + "    invoke-virtual {v5, v6}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v5, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v6, \".log\"\n"
                + "    invoke-virtual {v5, v6}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v5}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v5\n"
                + "    new-instance v6, Ljava/io/File;\n"
                + "    invoke-direct {v6, v3, v5}, Ljava/io/File;-><init>(Ljava/io/File;Ljava/lang/String;)V\n"
                + "    invoke-virtual {v6}, Ljava/io/File;->getPath()Ljava/lang/String;\n"
                + "    move-result-object v3\n"
                + "    invoke-static {v3}, Lmpmanager/inject/AutoLog;->tryOpen(Ljava/lang/String;)Ljava/io/FileOutputStream;\n"
                + "    move-result-object v3\n"
                + "    if-eqz v3, :try_legacy_ext\n"
                + "    return-object v3\n"
                + "    :try_end_ctx_int\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_ctx_int .. :try_end_ctx_int} :try_legacy_ext\n\n"
                + "    :try_legacy_ext\n"
                + "    new-instance v2, Ljava/lang/StringBuilder;\n"
                + "    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V\n"
                + "    invoke-virtual {v2, v0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v3, \"/Android/data/\"\n"
                + "    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v2, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v3, \"/files/mp_logs/\"\n"
                + "    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v2, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v3, \".log\"\n"
                + "    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v2\n\n"
                + "    invoke-static {v2}, Lmpmanager/inject/AutoLog;->tryOpen(Ljava/lang/String;)Ljava/io/FileOutputStream;\n"
                + "    move-result-object v3\n"
                + "    if-eqz v3, :try_legacy_data\n"
                + "    return-object v3\n\n"
                + "    :try_legacy_data\n"
                + "    new-instance v2, Ljava/lang/StringBuilder;\n"
                + "    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V\n"
                + "    const-string v3, \"/data/data/\"\n"
                + "    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v2, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v3, \"/logs/\"\n"
                + "    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v2, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v3, \".log\"\n"
                + "    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v2\n\n"
                + "    invoke-static {v2}, Lmpmanager/inject/AutoLog;->tryOpen(Ljava/lang/String;)Ljava/io/FileOutputStream;\n"
                + "    move-result-object v3\n"
                + "    return-object v3\n"
                + ".end method\n\n"
                + ".method public run()V\n"
                + "    .locals 10\n\n"
                + "    invoke-static {}, Lmpmanager/inject/AutoLog;->openStream()Ljava/io/FileOutputStream;\n"
                + "    move-result-object v0\n"
                + "    if-nez v0, :cond_has_stream\n"
                + "    const/4 v1, 0x0\n"
                + "    sput-object v1, Lmpmanager/inject/AutoLog;->QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n"
                + "    return-void\n"
                + "    :cond_has_stream\n\n"
                + "    const/4 v1, 0x0\n"
                + "    :try_start_wrap\n"
                + "    new-instance v2, Ljava/io/BufferedOutputStream;\n"
                + "    const/16 v3, 0x2000\n"
                + "    invoke-direct {v2, v0, v3}, Ljava/io/BufferedOutputStream;-><init>(Ljava/io/OutputStream;I)V\n"
                + "    move-object v1, v2\n"
                + "    :try_end_wrap\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_wrap .. :try_end_wrap} :catch_wrap\n"
                + "    goto :after_wrap\n\n"
                + "    :catch_wrap\n"
                + "    :try_start_c0\n"
                + "    invoke-virtual {v0}, Ljava/io/FileOutputStream;->close()V\n"
                + "    :try_end_c0\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_c0 .. :try_end_c0} :catch_c0\n"
                + "    :catch_c0\n"
                + "    const/4 v2, 0x0\n"
                + "    sput-object v2, Lmpmanager/inject/AutoLog;->QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n"
                + "    return-void\n\n"
                + "    :after_wrap\n"
                + "    :try_start\n"
                + "    const-string v0, \"UTF-8\"\n"
                + "    invoke-static {v0}, Ljava/nio/charset/Charset;->forName(Ljava/lang/String;)Ljava/nio/charset/Charset;\n"
                + "    move-result-object v0\n\n"
                + "    new-instance v2, Ljava/text/SimpleDateFormat;\n"
                + "    const-string v3, \"HH:mm:ss.SSS\"\n"
                + "    sget-object v4, Ljava/util/Locale;->US:Ljava/util/Locale;\n"
                + "    invoke-direct {v2, v3, v4}, Ljava/text/SimpleDateFormat;-><init>(Ljava/lang/String;Ljava/util/Locale;)V\n\n"
                + "    new-instance v3, Ljava/util/Date;\n"
                + "    invoke-direct {v3}, Ljava/util/Date;-><init>()V\n\n"
                + "    new-instance v4, Ljava/lang/StringBuilder;\n"
                + "    const/16 v5, 0x80\n"
                + "    invoke-direct {v4, v5}, Ljava/lang/StringBuilder;-><init>(I)V\n\n"
                + "    sget-object v5, Lmpmanager/inject/AutoLog;->QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n"
                + "    if-nez v5, :loop_take\n"
                + "    goto :catch_run\n\n"
                + "    :loop_take\n"
                + "    invoke-virtual {v5}, Ljava/util/concurrent/LinkedBlockingQueue;->take()Ljava/lang/Object;\n"
                + "    move-result-object v6\n"
                + "    check-cast v6, [Ljava/lang/Object;\n\n"
                + "    const/4 v7, 0x0\n"
                + "    aget-object v7, v6, v7\n"
                + "    check-cast v7, Ljava/lang/Long;\n"
                + "    invoke-virtual {v7}, Ljava/lang/Long;->longValue()J\n"
                + "    move-result-wide v7\n"
                + "    invoke-virtual {v3, v7, v8}, Ljava/util/Date;->setTime(J)V\n"
                + "    invoke-virtual {v2, v3}, Ljava/text/SimpleDateFormat;->format(Ljava/util/Date;)Ljava/lang/String;\n"
                + "    move-result-object v7\n\n"
                + "    const/4 v8, 0x0\n"
                + "    invoke-virtual {v4, v8}, Ljava/lang/StringBuilder;->setLength(I)V\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v7, \" \"\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    sget-object v7, Lmpmanager/inject/AutoLog;->LEVEL:Ljava/lang/String;\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v7, \"/\"\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n\n"
                + "    const/4 v7, 0x1\n"
                + "    aget-object v7, v6, v7\n"
                + "    check-cast v7, Ljava/lang/String;\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v7, \": \"\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n\n"
                + "    const/4 v7, 0x2\n"
                + "    aget-object v7, v6, v7\n"
                + "    check-cast v7, Ljava/lang/String;\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
                + "    const-string v7, \"\\n\"\n"
                + "    invoke-virtual {v4, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n\n"
                + "    invoke-virtual {v4}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
                + "    move-result-object v7\n"
                + "    invoke-virtual {v7, v0}, Ljava/lang/String;->getBytes(Ljava/nio/charset/Charset;)[B\n"
                + "    move-result-object v7\n"
                + "    invoke-virtual {v1, v7}, Ljava/io/BufferedOutputStream;->write([B)V\n\n"
                + "    invoke-virtual {v5}, Ljava/util/concurrent/LinkedBlockingQueue;->isEmpty()Z\n"
                + "    move-result v7\n"
                + "    if-eqz v7, :loop_take\n"
                + "    invoke-virtual {v1}, Ljava/io/BufferedOutputStream;->flush()V\n"
                + "    goto :loop_take\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_run\n\n"
                + "    :catch_run\n"
                + "    const/4 v2, 0x0\n"
                + "    sput-object v2, Lmpmanager/inject/AutoLog;->QUEUE:Ljava/util/concurrent/LinkedBlockingQueue;\n"
                + "    if-eqz v1, :catch_c1\n"
                + "    :try_start_c1\n"
                + "    invoke-virtual {v1}, Ljava/io/BufferedOutputStream;->close()V\n"
                + "    :try_end_c1\n"
                + "    .catch Ljava/lang/Throwable; {:try_start_c1 .. :try_end_c1} :catch_c1\n"
                + "    :catch_c1\n"
                + "    return-void\n"
                + ".end method\n");
    }

    private static String normalizeLevel(String level) {
        return LogFilterRules.defaultInstance.logLevel(level);
    }

    static String escapeSmaliString(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\': out.append("\\\\"); break;
                case '"': out.append("\\\""); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20 || c > 0x7e) {
                        out.append(String.format(Locale.US, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                    break;
            }
        }
        return out.toString();
    }
}
