package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.files.FileSearchDialogChrome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Regressions for localized search dialog toggle formatting. */
public class FileSearchToggleLabelTest {

    @Test
    public void keepsLocalizedLabelAndTogglesChevron() {
        assertEquals("高级搜索 ▼", FileSearchDialogChrome.formatAdvancedToggleLabel("高级搜索", false));
        assertEquals("高级搜索 ▲", FileSearchDialogChrome.formatAdvancedToggleLabel("高级搜索", true));
        assertEquals("بحث متقدم ▼", FileSearchDialogChrome.formatAdvancedToggleLabel("بحث متقدم", false));
        assertEquals(" ▼", FileSearchDialogChrome.formatAdvancedToggleLabel(null, false));
    }
}
