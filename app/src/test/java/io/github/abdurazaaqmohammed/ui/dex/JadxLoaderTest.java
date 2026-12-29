package io.github.abdurazaaqmohammed.ui.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Collections;

import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import jadx.core.dex.attributes.AFlag;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.re.dex.JadxLoader;

public class JadxLoaderTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void selectsExactInnerClassEvenWhenJadxWouldReturnParent() throws Exception {
        File dex = tempFolder.newFile("inners.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        for (String name : new String[]{"com/example/Outer", "com/example/Outer$Inner",
                "com/example/Outer$Inner$Nested", "other/com/example/Outer$Inner"}) {
            pool.internClass(Smali.assemble(".class public L" + name + ";\n"
                    + ".super Ljava/lang/Object;\n", SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        }
        pool.writeTo(new FileDataStore(dex));

        try (JadxDecompiler decompiler = JadxLoader.openDecompiler(Collections.singletonList(dex))) {
            JavaClass inner = JadxLoader.findClass(decompiler, "Lcom/example/Outer$Inner;");
            assertNotNull(inner);
            assertEquals("com.example.Outer$Inner", inner.getRawName());
            inner.getClassNode().add(AFlag.DONT_GENERATE);
            assertEquals("com.example.Outer$Inner",
                    JadxLoader.findClass(decompiler, "com.example.Outer$Inner").getRawName());
            assertEquals("com.example.Outer$Inner$Nested",
                    JadxLoader.findClass(decompiler, "Lcom/example/Outer$Inner$Nested;").getRawName());
            assertEquals("com.example.Outer", JadxLoader.findClass(decompiler, "com.example.Outer").getRawName());
            assertNull(JadxLoader.findClass(decompiler, "com.example.Outer$Missing"));
            assertNull(JadxLoader.findClass(decompiler, "Outer$Inner"));
            assertNull(JadxLoader.findClass(decompiler, "example.Outer$Inner"));
        }
    }
}
