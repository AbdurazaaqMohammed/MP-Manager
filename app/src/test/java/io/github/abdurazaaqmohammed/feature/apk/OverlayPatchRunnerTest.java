package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import io.github.abdu.domain.apk.OverlayOptions;
import io.github.abdu.domain.apk.OverlayProtect;
import io.github.abdu.feature.apk.OverlayPatchRunner;
import io.github.abdu.ui.main.MainActivity;

/** Bake tests SE.md card 3 cases 9-12. Mirrors OverlaySmaliAuditTest.java:650-714. */
public class OverlayPatchRunnerTest {

    private static final String SAMPLE_MISSING = ".class public Lcom/example/app/MainActivity;\n.super Landroidx/appcompat/app/AppCompatActivity;\n.source \"MainActivity.java\"\n\n.method protected onCreate(Landroid/os/Bundle;)V\n    .locals 0\n    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V\n    return-void\n.end method\n";

    private static final String SAMPLE_EXISTING = ".class public Lcom/example/app/SecondActivity;\n.super Landroid/app/Activity;\n.source \"SecondActivity.java\"\n\n.method protected onResume()V\n    .locals 0\n    invoke-super {p0}, Landroid/app/Activity;->onResume()V\n    return-void\n.end method\n";

    @Test
    public void patch_resume_unprotected_missing() throws Exception {
        android.content.Context context = null;
        Path root = Files.createTempDirectory("se3bi_m11_missing");
        File patchDir = new File(root.toFile(), "unprotected_resume");
        File smaliFile = new File(patchDir, "com/example/app/MainActivity.smali");
        smaliFile.getParentFile().mkdirs();
        Files.write(smaliFile.toPath(), SAMPLE_MISSING.getBytes(StandardCharsets.UTF_8));

        OverlayOptions.DialogOptions dialog = new OverlayOptions.DialogOptions();
        dialog.title = "Hi";
        dialog.message = "Body";
        dialog.hookMethod = "onResume";
        dialog.protectCode = false;
        List<File> patchedFiles = new ArrayList<>();

        assertTrue(OverlayPatchRunner.patchOneSmali(context, smaliFile, patchDir,
                "com.example.app.MainActivity", null, dialog, new HashMap<>(), null,
                new boolean[1], null, patchedFiles, msg -> { }));

        String patched = new String(Files.readAllBytes(smaliFile.toPath()), StandardCharsets.UTF_8);
        assertTrue(patched, patched.contains(".field private static mpResumeOnce:Z"));
        assertTrue(patched, patched.indexOf(".field private static mpResumeOnce:Z") < patched.indexOf(".method "));
        assertTrue(patched, patched.contains("invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V"));
    }

    @Test
    public void patch_resume_unprotected_existing() throws Exception {
        android.content.Context context = null;
        Path root = Files.createTempDirectory("se3bi_m11_existing");
        File patchDir = new File(root.toFile(), "unprotected_resume");
        File smaliFile = new File(patchDir, "com/example/app/SecondActivity.smali");
        smaliFile.getParentFile().mkdirs();
        Files.write(smaliFile.toPath(), SAMPLE_EXISTING.getBytes(StandardCharsets.UTF_8));

        OverlayOptions.DialogOptions dialog = new OverlayOptions.DialogOptions();
        dialog.title = "Hi";
        dialog.message = "Body";
        dialog.hookMethod = "onResume";
        dialog.protectCode = false;
        List<File> patchedFiles = new ArrayList<>();

        assertTrue(OverlayPatchRunner.patchOneSmali(context, smaliFile, patchDir,
                "com.example.app.SecondActivity", null, dialog, new HashMap<>(), null,
                new boolean[1], null, patchedFiles, msg -> { }));

        String patched = new String(Files.readAllBytes(smaliFile.toPath()), StandardCharsets.UTF_8);
        assertTrue(patched, patched.contains("onResume$mpmanager()V"));
    }

    @Test
    public void patch_protected_shared_helper() throws Exception {
        android.content.Context context = null;
        Path root = Files.createTempDirectory("se3bi_m12_protected");
        File patchDir = new File(root.toFile(), "protected_resume");
        File g1 = new File(patchDir, "com/example/app/MainActivity.smali");
        File g2 = new File(patchDir, "com/example/app/SecondActivity.smali");
        g1.getParentFile().mkdirs();
        Files.write(g1.toPath(), SAMPLE_MISSING.getBytes(StandardCharsets.UTF_8));
        Files.write(g2.toPath(), SAMPLE_EXISTING.getBytes(StandardCharsets.UTF_8));

        OverlayOptions.DialogOptions dialog = new OverlayOptions.DialogOptions();
        dialog.title = "SplashSecret";
        dialog.message = "BodySecret";
        dialog.positiveUrl = "https://secret.example/link";
        dialog.dontShowAgain = true;
        dialog.showOnce = true;
        dialog.countdown = true;
        dialog.countdownSeconds = 3;
        dialog.hookMethod = "onResume";
        dialog.protectCode = true;
        OverlayProtect.ProtectSpec ps = OverlayProtect.ProtectSpec.createStandalone();
        boolean[] emitted = new boolean[1];
        List<File> patchedFiles = new ArrayList<>();

        assertTrue(OverlayPatchRunner.patchOneSmali(context, g1, patchDir, "com.example.app.MainActivity",
                null, dialog, new HashMap<>(), ps, emitted, null, patchedFiles, msg -> { }));
        assertTrue(emitted[0]);

        File helperFile = new File(patchDir, ps.helperClassDesc.substring(1, ps.helperClassDesc.length() - 1) + ".smali");
        assertTrue(helperFile.isFile());
        String helperText = new String(Files.readAllBytes(helperFile.toPath()), StandardCharsets.UTF_8);
        assertTrue(helperText, helperText.contains(ps.decodeMethod));
        assertTrue(helperText, helperText.contains(ps.entryMethod));

        assertTrue(OverlayPatchRunner.patchOneSmali(context, g2, patchDir, "com.example.app.SecondActivity",
                null, dialog, new HashMap<>(), ps, emitted, null, patchedFiles, msg -> { }));
        int helperCount = 0;
        for (File f : patchedFiles) if (f.equals(helperFile)) helperCount++;
        assertEquals(1, helperCount);
    }

    @Test
    public void patch_already_patched_skips() throws Exception {
        android.content.Context context = null;
        String sample = SAMPLE_MISSING.replace("protected onCreate(", "protected onCreate$mpmanager(");
        Path root = Files.createTempDirectory("se3bi_m12_skips");
        File patchDir = new File(root.toFile(), "already_patched");
        File smaliFile = new File(patchDir, "com/example/app/MainActivity.smali");
        smaliFile.getParentFile().mkdirs();
        Files.write(smaliFile.toPath(), sample.getBytes(StandardCharsets.UTF_8));

        OverlayOptions.DialogOptions dialog = new OverlayOptions.DialogOptions();
        dialog.title = "Hi";
        dialog.message = "Body";
        dialog.hookMethod = "onResume";
        dialog.protectCode = false;
        List<File> patchedFiles = new ArrayList<>();

        assertFalse(OverlayPatchRunner.patchOneSmali(context, smaliFile, patchDir,
                "com.example.app.MainActivity", null, dialog, new HashMap<>(), null,
                new boolean[1], null, patchedFiles, msg -> { }));
        String after = new String(Files.readAllBytes(smaliFile.toPath()), StandardCharsets.UTF_8);
        assertEquals(sample, after);
        assertTrue(patchedFiles.isEmpty());
    }
}