package io.github.abdurazaaqmohammed.re.apk;

import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.re.apk.ResGuardObfuscator;

public class ResGuardObfuscatorTest {

    private static final class Fixture {
        final ApkModule module;
        final Entry entry;

        Fixture(ApkModule module, Entry entry) {
            this.module = module;
            this.entry = entry;
        }
    }

    private static Fixture newModule(String packageName, String typeName, String entryName,
                                     String pathValue, String zipName) {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7f, packageName);
        Entry e = pkg.getOrCreate("", typeName, entryName);
        if (pathValue != null) e.setValueAsString(pathValue);
        table.refresh();
        ApkModule module = new ApkModule();
        module.setTableBlock(table);
        if (zipName != null) {
            module.getZipEntryMap().add(new ByteInputSource(
                    "PNG".getBytes(StandardCharsets.UTF_8), zipName));
        }
        return new Fixture(module, e);
    }

    private static Fixture newDemoModule() {
        return newModule("com.demo.app", "drawable", "ic_banner_hero",
                "res/drawable/ic_banner_hero.png", "res/drawable/ic_banner_hero.png");
    }

    private static ResGuardObfuscator.Options demoOptions() {
        ResGuardObfuscator.Options opts = new ResGuardObfuscator.Options();
        opts.resRootPrefix = "r";
        opts.customEntryPrefix = "x_";
        return opts;
    }

    private static String entryName(Entry e) {
        ResourceEntry resEntry = e.getResourceEntry();
        return resEntry != null ? resEntry.getName() : null;
    }

    @Test
    public void obfuscatesAndReverseDeobfuscatesArscAndPaths() {
        assertEquals("a", ResGuardObfuscator.encodeShortName(0));
        assertEquals("z", ResGuardObfuscator.encodeShortName(25));
        assertEquals("aa", ResGuardObfuscator.encodeShortName(26));

        Fixture fixture = newDemoModule();
        Entry e = fixture.entry;
        ResGuardObfuscator.ObfuscationReport report =
                ResGuardObfuscator.obfuscate(fixture.module, demoOptions());

        assertEquals(1, report.renamedEntries);
        assertEquals(1, report.renamedPaths);
        assertEquals("x_a", entryName(e));
        assertEquals("r/a/x_a.png", e.getValueAsString());
        assertNull(fixture.module.getZipEntryMap().getInputSource("res/drawable/ic_banner_hero.png"));
        assertNotNull(fixture.module.getZipEntryMap().getInputSource("r/a/x_a.png"));

        int restored = ResGuardObfuscator.deobfuscate(fixture.module, report.mappingText);
        assertTrue(restored >= 1);
        assertEquals("ic_banner_hero", entryName(e));
        assertEquals("res/drawable/ic_banner_hero.png", e.getValueAsString());
        assertNotNull(fixture.module.getZipEntryMap().getInputSource("res/drawable/ic_banner_hero.png"));
        assertNull(fixture.module.getZipEntryMap().getInputSource("r/a/x_a.png"));
    }

    @Test
    public void mappingRecordsPackageTypeOriginalAndExpectedObfuscatedName() {
        Fixture fixture = newDemoModule();
        ResGuardObfuscator.ObfuscationReport report =
                ResGuardObfuscator.obfuscate(fixture.module, demoOptions());

        ResGuardObfuscator.ParsedMapping parsed = ResGuardObfuscator.parseMapping(report.mappingText);
        assertEquals("mp-resguard-mapping-v2", parsed.format);
        assertTrue(parsed.provenancePackageNames.contains("com.demo.app"));
        ResGuardObfuscator.EntryMapping em = parsed.entriesById.get(fixture.entry.getResourceId());
        assertNotNull(em);
        assertEquals("com.demo.app", em.packageName);
        assertEquals("drawable", em.typeName);
        assertEquals("ic_banner_hero", em.originalName);
        assertEquals("x_a", em.obfuscatedName);
        assertEquals("ic_banner_hero",
                parsed.entryIdToOriginalName.get(fixture.entry.getResourceId()));
        assertEquals("res/drawable/ic_banner_hero.png", parsed.pathReverseMap.get("r/a/x_a.png"));
    }

    @Test
    public void rejectsMappingFromUnrelatedApkWithSameResourceIdButDifferentCurrentName() {
        Fixture source = newDemoModule();
        String mapping = ResGuardObfuscator.obfuscate(source.module, demoOptions()).mappingText;

        // Unrelated APK: same package id/type/resource id, but the resource currently
        // has its own original name instead of the expected obfuscated name.
        Fixture unrelated = newModule("com.demo.app", "drawable", "ic_other_thing",
                "res/drawable/ic_other_thing.png", "res/drawable/ic_other_thing.png");

        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.deobfuscate(unrelated.module, mapping));

        // Nothing was mutated.
        assertEquals("ic_other_thing", entryName(unrelated.entry));
        assertEquals("res/drawable/ic_other_thing.png", unrelated.entry.getValueAsString());
        assertNotNull(unrelated.module.getZipEntryMap()
                .getInputSource("res/drawable/ic_other_thing.png"));
    }

    @Test
    public void rejectsMappingFromApkWithDifferentPackageEvenWhenCurrentNameMatches() {
        Fixture source = newDemoModule();
        String mapping = ResGuardObfuscator.obfuscate(source.module, demoOptions()).mappingText;

        Fixture otherPackage = newModule("com.other.app", "drawable", "x_a",
                "r/a/x_a.png", "r/a/x_a.png");

        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.deobfuscate(otherPackage.module, mapping));
        assertEquals("x_a", entryName(otherPackage.entry));
        assertEquals("r/a/x_a.png", otherPackage.entry.getValueAsString());
        assertNotNull(otherPackage.module.getZipEntryMap().getInputSource("r/a/x_a.png"));
    }

    @Test
    public void rejectsMappingFromApkWithDifferentTypeEvenWhenCurrentNameMatches() {
        Fixture source = newDemoModule();
        String mapping = ResGuardObfuscator.obfuscate(source.module, demoOptions()).mappingText;

        Fixture otherType = newModule("com.demo.app", "string", "x_a",
                "r/a/x_a.png", "r/a/x_a.png");

        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.deobfuscate(otherType.module, mapping));
        assertEquals("x_a", entryName(otherType.entry));
    }

    @Test
    public void rejectsMappingWhoseObfuscatedPathIsAbsentFromApk() {
        Fixture fixture = newModule("com.demo.app", "drawable", "x_a",
                "r/a/x_a.png", "r/a/x_a.png");
        String mapping = "ENTRY 0x" + Integer.toHexString(fixture.entry.getResourceId())
                + " com.demo.app/drawable/ic_banner_hero -> x_a\n"
                + "PATH res/drawable/ic_banner_hero.png -> r/a/missing.png\n";

        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.deobfuscate(fixture.module, mapping));
        assertEquals("x_a", entryName(fixture.entry));
        assertEquals("r/a/x_a.png", fixture.entry.getValueAsString());
    }

    @Test
    public void rejectsRestoreThatWouldOverwriteUnrelatedZipEntry() {
        Fixture fixture = newDemoModule();
        String mapping = ResGuardObfuscator.obfuscate(fixture.module, demoOptions()).mappingText;
        // An unrelated file now occupies the path restore would move the entry onto.
        fixture.module.getZipEntryMap().add(new ByteInputSource(
                "OTHER".getBytes(StandardCharsets.UTF_8), "res/drawable/ic_banner_hero.png"));

        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.deobfuscate(fixture.module, mapping));
        assertEquals("x_a", entryName(fixture.entry));
        assertEquals("r/a/x_a.png", fixture.entry.getValueAsString());
        assertNotNull(fixture.module.getZipEntryMap().getInputSource("r/a/x_a.png"));
        assertNotNull(fixture.module.getZipEntryMap()
                .getInputSource("res/drawable/ic_banner_hero.png"));
    }

    @Test
    public void legacyMappingWithoutPackageProvenanceStillRestoresMatchingApk() {
        Fixture fixture = newDemoModule();
        String mapping = ResGuardObfuscator.obfuscate(fixture.module, demoOptions()).mappingText;

        StringBuilder legacy = new StringBuilder();
        for (String line : mapping.split("\n")) {
            if (line.startsWith("# format:") || line.startsWith("# package:")) continue;
            legacy.append(line.replace("com.demo.app/", "")).append('\n');
        }
        ResGuardObfuscator.ParsedMapping parsed = ResGuardObfuscator.parseMapping(legacy.toString());
        assertNull(parsed.format);
        assertTrue(parsed.provenancePackageNames.isEmpty());
        assertEquals(1, parsed.entriesById.size());
        assertNull(parsed.entriesById.values().iterator().next().packageName);

        int restored = ResGuardObfuscator.deobfuscate(fixture.module, legacy.toString());
        assertTrue(restored >= 1);
        assertEquals("ic_banner_hero", entryName(fixture.entry));
        assertEquals("res/drawable/ic_banner_hero.png", fixture.entry.getValueAsString());
    }

    @Test
    public void emptyMappingIsRejectedByDeobfuscateButParsesToEmpty() {
        assertTrue(ResGuardObfuscator.parseMapping(null).entriesById.isEmpty());
        assertTrue(ResGuardObfuscator.parseMapping("").pathReverseMap.isEmpty());

        Fixture fixture = newDemoModule();
        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.deobfuscate(fixture.module, ""));
        assertEquals("ic_banner_hero", entryName(fixture.entry));
    }

    @Test
    public void parseMappingRejectsUnsafePathsAndConflictingRecords() {
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH res/drawable/a.png -> ../evil.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH res/drawable/a.png -> r//x_a.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH res/drawable/a.png -> /r/a/x_a.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH assets/a.png -> r/a/x_a.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH res/drawable/a.png -> r\\a\\x_a.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH res/drawable/a.png -> r/a/x_a.png\n"
                        + "PATH res/drawable/b.png -> r/a/x_a.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "PATH res/drawable/a.png -> r/a/x_a.png\n"
                        + "PATH res/drawable/a.png -> r/a/x_b.png\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "ENTRY 0x7f020000 drawable/a -> x_a\n"
                        + "ENTRY 0x7f020000 drawable/b -> x_a\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "ENTRY 0xZZZZ drawable/a -> x_a\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "ENTRY 0x7f020000 drawable/a\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "BOGUS something\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "ENTRY 0x7f020000 drawable/a/b/c -> x_a\n"));
        assertThrows(IllegalArgumentException.class, () -> ResGuardObfuscator.parseMapping(
                "# package: com.demo.app\n"
                        + "ENTRY 0x7f020000 com.other.app/drawable/a -> x_a\n"));
    }

    @Test
    public void resRootPrefixValidation() {
        assertEquals("r", ResGuardObfuscator.validateResRootPrefix(null));
        assertEquals("r", ResGuardObfuscator.validateResRootPrefix(""));
        assertEquals("r", ResGuardObfuscator.validateResRootPrefix("  r  "));
        assertEquals("r/x-1", ResGuardObfuscator.validateResRootPrefix("r/x-1"));
        assertEquals("res_obf", ResGuardObfuscator.validateResRootPrefix("res_obf"));

        String[] invalid = {"../evil", "r/../evil", "/r", "r/", "r//x", "r\\x", "r x",
                "r:x", ".", "..", "r/.", "r/..", "r."};
        for (String bad : invalid) {
            assertThrows(IllegalArgumentException.class,
                    () -> ResGuardObfuscator.validateResRootPrefix(bad));
        }
    }

    @Test
    public void obfuscateRejectsUnsafePrefixAndEntryPrefixWithoutRenaming() {
        Fixture fixture = newDemoModule();
        ResGuardObfuscator.Options badRoot = demoOptions();
        badRoot.resRootPrefix = "../evil";
        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.obfuscate(fixture.module, badRoot));
        assertEquals("ic_banner_hero", entryName(fixture.entry));
        assertEquals("res/drawable/ic_banner_hero.png", fixture.entry.getValueAsString());

        ResGuardObfuscator.Options badEntryPrefix = demoOptions();
        badEntryPrefix.customEntryPrefix = "X_";
        assertThrows(IllegalArgumentException.class,
                () -> ResGuardObfuscator.obfuscate(fixture.module, badEntryPrefix));
        assertEquals("ic_banner_hero", entryName(fixture.entry));
    }

    @Test
    public void obfuscatesAndRestoresEveryConfigurationOfOneResource() {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7f, "com.demo.app");
        Entry e1 = pkg.getOrCreate("", "drawable", "ic_banner_hero");
        e1.setValueAsString("res/drawable/ic_banner_hero.png");
        Entry e2 = pkg.getOrCreate("-hdpi", "drawable", "ic_banner_hero");
        e2.setValueAsString("res/drawable-hdpi/ic_banner_hero.png");
        table.refresh();

        ApkModule module = new ApkModule();
        module.setTableBlock(table);
        module.getZipEntryMap().add(new ByteInputSource(
                "PNG".getBytes(StandardCharsets.UTF_8), "res/drawable/ic_banner_hero.png"));
        module.getZipEntryMap().add(new ByteInputSource(
                "PNG".getBytes(StandardCharsets.UTF_8), "res/drawable-hdpi/ic_banner_hero.png"));

        ResGuardObfuscator.ObfuscationReport report =
                ResGuardObfuscator.obfuscate(module, demoOptions());
        assertEquals(1, report.renamedEntries);
        assertEquals(2, report.renamedPaths);
        assertEquals("x_a", entryName(e1));
        assertEquals("x_a", entryName(e2));
        assertEquals("r/a/x_a.png", e1.getValueAsString());
        assertEquals("r/a-hdpi/x_a.png", e2.getValueAsString());

        int restored = ResGuardObfuscator.deobfuscate(module, report.mappingText);
        assertEquals(2, restored);
        assertEquals("ic_banner_hero", entryName(e1));
        assertEquals("ic_banner_hero", entryName(e2));
        assertEquals("res/drawable/ic_banner_hero.png", e1.getValueAsString());
        assertEquals("res/drawable-hdpi/ic_banner_hero.png", e2.getValueAsString());
        assertNotNull(module.getZipEntryMap().getInputSource("res/drawable/ic_banner_hero.png"));
        assertNotNull(module.getZipEntryMap().getInputSource("res/drawable-hdpi/ic_banner_hero.png"));
    }

    @Test
    public void parseMappingOfGeneratedMappingRoundTripsPathExactly() {
        Fixture fixture = newDemoModule();
        String mapping = ResGuardObfuscator.obfuscate(fixture.module, demoOptions()).mappingText;
        ResGuardObfuscator.ParsedMapping parsed = ResGuardObfuscator.parseMapping(mapping);
        assertFalse(parsed.pathReverseMap.isEmpty());
        assertEquals("res/drawable/ic_banner_hero.png", parsed.pathReverseMap.get("r/a/x_a.png"));
    }
}
