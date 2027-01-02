package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.files.FileGlobRules;

/**
 * Behavior tests for FileGlobRules. Pure domain logic, no Android types.
 * Covers wildcard queries, archive name detection, and path-de-dup boundaries.
 */
public class FileGlobRulesBehaviorTest {

    // --- Wildcard query: star + file extension pattern ---

    /**
     * A star glob "*.apk" is a wildcard query. The rule returns true
     * so the caller can switch to glob-matching instead of plain contains.
     */
    @Test
    public void wildcardQuery_starExtensionPattern() {
        Assert.assertTrue(
            FileGlobRules.defaultInstance.isWildcardQuery("*.apk")
        );
    }

    // --- Archive name: case-insensitive .apk detection ---

    /**
     * A file ending in .apk is an archive. The check is case-insensitive,
     * so .APK and .Apk also match.
     */
    @Test
    public void archiveName_upperCaseApkIsArchive() {
        Assert.assertTrue(
            FileGlobRules.defaultInstance.isArchiveFileName("app.APK")
        );
    }

    // --- Path de-dup: equal path and name means not distinct ---

    /**
     * When the entry path equals the file name exactly (case-sensitive),
     * the path provides no extra information, so de-dup does not apply.
     */
    @Test
    public void pathDedup_equalPathAndNameIsNotDistinct() {
        Assert.assertFalse(
            FileGlobRules.defaultInstance.isDistinctEntryPath("report.txt", "report.txt")
        );
    }

    // --- Path de-dup: directory prefix makes the path distinct ---

    /**
     * When the entry path has a directory prefix the path differs from
     * the name. De-dup fires because the path carries extra info.
     */
    @Test
    public void pathDedup_directoryPrefixIsDistinct() {
        Assert.assertTrue(
            FileGlobRules.defaultInstance.isDistinctEntryPath("docs/report.txt", "report.txt")
        );
    }

    // --- Wildcard query: question mark single-character match marker ---

    /**
     * The question mark acts as a single-character wildcard. It is still
     * a wildcard query even when it matches a real single-char filename.
     */
    @Test
    public void wildcardQuery_questionMarkIsWildcard() {
        Assert.assertTrue(
            FileGlobRules.defaultInstance.isWildcardQuery("a?")
        );
    }
}
