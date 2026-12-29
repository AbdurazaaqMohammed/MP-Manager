package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.re.elf.ElfPatch;
import io.github.abdurazaaqmohammed.re.elf.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.elf.ElfSavePipeline;
import io.github.abdurazaaqmohammed.re.elf.ElfStructureData;
import io.github.abdurazaaqmohammed.re.elf.ElfStructureReader;

public class SOEditorStructureTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition) {
        if (condition) { passed++; System.out.println("PASS: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }

    private static void checkEq(String name, Object expected, Object actual) {
        boolean ok = (expected == null && actual == null)
                || (expected != null && expected.equals(actual));
        if (ok) { passed++; System.out.println("PASS: " + name); }
        else { failed++; System.out.println("FAIL: " + name + " (expected=" + expected + ", actual=" + actual + ")"); }
    }

    private static File writeTemp(String name, byte[] data) throws Exception {
        File file = File.createTempFile(name, ".so");
        file.deleteOnExit();
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(data);
        }
        return file;
    }

    private static byte[] minimalElf64() {
        byte[] text = new byte[16];
        for (int i = 0; i < text.length; i++) text[i] = (byte) (0x20 + i);
        byte[] shstrtab = "\0.text\0.shstrtab\0".getBytes(StandardCharsets.UTF_8);
        int textOff = 64;
        int shstrOff = textOff + text.length;
        int shoff = shstrOff + shstrtab.length;
        ByteBuffer buf = ByteBuffer.allocate(shoff + 3 * 64).order(ByteOrder.LITTLE_ENDIAN);
        // ELF header
        buf.put((byte) 0x7F).put((byte) 'E').put((byte) 'L').put((byte) 'F');
        buf.put((byte) 2); // ELFCLASS64
        buf.put((byte) 1); // ELFDATA2LSB
        buf.put((byte) 1); // EV_CURRENT
        buf.position(16);
        buf.putShort((short) 3);    // ET_DYN
        buf.putShort((short) 0xB7); // AArch64
        buf.putInt(1);              // e_version
        buf.putLong(0x1000L);       // e_entry
        buf.putLong(0L);            // e_phoff
        buf.putLong(shoff);         // e_shoff
        buf.putInt(0);              // e_flags
        buf.putShort((short) 64);   // e_ehsize
        buf.putShort((short) 56);   // e_phentsize
        buf.putShort((short) 0);    // e_phnum
        buf.putShort((short) 64);   // e_shentsize
        buf.putShort((short) 3);    // e_shnum
        buf.putShort((short) 2);    // e_shstrndx
        buf.position(textOff);
        buf.put(text);
        buf.position(shstrOff);
        buf.put(shstrtab);
        // Section 0: NULL (already zeroed)
        buf.position(shoff + 64);
        // Section 1: .text
        buf.putInt(1);              // sh_name ".text"
        buf.putInt(1);              // SHT_PROGBITS
        buf.putLong(6L);            // ALLOC | EXECINSTR
        buf.putLong(0x1000L);       // addr
        buf.putLong(textOff);       // offset
        buf.putLong(text.length);   // size
        buf.putInt(0);              // link
        buf.putInt(0);              // info
        buf.putLong(4L);            // addralign
        buf.putLong(0L);            // entsize
        // Section 2: .shstrtab
        buf.putInt(7);              // sh_name ".shstrtab"
        buf.putInt(3);              // SHT_STRTAB
        buf.putLong(0L);
        buf.putLong(0L);
        buf.putLong(shstrOff);
        buf.putLong(shstrtab.length);
        buf.putInt(0);
        buf.putInt(0);
        buf.putLong(1L);
        buf.putLong(0L);
        return buf.array();
    }

    private static void testSerialization() throws Exception {
        List<ElfStructureData.Entry> in = new ArrayList<>();
        ElfStructureData.Entry e = new ElfStructureData.Entry();
        e.category = ElfStructureData.CAT_SECTIONS;
        e.index = 4;
        e.name = ".text";
        e.section = ".text";
        e.va = 0x12345678L;
        e.offset = 0x2000L;
        e.size = 512;
        e.hasVa = true;
        e.hasOffset = true;
        e.subtitle = "PROGBITS · R-X";
        e.detail("Type", "PROGBITS").detail("Flags", "R-X");
        in.add(e);
        byte[] data = ElfStructureData.encodeEntries(in);
        List<ElfStructureData.Entry> out = ElfStructureData.decodeEntries(data);
        checkEq("serialize_size", 1, out.size());
        ElfStructureData.Entry r = out.get(0);
        checkEq("serialize_name", ".text", r.name);
        checkEq("serialize_index", 4, r.index);
        checkEq("serialize_va", 0x12345678L, r.va);
        checkEq("serialize_offset", 0x2000L, r.offset);
        checkEq("serialize_size_field", 512L, r.size);
        checkEq("serialize_hasVa", true, r.hasVa);
        checkEq("serialize_subtitle", "PROGBITS · R-X", r.subtitle);
        checkEq("serialize_details", "PROGBITS", r.details.get("Type"));
        check("serialize_search", r.searchText().contains(".text"));
        check("serialize_search_hex", r.searchText().contains("12345678"));
    }

    private static void testEntropy() {
        checkEq("entropy_empty", 0.0, ElfStructureReader.entropy(new byte[0]));
        checkEq("entropy_zeros", 0.0, ElfStructureReader.entropy(new byte[64]));
        double h = ElfStructureReader.entropy(new byte[]{0, 1, 2, 3});
        check("entropy_uniform", Math.abs(h - 2.0) < 1e-9);
        double h2 = ElfStructureReader.entropy(new byte[]{0, 0, 0, 0, 1, 1, 1, 1});
        check("entropy_half", Math.abs(h2 - 1.0) < 1e-9);
    }

    private static void testHexAndOffsetParsing() throws Exception {
        checkEq("parse_offset_hex_prefix", 16L, ElfPatchQueue.parseOffset("0x10"));
        checkEq("parse_offset_hex_upper", 255L, ElfPatchQueue.parseOffset("0XFF"));
        checkEq("parse_offset_decimal", 256L, ElfPatchQueue.parseOffset("256"));
        checkEq("parse_offset_leading_zero", 16L, ElfPatchQueue.parseOffset("010"));
        checkEq("parse_offset_hex_short", 4095L, ElfPatchQueue.parseOffset("fff"));
        byte[] spaced = ElfPatchQueue.parseHex("7F 45 4C 46");
        checkEq("parse_hex_spaced", 4, spaced.length);
        checkEq("parse_hex_b0", (byte) 0x7F, spaced[0]);
        checkEq("parse_hex_b3", (byte) 0x46, spaced[3]);
        byte[] compact = ElfPatchQueue.parseHex("7f454c46");
        checkEq("parse_hex_compact", ElfPatchQueue.toHex(spaced), ElfPatchQueue.toHex(compact));
        boolean oddFailed = false;
        try { ElfPatchQueue.parseHex("ABC"); } catch (Exception ex) { oddFailed = true; }
        check("parse_hex_odd_rejected", oddFailed);
        boolean badFailed = false;
        try { ElfPatchQueue.parseHex("ZZ"); } catch (Exception ex) { badFailed = true; }
        check("parse_hex_bad_rejected", badFailed);
        boolean emptyFailed = false;
        try { ElfPatchQueue.parseOffset("  "); } catch (Exception ex) { emptyFailed = true; }
        check("parse_offset_empty_rejected", emptyFailed);
    }

    private static void testPatchQueue(File elf) throws Exception {
        ElfPatchQueue q = new ElfPatchQueue();
        check("queue_initially_empty", !q.hasEnabledPatches() && q.size() == 0);
        byte[] repl = {0x1F, 0x20, 0x03, (byte) 0xD5};
        ElfPatch p = q.add(elf, 4, repl, "nop");
        checkEq("queue_add_label", "nop", p.label);
        checkEq("queue_add_original", "02 01 01 00", ElfPatchQueue.toHex(p.original));
        checkEq("queue_size", 1, q.size());
        check("queue_has_enabled", q.hasEnabledPatches());
        boolean overlapFailed = false;
        try { q.add(elf, 6, new byte[]{1, 2}, "overlap"); }
        catch (Exception ex) { overlapFailed = true; }
        check("queue_overlap_rejected", overlapFailed);
        boolean boundsFailed = false;
        try { q.add(elf, elf.length() - 1, new byte[]{1, 2, 3}, "oob"); }
        catch (Exception ex) { boundsFailed = true; }
        check("queue_bounds_rejected", boundsFailed);
        boolean emptyBytesFailed = false;
        try { q.add(elf, 0, new byte[0], "empty"); }
        catch (Exception ex) { emptyBytesFailed = true; }
        check("queue_empty_rejected", emptyBytesFailed);
        q.add(elf, 0, new byte[]{0x7F, 0x45}, "magic");
        checkEq("queue_two_sorted_first", 0L, q.all().get(0).offset);
        checkEq("queue_two_sorted_second", 4L, q.all().get(1).offset);
        checkEq("queue_default_label",
                "Patch @0x10", q.add(elf, 16, new byte[]{1}, "  ").label);
        q.setEnabled(p.id, false);
        checkEq("queue_enabled_count", 2, q.enabled().size());
        check("queue_diff_rows", q.diffRows().size() == 3);
        List<ElfPatchQueue.DiffRow> rows = q.diffRows();
        boolean foundMagic = false;
        for (ElfPatchQueue.DiffRow row : rows) {
            if (row.offset == 0) {
                foundMagic = true;
                checkEq("diff_original", "7F 45", row.originalHex);
                checkEq("diff_replacement", "7F 45", row.replacementHex);
                checkEq("diff_ascii", ".E -> .E", row.ascii);
            }
        }
        check("diff_contains_offset0", foundMagic);
        check("queue_remove", q.remove(p.id));
        checkEq("queue_after_remove", 2, q.size());
        check("queue_validate_ok", validateOk(q, elf));
        // Change file bytes after queueing: validation must reject.
        q.add(elf, 8, new byte[]{9, 9}, "change");
        try (RandomAccessFile raf = new RandomAccessFile(elf, "rw")) {
            raf.seek(8);
            raf.write(new byte[]{8, 8});
        }
        boolean staleRejected = false;
        try { q.validate(elf); } catch (Exception ex) { staleRejected = true; }
        check("queue_stale_original_rejected", staleRejected);
        q.clear();
        check("queue_clear", q.size() == 0 && !q.hasEnabledPatches());
    }

    private static boolean validateOk(ElfPatchQueue q, File f) {
        try { q.validate(f); return true; } catch (Exception e) { return false; }
    }

    private static void testSavePipeline(byte[] elfBytes) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "so-save-test-" + System.nanoTime());
        check("save_mkdir", dir.mkdirs());
        File target = new File(dir, "sample.so");
        try (FileOutputStream fos = new FileOutputStream(target)) { fos.write(elfBytes); }
        check("save_has_magic", ElfSavePipeline.hasElfMagic(target));
        ElfPatchQueue q = new ElfPatchQueue();
        ElfPatch p1 = q.add(target, 64, new byte[]{0x11, 0x22, 0x33, 0x44}, "text");
        ElfPatch p2 = q.add(target, 70, new byte[]{(byte) 0xAA}, "tail");
        File copyDir = new File(dir, "copy");
        check("save_copy_dir", copyDir.mkdirs());
        File copy = ElfSavePipeline.buildPatchedCopy(target, q.enabled(), copyDir);
        byte[] built = new byte[(int) copy.length()];
        try (RandomAccessFile raf = new RandomAccessFile(copy, "r")) { raf.readFully(built); }
        checkEq("save_copy_magic", (byte) 0x7F, built[0]);
        checkEq("save_copy_patch1_b0", (byte) 0x11, built[64]);
        checkEq("save_copy_patch1_b3", (byte) 0x44, built[67]);
        checkEq("save_copy_patch2", (byte) 0xAA, built[70]);
        checkEq("save_copy_unpatched", elfBytes[69], built[69]);
        // Original should be unchanged by buildPatchedCopy.
        byte[] origCheck = readAll(target);
        check("save_copy_original_unchanged", java.util.Arrays.equals(elfBytes, origCheck));

