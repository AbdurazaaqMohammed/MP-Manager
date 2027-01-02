package io.github.abdurazaaqmohammed.ui.dex;

import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.Test;

import java.util.Collections;
import io.github.abdu.domain.viewer.dex.DexBrowsePort.Backend;
import io.github.abdu.re.dex.MultiEngineDecompiler;
import io.github.abdu.domain.viewer.dex.DexBrowsePort;

public class MultiEngineDecompilerTest {

    private static byte[] buildMinimalDex() throws Exception {
        ImmutableClassDef cls = new ImmutableClassDef(
                "Lcom/example/Hello;",
                AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;",
                Collections.emptyList(),
                "Hello.java",
                Collections.emptySet(),
                Collections.emptyList(),
                Collections.emptyList());
        MemoryDataStore store = new MemoryDataStore();
        DexPool.writeTo(store, new ImmutableDexFile(
                Opcodes.getDefault(), Collections.singletonList(cls)));
        return store.getData();
    }

    @Test
    public void allJvmBackendsDecompileMinimalDexClass() throws Exception {
        byte[] dex = buildMinimalDex();
        for (Backend backend : new Backend[]{
                Backend.CFR,
                Backend.JD_CORE
        }) {
            String src = MultiEngineDecompiler.decompile(
                    dex, "classes.dex", "Lcom/example/Hello;", backend);
            assertTrue(backend.displayName + " output missing class Hello:\n" + src,
                    src.contains("class Hello"));
        }
    }
}
