package io.github.abdurazaaqmohammed.re.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.re.api.DexDecompiler;
import io.github.abdu.re.api.JasmTools;

/**
 * Pure-JVM tests for pure functions and data classes in re.api.
 */
public class ApiDataTypesTest {

    // ------------------------------------------------------------------
    // DexDecompiler.toDotName
    // ------------------------------------------------------------------

    @Test
    public void toDotNameDescriptorForm() {
        assertEquals("java.lang.String", DexDecompiler.toDotName("Ljava/lang/String;"));
        assertEquals("com.foo.Bar", DexDecompiler.toDotName("Lcom/foo/Bar;"));
    }

    @Test
    public void toDotNameDotForm() {
        assertEquals("com.foo.Bar", DexDecompiler.toDotName("com.foo.Bar"));
        assertEquals("a.b.C", DexDecompiler.toDotName("a/b/C"));
    }

    @Test
    public void toDotNameNull() {
        assertEquals("", DexDecompiler.toDotName(null));
    }

    // ------------------------------------------------------------------
    // DexDecompiler.toDescriptor
    // ------------------------------------------------------------------

    @Test
    public void toDescriptorDotForm() {
        assertEquals("Ljava/lang/String;", DexDecompiler.toDescriptor("java.lang.String"));
    }

    @Test
    public void toDescriptorAlreadyDescriptor() {
        assertEquals("Ljava/lang/String;", DexDecompiler.toDescriptor("Ljava/lang/String;"));
    }

    @Test
    public void toDescriptorNull() {
        assertEquals("L;", DexDecompiler.toDescriptor(null));
    }

    // ------------------------------------------------------------------
    // DexDecompiler.BatchResult
    // ------------------------------------------------------------------

    @Test
    public void batchResultThreeArgConstructor() {
        DexDecompiler.BatchResult result =
                new DexDecompiler.BatchResult(10, 4, true);
        assertEquals(10, result.totalClasses);
        assertEquals(4, result.exportedCount);
        assertEquals(0, result.failedCount);
        assertTrue(result.cancelled);
        assertNull(result.firstError);
    }

    @Test
    public void batchResultFourArgConstructor() {
        DexDecompiler.BatchResult result =
                new DexDecompiler.BatchResult(10, 6, 2, false);
        assertEquals(10, result.totalClasses);
        assertEquals(6, result.exportedCount);
        assertEquals(2, result.failedCount);
        assertFalse(result.cancelled);
        assertNull(result.firstError);
    }

    @Test
    public void batchResultFiveArgConstructor() {
        Throwable error = new IllegalStateException("boom");
        DexDecompiler.BatchResult result =
                new DexDecompiler.BatchResult(8, 5, 3, true, error);
        assertEquals(8, result.totalClasses);
        assertEquals(5, result.exportedCount);
        assertEquals(3, result.failedCount);
        assertTrue(result.cancelled);
        assertSame(error, result.firstError);
    }

    // ------------------------------------------------------------------
    // JasmTools.MethodInfo
    // ------------------------------------------------------------------

    @Test
    public void methodInfoStoresFields() {
        JasmTools.MethodInfo info = new JasmTools.MethodInfo("foo", "()V", true, null);
        assertEquals("foo", info.name);
        assertEquals("()V", info.descriptor);
        assertTrue(info.editable);
        assertNull(info.reason);
    }

    @Test
    public void methodInfoSignature() {
        JasmTools.MethodInfo info = new JasmTools.MethodInfo("foo", "()V", true, null);
        assertEquals("foo()V", info.signature());
    }

    @Test
    public void methodInfoPassesReasonThrough() {
        String reason = "native method, body not available";
        JasmTools.MethodInfo info = new JasmTools.MethodInfo("bar", "()I", false, reason);
        assertEquals("bar", info.name);
        assertEquals("()I", info.descriptor);
        assertFalse(info.editable);
        assertSame(reason, info.reason);
        assertEquals("bar()I", info.signature());
    }

    // ------------------------------------------------------------------
    // JasmTools.AccessEntry
    // ------------------------------------------------------------------

    @Test
    public void accessEntryStoresFields() {
        JasmTools.AccessEntry entry =
                new JasmTools.AccessEntry("METHOD", "foo", "()V", 9, "public static", true, null);
        assertEquals("METHOD", entry.target);
        assertEquals("foo", entry.name);
        assertEquals("()V", entry.descriptor);
        assertEquals(9, entry.access);
        assertEquals("public static", entry.display);
        assertTrue(entry.editable);
        assertNull(entry.reason);
    }
}