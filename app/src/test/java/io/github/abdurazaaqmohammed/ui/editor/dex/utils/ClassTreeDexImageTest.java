package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.Test;

import java.io.File;
import java.util.Collections;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.testkit.TestWorkspace;
import io.github.abdu.domain.editor.dex.SharedSmaliUtils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.ui.editor.dex.utils.ClassTree;

/**
 * Seam tests for the progress-reporting {@code compileDexImage} overload:
 * delegation, cancel-to-CancellationException identity, and generation
 * bookkeeping. Plain JUnit4 on the JVM with a real one-class dex fixture.
 */
public class ClassTreeDexImageTest {

    private static final String SMALI =
            ".class public Lcom/example/Alpha;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public constructor <init>()V\n"
            + "    .registers 1\n"
            + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
            + "    return-void\n"
            + ".end method\n";

    /** Assembles one smali class into dex bytes (same recipe as DeepOptimizerFixesTest). */
    private static byte[] dexBytes() throws Exception {
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        ClassDef def = Smali.assemble(SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        assertNotNull("Smali must assemble", def);
        pool.internClass(def);
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return java.util.Arrays.copyOf(store.getData(), store.getSize());
    }

    private static ClassTree treeOverDex(byte[] bytes, TestWorkspace workspace) throws Exception {
        File dex = workspace.write("classes.dex", bytes);
        return new ClassTree(Collections.singletonList(dex.getAbsolutePath()),
                workspace.root().resolve("session").toString());
    }

    /** Records progress calls; can be armed to raise a user-stop from a chosen callback. */
    private static final class RecordingProgress implements ClassTree.DexSaveProgress {
        final AtomicInteger messages = new AtomicInteger();
        final AtomicInteger progresses = new AtomicInteger();
        CancelFrom cancelFrom;

        @Override
        public void onProgress(int progress, int total) {
            progresses.incrementAndGet();
            if (cancelFrom == CancelFrom.PROGRESS) throw new ClassTree.SaveCancelledException();
        }

        @Override
        public void onMessage(String name) {
            messages.incrementAndGet();
            if (cancelFrom == CancelFrom.MESSAGE) throw new ClassTree.SaveCancelledException();
        }

        @Override
        public void onTitle(String title) {
        }
    }

    private enum CancelFrom {
        PROGRESS, MESSAGE
    }

    @Test
    public void overloadDelegatesAndReturnsCompiledBytes() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            byte[] fixture = dexBytes();
            ClassTree tree = treeOverDex(fixture, workspace);
            RecordingProgress progress = new RecordingProgress();

            byte[] twoArg = tree.compileDexImage("classes.dex", tree.dexGeneration("classes.dex"));
            byte[] threeArg = tree.compileDexImage("classes.dex", tree.dexGeneration("classes.dex"), progress);

            // Same live generation and options produce identical bytes through both entries.
            assertArrayEquals(twoArg, threeArg);
            // Real dex output: "dex\n035\0" magic for a version-35 target.
            assertEquals('d', threeArg[0]);
            assertEquals('e', threeArg[1]);
            assertEquals('x', threeArg[2]);
            assertEquals('\n', threeArg[3]);
            assertEquals('0', threeArg[4]);
            assertEquals('3', threeArg[5]);
            assertTrue(progress.progresses.get() > 0);
            assertTrue(progress.messages.get() > 0);
        }
    }

    @Test
    public void cancelFromProgressSurfacesAsCancellationException() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            ClassTree tree = treeOverDex(dexBytes(), workspace);
            RecordingProgress progress = new RecordingProgress();
            progress.cancelFrom = CancelFrom.PROGRESS;

            long generation = tree.dexGeneration("classes.dex");
            try {
                tree.compileDexImage("classes.dex", generation, progress);
                fail("Expected CancellationException");
            } catch (CancellationException expected) {
                assertNotNull(expected.getMessage());
            }
            // A cancelled compile leaves generation bookkeeping untouched.
            assertEquals(generation, tree.dexGeneration("classes.dex"));
        }
    }

    @Test
    public void cancelFromMessageSurfacesAsCancellationException() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            ClassTree tree = treeOverDex(dexBytes(), workspace);
            RecordingProgress callbacks = new RecordingProgress();
            callbacks.cancelFrom = CancelFrom.MESSAGE;

            long generation = tree.dexGeneration("classes.dex");
            try {
                tree.compileDexImage("classes.dex", generation, callbacks);
                fail("Expected CancellationException");
            } catch (CancellationException expected) {
                assertNotNull(expected.getMessage());
            }
            assertEquals(generation, tree.dexGeneration("classes.dex"));
        }
    }

    @Test
    public void staleGenerationSnapshotThrowsAndKeepsBookkeeping() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            ClassTree tree = treeOverDex(dexBytes(), workspace);
            long generation = tree.dexGeneration("classes.dex");

            // An edit lands between snapshot capture and compile.
            tree.saveSmali("com/example/Alpha", SMALI);
            long bumped = tree.dexGeneration("classes.dex");
            assertNotEquals(generation, bumped);

            try {
                tree.compileDexImage("classes.dex", generation);
                fail("Expected a generation-mismatch failure");
            } catch (Exception expected) {
                assertTrue(expected.getMessage(),
                        expected.getMessage().contains("Dex generation changed"));
            }
            // The failed compile must not touch live state.
            assertEquals(bumped, tree.dexGeneration("classes.dex"));
        }
    }
}
