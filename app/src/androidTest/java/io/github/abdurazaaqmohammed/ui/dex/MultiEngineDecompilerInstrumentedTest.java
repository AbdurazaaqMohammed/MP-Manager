package io.github.abdurazaaqmohammed.ui.dex;

import static org.junit.Assert.assertTrue;

import androidx.test.filters.SdkSuppress;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.Test;

import java.util.Collections;
import io.github.abdurazaaqmohammed.re.dex.MultiEngineDecompiler;

/**
 * On-device gate for the non-JADX decompiler backends shipped in the
 * APK. The JVM unit test cannot prove runtime viability: JD-Core is
 * Java 17 bytecode and CFR runs through its own class parser, all of
 * which must execute on ART, not only on a desktop JVM. Procyon and
 * Vineflower are deliberately absent: procyon-core uses
 * {@code MethodHandle.invokeExact} (Android API 26+, below minSdk 23,
 * so it cannot be dexed), and Vineflower probes for a JDK runtime
 * image and loads its own class bytes through
 * {@code getResourceAsStream}, neither of which exists on Android.
 * dex2jar must also use its directory output mode on-device: the jar
 * file mode needs a JDK ZipFS provider, which Android does not ship.
 */
@SdkSuppress(minSdkVersion = 29)
public class MultiEngineDecompilerInstrumentedTest {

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
    public void allJvmBackendsDecompileMinimalDexClassOnDevice() throws Exception {
        byte[] dex = buildMinimalDex();
        for (MultiEngineDecompiler.Backend backend : new MultiEngineDecompiler.Backend[]{
                MultiEngineDecompiler.Backend.CFR,
                MultiEngineDecompiler.Backend.JD_CORE
        }) {
            String src = MultiEngineDecompiler.decompile(
                    dex, "classes.dex", "Lcom/example/Hello;", backend);
            assertTrue(backend.displayName + " output missing class Hello:\n" + src,
                    src.contains("class Hello"));
        }
    }
}
