package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.files.FileGlobRules;

/** Unit tests for FileGlobRules. Every case was checked against the implementation. */
public class FileGlobRulesTest {

    // normalizeQuery: original lines 1625, 2347, 2963.

    @Test
    public void normalizeQuery_nullBecomesEmpty() {
        Assert.assertEquals("", FileGlobRules.defaultInstance.normalizeQuery(null));
    }

    @Test
    public void normalizeQuery_trimsAndLowercases() {
        Assert.assertEquals("abc", FileGlobRules.defaultInstance.normalizeQuery("  AbC  "));
    }

    @Test
    public void normalizeQuery_emptyStaysEmpty() {
        Assert.assertEquals("", FileGlobRules.defaultInstance.normalizeQuery(""));
    }

    @Test
    public void normalizeQuery_keepsInnerSpaces() {
        Assert.assertEquals("a b", FileGlobRules.defaultInstance.normalizeQuery(" A B "));
    }

    // isWildcardQuery: original lines 1043, 2993.

    @Test
    public void isWildcardQuery_nullIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isWildcardQuery(null));
    }

    @Test
    public void isWildcardQuery_emptyIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isWildcardQuery(""));
    }

    @Test
    public void isWildcardQuery_starIsTrue() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isWildcardQuery("*.txt"));
    }

    @Test
    public void isWildcardQuery_questionIsTrue() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isWildcardQuery("a?.txt"));
    }

    @Test
    public void isWildcardQuery_plainTextIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isWildcardQuery("report"));
    }

    @Test
    public void isWildcardQuery_upperCaseStarIsTrue() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isWildcardQuery("*.TXT"));
    }

    // matchesAny: original lines 1631-1632, 2350-2351, 2966-2967.

    @Test
    public void matchesAny_emptyQueryMatchesAll() {
        Assert.assertTrue(FileGlobRules.defaultInstance.matchesAny("", new String[]{"anything"}));
    }

    @Test
    public void matchesAny_nullQueryMatchesAll() {
        Assert.assertTrue(FileGlobRules.defaultInstance.matchesAny(null, new String[]{"x"}));
    }

    @Test
    public void matchesAny_isCaseInsensitive() {
        Assert.assertTrue(FileGlobRules.defaultInstance.matchesAny("FILE", new String[]{"my file.txt"}));
    }

    @Test
    public void matchesAny_noMatchReturnsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.matchesAny("zzz", new String[]{"abc"}));
    }

    @Test
    public void matchesAny_nullCandidatesReturnsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.matchesAny("b", null));
    }

    @Test
    public void matchesAny_skipsNullCandidate() {
        Assert.assertTrue(FileGlobRules.defaultInstance.matchesAny("b", new String[]{null, "abc"}));
    }

    @Test
    public void matchesAny_emptyArrayReturnsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.matchesAny("x", new String[0]));
    }

    // isArchiveFileName: original lines 3004-3005.

    @Test
    public void isArchiveFileName_apkSuffixIsTrue() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isArchiveFileName("app.apk"));
    }

    @Test
    public void isArchiveFileName_upperCaseZipIsTrue() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isArchiveFileName("BACKUP.ZIP"));
    }

    @Test
    public void isArchiveFileName_otherSuffixIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isArchiveFileName("notes.txt"));
    }

    @Test
    public void isArchiveFileName_nullIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isArchiveFileName(null));
    }

    @Test
    public void isArchiveFileName_emptyIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isArchiveFileName(""));
    }

    @Test
    public void isArchiveFileName_apkWithoutDotIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isArchiveFileName("xapk"));
    }

    // isDistinctEntryPath: original line 3006.

    @Test
    public void isDistinctEntryPath_distinctPathIsTrue() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isDistinctEntryPath("dir/a.txt", "a.txt"));
    }

    @Test
    public void isDistinctEntryPath_nullPathIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isDistinctEntryPath(null, "a.txt"));
    }

    @Test
    public void isDistinctEntryPath_emptyPathIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isDistinctEntryPath("", "a.txt"));
    }

    @Test
    public void isDistinctEntryPath_sameNameIsFalse() {
        Assert.assertFalse(FileGlobRules.defaultInstance.isDistinctEntryPath("a.txt", "a.txt"));
    }

    @Test
    public void isDistinctEntryPath_compareIsCaseSensitive() {
        Assert.assertTrue(FileGlobRules.defaultInstance.isDistinctEntryPath("A.txt", "a.txt"));
    }
}