        ElfSavePipeline.Result result = ElfSavePipeline.saveWithBackup(target, q.enabled(), dir);
        check("save_result_target", result.target.equals(target));
        checkEq("save_result_count", 2, result.appliedCount);
        check("save_result_backup_exists", result.backup != null && result.backup.isFile());
        check("save_backup_matches_original",
                java.util.Arrays.equals(elfBytes, readAll(result.backup)));
        byte[] patched = readAll(target);
        checkEq("save_target_patch", (byte) 0x11, patched[64]);
        checkEq("save_target_patch2", (byte) 0xAA, patched[70]);
        checkEq("save_sha_after", ElfStructureReader.sha256(target), result.sha256After);
        checkEq("save_sha_before", ElfStructureReader.sha256(result.backup), result.sha256Before);
        check("save_sha_changed", !result.sha256Before.equals(result.sha256After));

        // Invalid queue: out of bounds manual patch is rejected without touching target.
        byte[] beforeFail = readAll(target);
        List<ElfPatch> bad = new ArrayList<>();
        ElfPatch oob = new ElfPatch(99, target.length() - 1, new byte[0], new byte[]{1, 2}, "oob");
        bad.add(oob);
        boolean oobRejected = false;
        try { ElfSavePipeline.saveWithBackup(target, bad, dir); }
        catch (Exception ex) { oobRejected = true; }
        check("save_oob_rejected", oobRejected);
        check("save_oob_target_unchanged", java.util.Arrays.equals(beforeFail, readAll(target)));

