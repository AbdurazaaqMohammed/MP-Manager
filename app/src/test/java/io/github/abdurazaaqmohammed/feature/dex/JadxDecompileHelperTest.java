package io.github.abdurazaaqmohammed.feature.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipFile;

import modder.hub.dexeditor.smali.SharedSmaliUtils;
import modder.hub.dexeditor.utils.DexBatchExporter;

public class JadxDecompileHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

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
                (rel, code, done, total) -> paths.add(rel),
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
        }
    }
}
