package io.github.abdurazaaqmohammed.domain.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.translation.TranslationPlaceholderChecker.CheckReport;
import io.github.abdurazaaqmohammed.domain.translation.TranslationPlaceholderChecker.Issue;
import io.github.abdurazaaqmohammed.domain.translation.TranslationPlaceholderChecker.IssueKind;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import io.github.abdurazaaqmohammed.domain.translation.TranslationPlaceholderChecker;

/**
 * Pure-Java tests for TranslationPlaceholderChecker: printf specifier counting,
 * Chinese full-width symbol detection, whitespace errors, and safe auto-fix.
 */
public class TranslationPlaceholderCheckerTest {

    @Test
    public void reorderedValidPlaceholdersAndEscapedPercentPassCleanly() {
        assertNull(TranslationPlaceholderChecker.inspect(
                "Copy %1$s (%2$d files)",
                "نسخ %2$d ملف من %1$s"));
        assertNull(TranslationPlaceholderChecker.inspect(
                "100%% ready for %s",
                "جاهز بنسبة 100%% لـ %s"));
        assertEquals(Map.of("%s", 1),
                TranslationPlaceholderChecker.countPlaceholders("100%% ready %%%s"));
    }

    @Test
    public void detectsFullWidthChineseSymbolsAndAutoFixesSafely() {
        Issue issue = TranslationPlaceholderChecker.inspect(
                "Found %1$d items in %2$s",
                "找到 ％1＄d 个项目，位于 ％2￥s");
        assertNotNull(issue);
        assertTrue(issue.kinds.contains(IssueKind.FULL_WIDTH_SYMBOL));
        assertTrue(issue.kinds.contains(IssueKind.PLACEHOLDER_MISMATCH));
        assertTrue(issue.autoFixable);
        assertEquals("找到 %1$d 个项目，位于 %2$s", issue.suggestedFix);

        Issue fullWidthDigits = TranslationPlaceholderChecker.inspect(
                "Progress %1$d",
                "进度 ％１＄ｄ");
        assertNotNull(fullWidthDigits);
        assertTrue(fullWidthDigits.autoFixable);
        assertEquals("进度 %1$d", fullWidthDigits.suggestedFix);
    }

    @Test
    public void preservesNormalCurrencyAndDetectsBrokenWhitespace() {
        assertNull(TranslationPlaceholderChecker.inspect(
                "Price: ¥100",
                "价格￥100"));
        assertFalse(TranslationPlaceholderChecker.hasFullWidthPlaceholder("价格￥100"));

        Issue spaced = TranslationPlaceholderChecker.inspect(
                "Hello %1$s",
                "你好 % 1 $ s");
        assertNotNull(spaced);
        assertTrue(spaced.kinds.contains(IssueKind.BROKEN_WHITESPACE));
        assertTrue(spaced.autoFixable);
        assertEquals("你好 %1$s", spaced.suggestedFix);
    }

    @Test
    public void repairsUppercaseInvalidSpecifierFromMatchingOriginal() {
        Issue issue = TranslationPlaceholderChecker.inspect("Count %1$d", "数量 %1$D");
        assertNotNull(issue);
        assertTrue(issue.autoFixable);
        assertEquals("数量 %1$d", issue.suggestedFix);
    }

    @Test
    public void checkAllReportsNonAutoFixableMissingPlaceholderAndAppliesFixes() {
        Map<String, String> translations = new LinkedHashMap<>();
        translations.put("File %s", "文件 ％s");
        translations.put("Count %1$d", "数量");
        translations.put("OK", "确定");

        CheckReport report = TranslationPlaceholderChecker.checkAll(
                Arrays.asList("File %s", "Count %1$d", "OK"),
                translations);
        assertEquals(2, report.issues.size());
        assertEquals(1, report.autoFixableCount());
        assertEquals(Map.of("File %s", "文件 %s"), report.autoFixes());
        assertTrue(report.errorOriginals().contains("File %s"));
        assertTrue(report.errorOriginals().contains("Count %1$d"));
        assertFalse(report.errorOriginals().contains("OK"));
    }
}
