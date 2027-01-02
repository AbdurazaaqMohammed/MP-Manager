package io.github.abdu.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.ui.files.FileMenuOrder;

/**
 * Verifies the default 2-column context-menu pairing of Extract directly
 * beneath Properties with Sign file directly to its right, including migration
 * of saved orders that predate Sign file.
 */
public class FileMenuOrderSignSlotTest {

    @Test
    public void extractSitsDirectlyUnderPropertiesAndPairedWithSignFile() {
        List<String> order = Arrays.asList(FileMenuOrder.DEFAULT_ORDER);
        assertEquals(Arrays.asList(
                FileMenuOrder.COPY, FileMenuOrder.MOVE,
                FileMenuOrder.DELETE, FileMenuOrder.RENAME,
                FileMenuOrder.TOOLS, FileMenuOrder.COMPRESS,
                FileMenuOrder.PROPERTIES, FileMenuOrder.SHARE,
                FileMenuOrder.EXTRACT, FileMenuOrder.SIGN_FILE,
                FileMenuOrder.OPEN_WITH, FileMenuOrder.BOOKMARK
        ), order.subList(0, 12));

        int propsIdx = order.indexOf(FileMenuOrder.PROPERTIES);
        int extractIdx = order.indexOf(FileMenuOrder.EXTRACT);
        int signIdx = order.indexOf(FileMenuOrder.SIGN_FILE);

        assertTrue(propsIdx >= 0);
        assertEquals("PROPERTIES should sit in left column", 0, propsIdx % 2);
        assertEquals("EXTRACT should sit directly beneath PROPERTIES in 2-col grid",
                propsIdx + 2, extractIdx);
        assertEquals("SIGN_FILE should sit beside EXTRACT in the same row",
                extractIdx + 1, signIdx);
    }

    @Test
    public void savedOrderPredatingSignFilePlacesExtractAndSignFileInRow5() {
        List<String> legacy = new ArrayList<>(Arrays.asList(
                FileMenuOrder.COPY, FileMenuOrder.MOVE,
                FileMenuOrder.DELETE, FileMenuOrder.RENAME,
                FileMenuOrder.TOOLS, FileMenuOrder.COMPRESS,
                FileMenuOrder.PROPERTIES, FileMenuOrder.SHARE,
                FileMenuOrder.OPEN_WITH, FileMenuOrder.BOOKMARK,
                FileMenuOrder.BATCH_CHMOD, FileMenuOrder.CHECK,
                FileMenuOrder.EXTRACT
        ));

        FileMenuOrder.ensureExtractAndSignSlot(legacy);

        assertEquals(Arrays.asList(
                FileMenuOrder.COPY, FileMenuOrder.MOVE,
                FileMenuOrder.DELETE, FileMenuOrder.RENAME,
                FileMenuOrder.TOOLS, FileMenuOrder.COMPRESS,
                FileMenuOrder.PROPERTIES, FileMenuOrder.SHARE,
                FileMenuOrder.EXTRACT, FileMenuOrder.SIGN_FILE,
                FileMenuOrder.OPEN_WITH, FileMenuOrder.BOOKMARK,
                FileMenuOrder.BATCH_CHMOD, FileMenuOrder.CHECK
        ), legacy);

        // Idempotent on subsequent loads
        FileMenuOrder.ensureExtractAndSignSlot(legacy);
        assertEquals(14, legacy.size());
    }
}
