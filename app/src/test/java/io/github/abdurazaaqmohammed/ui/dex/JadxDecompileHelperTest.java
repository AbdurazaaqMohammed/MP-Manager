package io.github.abdurazaaqmohammed.ui.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.impl.DefaultReGateway;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter;
import io.github.abdurazaaqmohammed.re.dex.JadxDecompileHelper;

public class JadxDecompileHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Before
    public void bindGateway() {
        ReGatewayHolder.bind(new DefaultReGateway());
    }

    private static final String SMALI_ONE =
            ".class public Lcom/sample/Alpha;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public static id()I\n"
            + "    .registers 1\n"
            + "    const/4 v0, 0x1\n"
            + "    return v0\n"
            + ".end method\n";

    private static final String SMALI_TWO =
            ".class public Lcom/sample/Beta;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public static id()I\n"
            + "    .registers 1\n"
            + "    const/4 v0, 0x2\n"
            + "    return v0\n"
            + ".end method\n";

    private static final String BROKEN_SMALI =
            ".class public Lcom/sample/Broken;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public static broken()I\n"
            + "    .registers 1\n"
            + "    return v7\n"
            + ".end method\n";

    @Test
    public void sanitizeRelativeSourcePathPreventsZipSlip() throws Exception {
        assertEquals("com/sample/Alpha.java",
                JadxDecompileHelper.sanitizeRelativeSourcePath("Lcom/sample/Alpha;"));
        assertEquals("etc/passwd.java",
                JadxDecompileHelper.sanitizeRelativeSourcePath("../../etc/passwd"));
        assertEquals("foo/bar/Baz.java",
                JadxDecompileHelper.sanitizeRelativeSourcePath("foo\\..\\bar\\Baz.java"));
        assertEquals("UnknownClass.java",
                JadxDecompileHelper.sanitizeRelativeSourcePath("../.."));

        File dir = tempFolder.newFolder("export");
        File resolved = JadxDecompileHelper.resolveSafeChild(dir, "../../../evil/Escape");
        assertTrue(resolved.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator));
    }

    @Test
    public void decompileAllExportsJavaAndStopsPromptlyOnCancel() throws Exception {
        File dex = tempFolder.newFile("batch.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        pool.internClass(Smali.assemble(SMALI_ONE, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.internClass(Smali.assemble(SMALI_TWO, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.writeTo(new FileDataStore(dex));

        List<String> paths = new ArrayList<>();
        JadxDecompileHelper.BatchResult full = JadxDecompileHelper.decompileAllTo(
                Collections.singletonList(dex),
                (rel, code, done, total) -> {
                    assertFalse(code.contains("Fallback structured view"));
                    assertTrue(code.contains("return 1;") || code.contains("return 2;"));
                    paths.add(rel);
                },
                () -> false);
        assertFalse(full.cancelled);
        assertEquals(2, full.exportedCount);
        assertEquals(0, full.failedCount);
        assertTrue(paths.contains("com/sample/Alpha.java"));
        assertTrue(paths.contains("com/sample/Beta.java"));

        File partialDir = tempFolder.newFolder("partial_dir");
        File nested = new File(partialDir, "com/sample/Partial.java");
        assertTrue(nested.getParentFile().mkdirs());
        assertTrue(nested.createNewFile());
        JadxDecompileHelper.deleteRecursively(partialDir);
        assertFalse(partialDir.exists());

        AtomicInteger counter = new AtomicInteger();
        JadxDecompileHelper.BatchResult cancelled = JadxDecompileHelper.decompileAllTo(
                Collections.singletonList(dex),
                (rel, code, done, total) -> counter.incrementAndGet(),
                () -> counter.get() >= 1);
        assertTrue(cancelled.cancelled);
        assertEquals(1, counter.get());
    }

    @Test
    public void failedClassesAreCountedWithoutExportingErrorStubs() throws Exception {
        File dex = tempFolder.newFile("broken.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        // Keep a healthy class after Broken so earlier failures cannot poison it.
        pool.internClass(Smali.assemble(SMALI_ONE.replace("Alpha", "Zeta"), SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.internClass(Smali.assemble(BROKEN_SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.writeTo(new FileDataStore(dex));

        Map<String, String> exported = new LinkedHashMap<>();
        JadxDecompileHelper.BatchResult result = JadxDecompileHelper.decompileAllTo(
                Collections.singletonList(dex),
                (rel, code, done, total) -> exported.put(rel, code), () -> false);

        assertEquals(2, result.totalClasses);
        assertEquals(exported.toString(), 1, result.exportedCount);
        assertEquals(1, result.failedCount);
        assertFalse(result.cancelled);
        assertEquals(Collections.singleton("com/sample/Zeta.java"), exported.keySet());
        assertTrue(exported.get("com/sample/Zeta.java").contains("return 1;"));
    }

    @Test
    public void allFailedClassesProduceNoJavaEntries() throws Exception {
        File dex = tempFolder.newFile("all_broken.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        pool.internClass(Smali.assemble(BROKEN_SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.writeTo(new FileDataStore(dex));

        AtomicInteger exported = new AtomicInteger();
        JadxDecompileHelper.BatchResult result = JadxDecompileHelper.decompileAllTo(
                Collections.singletonList(dex),
                (rel, code, done, total) -> exported.incrementAndGet(), () -> false);

        assertEquals(1, result.totalClasses);
        assertEquals(0, result.exportedCount);
        assertEquals(1, result.failedCount);
        assertEquals(0, exported.get());
    }

    @Test
    public void consumerWriteFailuresPropagate() throws Exception {
        File dex = tempFolder.newFile("write_failure.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        pool.internClass(Smali.assemble(SMALI_ONE, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.writeTo(new FileDataStore(dex));

        IOException failure = org.junit.Assert.assertThrows(IOException.class,
                () -> JadxDecompileHelper.decompileAllTo(Collections.singletonList(dex),
                        (rel, code, done, total) -> { throw new IOException("Disk full"); }, null));
        assertEquals("Disk full", failure.getMessage());
    }

    @Test
    public void dexBatchExporterProducesValidSourcesJar() throws Exception {
        ClassDef defA = Smali.assemble(SMALI_ONE, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        ClassDef defB = Smali.assemble(SMALI_TWO, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        Map<String, ClassDef> defs = new LinkedHashMap<>();
        defs.put(defA.getType(), defA);
        defs.put(defB.getType(), defB);

        File cacheDir = tempFolder.newFolder("cache");
        File outDir = tempFolder.newFolder("out");
        File jar = DexBatchExporter.exportJar(defs, 35, cacheDir, outDir, "sample");
        assertTrue(jar.isFile());
        try (ZipFile zf = new ZipFile(jar)) {
            assertNotNull(zf.getEntry("META-INF/MANIFEST.MF"));
            assertNotNull(zf.getEntry("com/sample/Alpha.java"));
            assertNotNull(zf.getEntry("com/sample/Beta.java"));
            String alpha = new String(zf.getInputStream(zf.getEntry("com/sample/Alpha.java")).readAllBytes(),
                    StandardCharsets.UTF_8);
            String beta = new String(zf.getInputStream(zf.getEntry("com/sample/Beta.java")).readAllBytes(),
                    StandardCharsets.UTF_8);
            assertTrue(alpha.contains("return 1;"));
            assertTrue(beta.contains("return 2;"));
        }
    }

    @Test
    public void dexBatchExporterOmitsFailedClassesAndDeletesAllFailedJar() throws Exception {
        ClassDef good = Smali.assemble(SMALI_ONE, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        ClassDef broken = Smali.assemble(BROKEN_SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        Map<String, ClassDef> defs = new LinkedHashMap<>();
        defs.put(good.getType(), good);
        defs.put(broken.getType(), broken);
        File cacheDir = tempFolder.newFolder("failed_cache");
        File outDir = tempFolder.newFolder("failed_out");

        File jar = DexBatchExporter.exportJar(defs, 35, cacheDir, outDir, "partial");
        try (ZipFile zf = new ZipFile(jar)) {
            assertNotNull(zf.getEntry("com/sample/Alpha.java"));
            org.junit.Assert.assertNull(zf.getEntry("com/sample/Broken.java"));
        }

        org.junit.Assert.assertThrows(IllegalStateException.class,
                () -> DexBatchExporter.exportJar(Collections.singletonMap(broken.getType(), broken),
                        35, cacheDir, outDir, "all_failed"));
        assertFalse(new File(outDir, "all_failed-sources.jar").exists());
        assertEquals(0, cacheDir.list().length);
    }
}
