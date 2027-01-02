package io.github.abdurazaaqmohammed.re.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdu.nativelib.ElfParser;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import io.github.abdu.re.elf.ElfAnalysis;
import io.github.abdu.re.elf.ElfRelocation;
import io.github.abdu.re.elf.ElfVersionInfo;

public class ElfAnalysisTest {

    @Test
    public void relocationNamesCoverTheDynamicSet() {
        assertEquals("R_AARCH64_JUMP_SLOT", ElfAnalysis.relocationTypeName(0xB7, 1026));
        assertEquals("R_AARCH64_GLOB_DAT", ElfAnalysis.relocationTypeName(0xB7, 1025));
        assertEquals("R_AARCH64_RELATIVE", ElfAnalysis.relocationTypeName(0xB7, 1027));
        assertEquals("R_ARM_JUMP_SLOT", ElfAnalysis.relocationTypeName(0x28, 22));
        assertEquals("R_ARM_GLOB_DAT", ElfAnalysis.relocationTypeName(0x28, 21));
        assertEquals("R_X86_64_JUMP_SLOT", ElfAnalysis.relocationTypeName(0x3E, 7));
        assertEquals("R_386_JMP_SLOT", ElfAnalysis.relocationTypeName(0x03, 7));
        assertEquals("type 0x63", ElfAnalysis.relocationTypeName(0x14, 0x63));
    }

    @Test
    public void versionNeedFixtureParsesLibraryAndVersion() {
        byte[] dynstr = "libc.so\0GLIBC_2.17\0".getBytes(StandardCharsets.US_ASCII);
        ByteBuffer b = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort(0, (short) 1);      // vn_version
        b.putShort(2, (short) 1);      // vn_cnt
        b.putInt(4, 0);                // vn_file -> "libc.so"
        b.putInt(8, 16);               // vn_aux
        b.putInt(12, 0);               // vn_next
        b.putInt(16, 0);               // vna_hash
        b.putShort(20, (short) 0);     // vna_flags
        b.putShort(22, (short) 2);     // vna_other (index 2)
        b.putInt(24, 8);               // vna_name -> "GLIBC_2.17"
        b.putInt(28, 0);               // vna_next

        List<ElfVersionInfo.Need> needs = ElfAnalysis.parseVersionNeeds(b.array(), dynstr);
        assertEquals(1, needs.size());
        assertEquals("libc.so", needs.get(0).library);
        assertEquals(1, needs.get(0).versions.size());
        assertEquals("GLIBC_2.17", needs.get(0).versions.get(0).name);
        assertEquals(2, needs.get(0).versions.get(0).index);
    }

    @Test
    public void versionDefinitionFixtureParsesNameAndBaseFlag() {
        byte[] dynstr = "MPLIB_1.0\0".getBytes(StandardCharsets.US_ASCII);
        ByteBuffer b = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort(0, (short) 1);      // vd_version
        b.putShort(2, (short) 1);      // vd_flags -> base
        b.putShort(4, (short) 1);      // vd_ndx
        b.putShort(6, (short) 1);      // vd_cnt
        b.putInt(8, 0);                // vd_hash
        b.putInt(12, 20);              // vd_aux
        b.putInt(16, 0);               // vd_next
        b.putInt(20, 0);               // vda_name -> "MPLIB_1.0"
        b.putInt(24, 0);               // vda_next

        List<ElfVersionInfo.Definition> defs = ElfAnalysis.parseVersionDefinitions(b.array(), dynstr);
        assertEquals(1, defs.size());
        assertEquals("MPLIB_1.0", defs.get(0).name);
        assertEquals(1, defs.get(0).index);
        assertTrue(defs.get(0).base);
    }

    @Test
    public void arm64LibraryParsesAsAarch64() throws Exception {
        File f = findLib("arm64-v8a", "libmp_zstd.so");
        Assume.assumeTrue("arm64 fixture missing", f != null);
        try (ElfAnalysis a = new ElfAnalysis(f)) {
            assertEquals("AArch64", a.archName());
            assertEquals("arm64-v8a", a.abiName());
            assertTrue(a.parser().is64);
            assertFalse(a.dynamicSymbols().isEmpty());

            List<ElfRelocation> relocs = a.relocations();
            assertFalse("expected dynamic relocations", relocs.isEmpty());
            for (ElfRelocation r : relocs) {
                assertTrue(r.typeName.startsWith("R_AARCH64_"));
                assertNotNull(r.sectionName);
            }

            assertFalse(a.neededLibraries().isEmpty());
            assertFalse(a.importedFunctionNames().isEmpty());
        }
    }