        // No-op patch must fail instead of rewriting identical bytes.
        List<ElfPatch> noop = new ArrayList<>();
        noop.add(new ElfPatch(100, 64, new byte[]{(byte) 0x11, (byte) 0x22, (byte) 0x33, (byte) 0x44},
                new byte[]{(byte) 0x11, (byte) 0x22, (byte) 0x33, (byte) 0x44}, "noop"));
        boolean noopRejected = false;
        try { ElfSavePipeline.saveWithBackup(target, noop, dir); }
        catch (Exception ex) { noopRejected = true; }
        check("save_noop_rejected", noopRejected);

        // Non-ELF target rejected.
        File text = new File(dir, "plain.bin");
        try (FileOutputStream fos = new FileOutputStream(text)) { fos.write("hello world".getBytes()); }
        List<ElfPatch> txtPatches = new ArrayList<>();
        txtPatches.add(new ElfPatch(101, 0, new byte[]{'h'}, new byte[]{'H'}, "x"));
        boolean nonElfRejected = false;
        try { ElfSavePipeline.saveWithBackup(text, txtPatches, dir); }
        catch (Exception ex) { nonElfRejected = true; }
        check("save_non_elf_rejected", nonElfRejected);
        check("save_non_elf_unchanged", "hello world".equals(new String(readAll(text), StandardCharsets.UTF_8)));
        // Cleanup
        deleteRec(dir);
    }

    private static byte[] readAll(File f) throws Exception {
        byte[] data = new byte[(int) f.length()];
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) { raf.readFully(data); }
        return data;
    }

    private static void deleteRec(File f) {
        if (f == null) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRec(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static void testReaderSynthetic() throws Exception {
        byte[] bytes = minimalElf64();
        File file = writeTemp("minimal-elf", bytes);
        ElfStructureReader reader = new ElfStructureReader(file);
        ElfStructureData.HeaderInfo h = reader.readHeader();
        checkEq("header_meta", "AArch64 · ELF64 · Little endian · DYN", h.metaStrip());
        checkEq("header_sections", 3, h.sectionCount);
        checkEq("header_segments", 0, h.segmentCount);
        checkEq("header_symbols", 0, h.symbolCount);
        checkEq("header_sha_len", 64, h.sha256.length());
        checkEq("header_count_for", 3, h.countFor(ElfStructureData.CAT_SECTIONS));
        List<ElfStructureData.Entry> sections = reader.loadCategory(ElfStructureData.CAT_SECTIONS);
        checkEq("sections_size", 3, sections.size());
        checkEq("sections_1_name", ".text", sections.get(1).name);
        checkEq("sections_1_va", 0x1000L, sections.get(1).va);
        checkEq("sections_1_size", 16L, sections.get(1).size);
        checkEq("sections_2_name", ".shstrtab", sections.get(2).name);
        check("sections_1_subtitle", sections.get(1).subtitle.contains("PROGBITS"));
        List<ElfStructureData.Entry> segments = reader.loadCategory(ElfStructureData.CAT_SEGMENTS);
        checkEq("segments_empty", 0, segments.size());
        checkEq("libraries_empty", 0, reader.loadCategory(ElfStructureData.CAT_LIBRARIES).size());
        checkEq("imports_empty", 0, reader.loadCategory(ElfStructureData.CAT_IMPORTS).size());
        checkEq("relocs_empty", 0, reader.loadCategory(ElfStructureData.CAT_RELOCATIONS).size());
        checkEq("init_empty", 0, reader.loadCategory(ElfStructureData.CAT_INIT_ARRAY).size());
        checkEq("fini_empty", 0, reader.loadCategory(ElfStructureData.CAT_FINI_ARRAY).size());
        check("dynamic_empty", reader.dynamicTags().isEmpty());
        check("notes_empty", reader.notes().isEmpty());
        ElfStructureData.UnwindInfo ui = reader.unwind();
        check("unwind_absent", !ui.ehFramePresent && !ui.ehFrameHdrPresent);
        ElfStructureData.SecurityAudit audit = reader.securityAudit();
        check("security_not_null", audit != null && audit.checks != null && !audit.checks.isEmpty());
        check("security_score_range", audit.score >= 0 && audit.score <= 100);
        ElfStructureData.SnapshotInfo snap = reader.flutterSnapshot();
        check("flutter_not_detected", snap != null && !snap.detected);
        check("flutter_no_evidence", snap.evidence.isEmpty());
        checkEq("cache_key_format",
                file.getAbsolutePath() + "|" + file.length() + "|" + file.lastModified(),
                ElfStructureReader.cacheKey(file));
        // Non-ELF rejection
        File plain = writeTemp("plain", "not an elf".getBytes(StandardCharsets.UTF_8));
        boolean rejected = false;
        try { new ElfStructureReader(plain).readHeader(); } catch (Exception ex) { rejected = true; }
        check("reader_non_elf_rejected", rejected);
    }

    private static void testReaderLibflutterIfAvailable() throws Exception {
        File lib = new File("/storage/emulated/0/libflutter.so");
        if (!lib.isFile()) {
            System.out.println("SKIP: libflutter.so fixture not present");
            return;
        }
        ElfStructureReader reader = new ElfStructureReader(lib);
        ElfStructureData.HeaderInfo h = reader.readHeader();
        checkEq("lib_meta", "AArch64 · ELF64 · Little endian · DYN", h.metaStrip());
        checkEq("lib_sections", 28, h.sectionCount);
        checkEq("lib_segments", 9, h.segmentCount);
        checkEq("lib_libraries", 8, h.neededCount);
        checkEq("lib_imports", 481, h.importCount);
        checkEq("lib_symbols", 532, h.symbolCount);
        checkEq("lib_relocs", 33209, h.relocationCount);
        checkEq("lib_init", 399, h.initCount);
        checkEq("lib_fini", 2, h.finiCount);
        checkEq("lib_loaded_sections", 28, reader.loadCategory(ElfStructureData.CAT_SECTIONS).size());
        checkEq("lib_loaded_segments", 9, reader.loadCategory(ElfStructureData.CAT_SEGMENTS).size());
        checkEq("lib_loaded_libraries", 8, reader.loadCategory(ElfStructureData.CAT_LIBRARIES).size());
        checkEq("lib_loaded_init", 399, reader.loadCategory(ElfStructureData.CAT_INIT_ARRAY).size());
        checkEq("lib_loaded_fini", 2, reader.loadCategory(ElfStructureData.CAT_FINI_ARRAY).size());
        checkEq("lib_dynamic_tags", 31, reader.dynamicTags().size());
        List<ElfStructureData.NoteEntry> notes = reader.notes();
        check("lib_notes_present", notes.size() >= 4);
        boolean hasBuildId = false;
        boolean hasAndroidIdent = false;
        for (ElfStructureData.NoteEntry n : notes) {
            if (n.typeName.contains("BUILD_ID") || n.description.contains("Build ID")) hasBuildId = true;
            if (n.section.contains(".note.android.ident")) hasAndroidIdent = true;
        }
        check("lib_notes_build_id", hasBuildId);
        check("lib_notes_android_ident", hasAndroidIdent);
        ElfStructureData.UnwindInfo ui = reader.unwind();
        check("lib_unwind_present", ui.ehFramePresent || ui.ehFrameHdrPresent);
        check("lib_unwind_fdes", ui.fdeCount > 0 || ui.tableFdeCount > 0);
        ElfStructureData.SecurityAudit audit = reader.securityAudit();
        check("lib_security_score", audit.score >= 0 && audit.score <= 100 && audit.overallEntropy > 0);
        check("lib_security_measured", audit.entropies.size() > 0);
        ElfStructureData.SnapshotInfo snap = reader.flutterSnapshot();
        check("lib_flutter_detected", snap.detected);
        check("lib_flutter_evidence", snap.evidence != null);
    }

    public static void main(String[] args) throws Exception {
        testSerialization();
        testEntropy();
        testHexAndOffsetParsing();
        byte[] elfBytes = minimalElf64();
        File elf = writeTemp("patch-queue", elfBytes);
        testPatchQueue(elf);
        testSavePipeline(elfBytes);
        testReaderSynthetic();
        testReaderLibflutterIfAvailable();
        System.out.println("\n=== Structure Test Results: " + passed + " passed, " + failed + " failed ===");
        if (failed > 0) System.exit(1);
    }
}
