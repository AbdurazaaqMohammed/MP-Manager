package io.github.abdurazaaqmohammed.domain.compare.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import io.github.abdu.domain.compare.core.LineFilterMode;
import io.github.abdu.domain.compare.core.LineIgnoreMode;
import io.github.abdu.domain.compare.zip.ZipDiffItem;
import io.github.abdu.domain.compare.zip.ZipFilterMode;
import io.github.abdu.domain.compare.rules.CompareRulesImpl;

/** TESTGAP-CompareRulesImpl card: type/sanitize rules + zip filter. */
public class CompareRulesImplTest {

    private final CompareRulesImpl rules = new CompareRulesImpl();

    @Test
    public void type_name_and_sanitize_rules() {
        assertEquals("", rules.displayName(null));
        assertEquals("com/example/App", rules.displayName("Lcom/example/App;"));
        assertEquals("res/values", rules.displayName("res/values"));
        assertEquals("com/example/App", rules.entryPathForClass("Lcom/example/App;"));
        assertEquals("", rules.entryPathForClass(null));
        assertEquals("a_b_c_d", rules.sanitizeFileName("a/b:c*d"));
        assertEquals("", rules.sanitizeFileName(null));
        assertEquals("compare_dex_export", rules.exportPreferenceKey(false));
        assertEquals("compare_arsc_export", rules.exportPreferenceKey(true));
    }

    @Test
    public void mode_parse_and_zip_filter() {
        assertEquals(LineIgnoreMode.TRIM, rules.parseLineIgnoreMode("TRIM", LineIgnoreMode.NONE));
        assertEquals(LineIgnoreMode.NONE, rules.parseLineIgnoreMode(null, LineIgnoreMode.NONE));
        assertEquals(LineIgnoreMode.NONE, rules.parseLineIgnoreMode("BOGUS", LineIgnoreMode.NONE));
        assertEquals(LineFilterMode.DIFFERENT, rules.parseLineFilterMode("DIFFERENT", LineFilterMode.ALL));
        assertEquals(LineFilterMode.ALL, rules.parseLineFilterMode("BOGUS", LineFilterMode.ALL));

        List<ZipDiffItem> items = Arrays.asList(
                new ZipDiffItem("res/a.xml", ZipDiffItem.Status.MODIFIED, 10, 12),
                new ZipDiffItem("smali/B.smali", ZipDiffItem.Status.ADDED, 1, 2),
                new ZipDiffItem("assets/c.txt", ZipDiffItem.Status.REMOVED, 3, 0));
        assertEquals(3, rules.filterZipItems(items, ZipFilterMode.ALL, null).size());
        List<ZipDiffItem> modified = rules.filterZipItems(items, ZipFilterMode.MODIFIED, null);
        assertEquals(1, modified.size());
        assertEquals("res/a.xml", modified.get(0).fileName);
        assertEquals(1, rules.filterZipItems(items, ZipFilterMode.MODIFIED, "RES").size());
        assertTrue(rules.filterZipItems(null, ZipFilterMode.ALL, "x").isEmpty());
    }
}