    @Test
    public void arm32LibraryParsesAsArm() throws Exception {
        File f = findLib("armeabi-v7a", "libmp_zstd.so");
        Assume.assumeTrue("arm32 fixture missing", f != null);
        try (ElfAnalysis a = new ElfAnalysis(f)) {
            assertEquals("ARM", a.archName());
            assertEquals("armeabi-v7a", a.abiName());
            assertFalse(a.parser().is64);
            assertFalse(a.dynamicSymbols().isEmpty());
            List<ElfRelocation> relocs = a.relocations();
            assertFalse(relocs.isEmpty());
            for (ElfRelocation r : relocs) {
                assertTrue(r.typeName.startsWith("R_ARM_"));
            }
        }
    }

    @Test
    public void x86_64LibraryParsesAsX86_64() throws Exception {
        File f = findLib("x86_64", "libmp_zstd.so");
        Assume.assumeTrue("x86_64 fixture missing", f != null);
        try (ElfAnalysis a = new ElfAnalysis(f)) {
            assertEquals("x86_64", a.archName());
            assertEquals("x86_64", a.abiName());
            assertTrue(a.parser().is64);
            assertFalse(a.dynamicSymbols().isEmpty());
            List<ElfRelocation> relocs = a.relocations();
            assertFalse(relocs.isEmpty());
            for (ElfRelocation r : relocs) {
                assertTrue(r.typeName.startsWith("R_X86_64_"));
            }
        }
    }

    @Test
    public void x86LibraryParsesAsX86() throws Exception {
        File f = findLib("x86", "libmp_zstd.so");
        Assume.assumeTrue("x86 fixture missing", f != null);
        try (ElfAnalysis a = new ElfAnalysis(f)) {
            assertEquals("x86", a.archName());
            assertEquals("x86", a.abiName());
            assertFalse(a.parser().is64);
            assertFalse(a.dynamicSymbols().isEmpty());
            List<ElfRelocation> relocs = a.relocations();
            assertFalse(relocs.isEmpty());
            for (ElfRelocation r : relocs) {
                assertTrue(r.typeName.startsWith("R_386_"));
            }
        }
    }

    @Test
    public void aapt2BridgeExportsJniEntryPoints() throws Exception {
        File f = findLib("arm64-v8a", "libmp_aapt2_jni.so");
        Assume.assumeTrue("aapt2 fixture missing", f != null);
        try (ElfAnalysis a = new ElfAnalysis(f)) {
            List<ElfAnalysis.JniSymbol> jni = a.jniSymbols();
            assertFalse("expected JNI exports", jni.isEmpty());
            boolean sawJavaPrefix = false;
            for (ElfAnalysis.JniSymbol s : jni) {
                assertTrue(ElfAnalysis.isJniSymbol(s.rawName));
                assertNotNull(s.readable);
                if (s.rawName.startsWith("Java_")) {
                    sawJavaPrefix = true;
                    assertTrue(s.readable.contains("."));
                }
            }
            assertTrue("expected at least one Java_* export", sawJavaPrefix);
        }
    }

    @Test
    public void versionIndexMapCombinesDefinitionsAndNeeds() throws Exception {
        File f = findLib("arm64-v8a", "libmp_zstd.so");
        Assume.assumeTrue("fixture missing", f != null);
        try (ElfAnalysis a = new ElfAnalysis(f)) {
            Map<Integer, String> names = a.versionIndexNames();
            for (ElfVersionInfo.Definition d : a.versionDefinitions()) {
                assertEquals(d.name, names.get(d.index));
            }
        }
    }

    private static File findLib(String abi, String name) {
        String rel = "jniLibs/" + abi + "/" + name;
        String[] prefixes = {"app/src/main/", "src/main/", "../app/src/main/", "../../app/src/main/"};
        for (String prefix : prefixes) {
            File f = new File(prefix + rel);
            if (f.isFile()) return f;
        }
        File dir = new File(System.getProperty("user.dir", "."));
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParentFile()) {
            File f = new File(dir, "app/src/main/" + rel);
            if (f.isFile()) return f;
        }
        return null;
    }
}
