package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.domain.apk.StagedEntryRules;

public class StagedEntryRulesTest {

    private static ArchiveBrowseUtil.RawEntry file(String path) {
        return new ArchiveBrowseUtil.RawEntry(path, false, 10L, 0L);
    }

    private static ArchiveBrowseUtil.RawEntry dir(String path) {
        return new ArchiveBrowseUtil.RawEntry(path, true, 0L, 0L);
    }

    // --- hasBaseEntry (original: ApkResultHandler#hasBaseEntry, lines 402-411) ---

    @Test
    public void hasBaseEntryExactMatchIsTrue() {
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("res/values/strings.xml")), "res/values/strings.xml"));
    }

    @Test
    public void hasBaseEntryBackslashVsSlashNormalizes() {
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("res\\values\\strings.xml")), "res/values/strings.xml"));
    }

    @Test
    public void hasBaseEntryLeadingSlashNormalizes() {
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("/classes.dex")), "classes.dex"));
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("classes.dex")), "/classes.dex"));
    }

    @Test
    public void hasBaseEntryTrailingSlashNormalizes() {
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("res/values/")), "res/values"));
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("res/values")), "res/values/"));
    }

    @Test
    public void hasBaseEntryDirectoryEntryIsIgnored() {
        assertFalse(StagedEntryRules.hasBaseEntry(
                Arrays.asList(dir("res/")), "res"));
    }

    @Test
    public void hasBaseEntryNullElementSkippedWithoutNpe() {
        assertTrue(StagedEntryRules.hasBaseEntry(
                Arrays.asList(null, file("classes.dex")), "classes.dex"));
        assertFalse(StagedEntryRules.hasBaseEntry(
                Arrays.asList((ArchiveBrowseUtil.RawEntry) null), "classes.dex"));
    }

    @Test
    public void hasBaseEntryEmptyListIsFalse() {
        assertFalse(StagedEntryRules.hasBaseEntry(
                Collections.<ArchiveBrowseUtil.RawEntry>emptyList(), "classes.dex"));
    }

    @Test
    public void hasBaseEntryCaseMismatchIsFalse() {
        assertFalse(StagedEntryRules.hasBaseEntry(
                Arrays.asList(file("Classes.DEX")), "classes.dex"));
    }
}