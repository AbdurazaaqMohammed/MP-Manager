package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;
import org.junit.Assert;

import java.util.HashSet;
import java.util.Set;

/**
 * JUnit4 tests for {@link OperationConfirmRules}.
 *
 * <p>Every assertion is hand-calculated from the corresponding method in
 * {@code FileOperationsHelper} (lines 1961, 2203, 1482).</p>
 */
public class OperationConfirmRulesTest {

    private final OperationConfirmRules rules = OperationConfirmRules.defaultInstance;

    // ================================================================
    // shouldStageAdd -- original line 1961
    // ================================================================

    @Test
    public void shouldStageAdd_skipAll_noExisting_returnsTrue() {
        // UPDATE_MODE_SKIP_ALL + no entry → stage.
        Assert.assertTrue(rules.shouldStageAdd(false, -1, 100, OperationConfirmRules.UPDATE_MODE_SKIP_ALL));
    }

    @Test
    public void shouldStageAdd_skipAll_existing_returnsFalse() {
        // UPDATE_MODE_SKIP_ALL + entry present → do not stage.
        Assert.assertFalse(rules.shouldStageAdd(true, 100, 200, OperationConfirmRules.UPDATE_MODE_SKIP_ALL));
    }

    @Test
    public void shouldStageAdd_updateAndReplace_newerSource_returnsTrue() {
        // UPDATE_AND_REPLACE + source newer → stage.
        Assert.assertTrue(rules.shouldStageAdd(true, 100, 200, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE));
    }

    @Test
    public void shouldStageAdd_updateAndReplace_olderSource_returnsFalse() {
        // UPDATE_AND_REPLACE + source older → do not stage.
        Assert.assertFalse(rules.shouldStageAdd(true, 200, 100, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE));
    }

    @Test
    public void shouldStageAdd_updateAndReplace_sameTime_returnsFalse() {
        // UPDATE_AND_REPLACE + same time (source must be *strictly* newer).
        Assert.assertFalse(rules.shouldStageAdd(true, 100, 100, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE));
    }

    @Test
    public void shouldStageAdd_updateAndReplace_noExisting_returnsTrue() {
        // UPDATE_AND_REPLACE + no entry → stage.
        Assert.assertTrue(rules.shouldStageAdd(false, -1, 100, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE));
    }

    @Test
    public void shouldStageAdd_replaceAll_noExisting_returnsTrue() {
        // REPLACE_ALL + no entry → stage.
        Assert.assertTrue(rules.shouldStageAdd(false, -1, 100, OperationConfirmRules.UPDATE_MODE_REPLACE_ALL));
    }

    @Test
    public void shouldStageAdd_replaceAll_existing_returnsTrue() {
        // REPLACE_ALL + entry present → still stage.
        Assert.assertTrue(rules.shouldStageAdd(true, 100, 200, OperationConfirmRules.UPDATE_MODE_REPLACE_ALL));
    }

    // ================================================================
    // shouldAdd -- original line 2203
    // ================================================================

    @Test
    public void shouldAdd_skipAll_noExisting_returnsTrue() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertTrue(rules.shouldAdd(false, -1, 100, OperationConfirmRules.UPDATE_MODE_SKIP_ALL, toRemove));
        Assert.assertTrue(toRemove.isEmpty());
    }

    @Test
    public void shouldAdd_skipAll_existing_returnsFalse() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertFalse(rules.shouldAdd(true, 100, 200, OperationConfirmRules.UPDATE_MODE_SKIP_ALL, toRemove));
        Assert.assertTrue(toRemove.isEmpty());
    }

    @Test
    public void shouldAdd_updateAndReplace_newerSource_returnsTrue() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertTrue(rules.shouldAdd(true, 100, 200, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE, toRemove));
        Assert.assertEquals(1, toRemove.size());
    }

    @Test
    public void shouldAdd_updateAndReplace_olderSource_returnsFalse() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertFalse(rules.shouldAdd(true, 200, 100, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE, toRemove));
        Assert.assertTrue(toRemove.isEmpty());
    }

    @Test
    public void shouldAdd_updateAndReplace_sameTime_returnsFalse() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertFalse(rules.shouldAdd(true, 100, 100, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE, toRemove));
        Assert.assertTrue(toRemove.isEmpty());
    }

    @Test
    public void shouldAdd_updateAndReplace_noExisting_returnsTrue() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertTrue(rules.shouldAdd(false, -1, 100, OperationConfirmRules.UPDATE_MODE_UPDATE_AND_REPLACE, toRemove));
        Assert.assertTrue(toRemove.isEmpty());
    }

    @Test
    public void shouldAdd_replaceAll_noExisting_returnsTrue() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertTrue(rules.shouldAdd(false, -1, 100, OperationConfirmRules.UPDATE_MODE_REPLACE_ALL, toRemove));
        Assert.assertTrue(toRemove.isEmpty());
    }

    @Test
    public void shouldAdd_replaceAll_existing_returnsTrue() {
        Set<String> toRemove = new HashSet<>();
        Assert.assertTrue(rules.shouldAdd(true, 100, 200, OperationConfirmRules.UPDATE_MODE_REPLACE_ALL, toRemove));
        Assert.assertEquals(1, toRemove.size());
    }

    // ================================================================
    // resolveDestination -- original line 1482
    // ================================================================

    @Test
    public void resolveDestination_skip_returnsNull() {
        Assert.assertNull(rules.resolveDestination(OperationConfirmRules.ACTION_SKIP, "file.txt", "/dest"));
    }

    @Test
    public void resolveDestination_keepBoth_returnsDuplicateName() {
        String result = rules.resolveDestination(OperationConfirmRules.ACTION_KEEP_BOTH, "report.pdf", "/dest");
        Assert.assertTrue(result.contains("/"));
        Assert.assertTrue(result.contains("report (1).pdf"));
    }

    @Test
    public void resolveDestination_replace_returnsSourceName() {
        String result = rules.resolveDestination(OperationConfirmRules.ACTION_REPLACE, "file.txt", "/dest");
        Assert.assertEquals("/dest/file.txt", result);
    }

    @Test
    public void resolveDestination_unknownAction_defaultsToReplace() {
        // Action value 99 is not a named constant; switch falls to default.
        String result = rules.resolveDestination(99, "file.txt", "/dest");
        Assert.assertEquals("/dest/file.txt", result);
    }

    // ================================================================
    // getDuplicateName -- supporting decision helper
    // ================================================================

    @Test
    public void getDuplicateName_withExtension() {
        Assert.assertEquals("file (1).txt", rules.getDuplicateName("file.txt"));
    }

    @Test
    public void getDuplicateName_withoutExtension() {
        Assert.assertEquals("file (1)", rules.getDuplicateName("file"));
    }
}
