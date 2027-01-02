package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import io.github.abdu.ui.editor.EditorTasks;

public class EditorTasksTest {

    @Before
    @After
    public void resetQueue() {
        EditorTasks.clearPendingResultsForTest();
    }

    @Test
    public void pendingResultsDoNotOverwriteSameRequestCode() {
        EditorTasks.addPendingResultForTest("owner", 7);
        EditorTasks.addPendingResultForTest("owner", 7);
        EditorTasks.addPendingResultForTest("owner", 7);

        assertEquals(7, EditorTasks.getAndClearPendingResult().request);
        assertEquals(7, EditorTasks.getAndClearPendingResult().request);
        assertEquals(7, EditorTasks.getAndClearPendingResult().request);
        assertNull(EditorTasks.getAndClearPendingResult());
    }

    @Test
    public void pendingResultsDrainInCompletionOrder() {
        EditorTasks.addPendingResultForTest("owner", 11);
        EditorTasks.addPendingResultForTest("owner", 22);

        assertEquals(11, EditorTasks.getAndClearPendingResult().request);
        assertEquals(22, EditorTasks.getAndClearPendingResult().request);
        assertNull(EditorTasks.getAndClearPendingResult());
    }

    @Test
    public void peekLatestDoesNotRemoveAndSequenceRemovalIsExact() {
        EditorTasks.addPendingResultForTest("owner", 11);
        EditorTasks.addPendingResultForTest("owner", 22);
        EditorTasks.Result latest = EditorTasks.peekLatestPendingResult();
        assertEquals(22, latest.request);

        // Still queued after peek; remove by sequence only.
        assertEquals(22, EditorTasks.getAndClearPendingResult(latest.seq).request);
        assertNull(EditorTasks.getAndClearPendingResult(latest.seq));
        assertEquals(11, EditorTasks.getAndClearPendingResult().request);
        assertNull(EditorTasks.peekLatestPendingResult());
    }

    @Test
    public void pendingResultLookupByRequestRemovesMatchingEntry() {
        EditorTasks.addPendingResultForTest("owner", 11);
        EditorTasks.addPendingResultForTest("owner", 22);

        assertEquals(22, EditorTasks.getAndClearPendingResult(22).request);
        assertEquals(11, EditorTasks.getAndClearPendingResult().request);
        assertNull(EditorTasks.getAndClearPendingResult(22));
    }
}
