package io.github.abdurazaaqmohammed.domain.io;

import static org.junit.Assert.assertEquals;

import io.github.abdu.domain.files.ZipEntryInfo;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import io.github.abdu.domain.io.RenamePlan;
import io.github.abdu.domain.io.RenameRules;

public class RenameRulesTest {

    @Test
    public void literalReplace() {
        assertEquals("img.jpg",
                RenameRules.applyFindReplace("photo.jpg", "photo", "img", false, true, null));
    }

    @Test
    public void regexCaseInsensitive() {
        Pattern compiled = Pattern.compile("img_(\\d+)", Pattern.CASE_INSENSITIVE);
        assertEquals("shot_1234.jpg",
                RenameRules.applyFindReplace("IMG_1234.jpg", "img_(\\d+)", "shot_$1", true, false, compiled));
    }

    @Test
    public void emptyFindIsIdentity() {
        assertEquals("a.txt",
                RenameRules.applyFindReplace("a.txt", "", "x", false, true, null));
    }

    @Test
    public void dialogDefaults() {
        List<Object> items = new ArrayList<>();
        items.add(new File("a.txt"));
        items.add(new File("b.txt"));
        List<RenamePlan> plans = RenameRules.buildPlans(items, "{P}{S}", "a", "x", false, true, null);
        assertEquals(2, plans.size());
        assertEquals("x.txt", plans.get(0).newName);
        assertEquals("b.txt", plans.get(1).newName);
    }

    @Test
    public void paddedZeroToken() {
        assertEquals("photo_02.jpg",
                RenameRules.applyRenameTemplate("{P}_{z0}", "photo.jpg", 2, 0, 10));
    }

    @Test
    public void prefixSuffixTokens() {
        assertEquals("a.txt",
                RenameRules.applyRenameTemplate("{P}{S}", "a.txt", 0, 0, 1));
    }

    @Test
    public void plainNumberToken() {
        assertEquals("3",
                RenameRules.applyRenameTemplate("{3}", "a.txt", 0, 0, 1));
    }

    @Test
    public void tokenVariants() {
        assertEquals(0, RenameRules.extractStartNumber("{z0}"));
        assertEquals(5, RenameRules.extractStartNumber("{5}"));
        assertEquals(0, RenameRules.extractStartNumber("{P}{S}"));
    }

    @Test
    public void dirEntryKeyedSlashTerminated() {
        assertEquals("res/drawable/", RenameRules.splitParentPath("res/drawable/layout"));
        assertEquals("res/drawable/layout/",
                RenameRules.joinEntryPath("res/drawable/", "layout", true));
    }

    @Test
    public void fileAndZipEntry() {
        assertEquals("a.bin", RenameRules.itemNameOf(new File("/x/y/a.bin")));
        ZipEntryInfo ze = new ZipEntryInfo("entry.bin", "dir/entry.bin", false, 0L, 0L, null);
        assertEquals("entry.bin", RenameRules.itemNameOf(ze));
    }
}