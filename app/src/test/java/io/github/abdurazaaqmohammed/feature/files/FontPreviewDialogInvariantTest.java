package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.feature.files.FontMetricsHelper;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.files.FileOpener;
import io.github.abdu.util.misc.AppExecutors;

/**
 * Source-level invariants for the font-preview dialog after the Wave C
 * FileOpener theming migration: the dialog must keep main's builder-context /
 * MpFields / AppFont / theme wiring while grafting PR148's off-thread SFNT
 * parsing, localized strings, and shared Material size slider.
 */
public class FontPreviewDialogInvariantTest {

    private static final String FILE_VIEWERS =
            "mp-ui/src/main/java/io/github/abdu/ui/files/FileOpenerViewers.java";
    private static final String FILE_TOOL_DIALOGS =
            "mp-ui/src/main/java/io/github/abdu/ui/files/FileOpenerToolDialogs.java";
    private static final String FONT_PREVIEW_STRINGS =
            "mp-ui/src/main/res/values/strings_font_preview.xml";

    @Test
    public void fontPreviewParsesTypefaceAndSfntOffUiThread() throws Exception {
        String source = readRepoText(FILE_VIEWERS);
        String preview = segment(source, "void showFontPreview(",
                "private static void showFontPreviewDialog(");

        assertTrue("Typeface parsing must run on the IO executor",
                preview.contains("AppExecutors.io().execute"));
        assertTrue("Typeface must be created from file off the UI thread",
                preview.contains("Typeface.createFromFile(readable)"));
        assertTrue("SFNT metrics must be read off the UI thread",
                preview.contains("FontMetricsHelper.readSfntInfo(readable)"));
        assertTrue("Dialog must be built back on the UI thread",
                preview.contains("AppExecutors.runOnUiIfAlive"));
        assertTrue("Dialog building must be delegated to showFontPreviewDialog",
                preview.contains("showFontPreviewDialog(opener, readable, fileName, tf, sfnt)"));
    }

    @Test
    public void fontPreviewDialogKeepsBuilderContextThemeAndSharedFields() throws Exception {
        String source = readRepoText(FILE_VIEWERS);
        String dialog = segment(source, "private static void showFontPreviewDialog(",
                "private static String buildFontMetaText(");

        assertTrue("Dialog views must use the builder context",
                dialog.contains("dialogUtil.getDialogBuilder()"));
        assertTrue("Dialog views must use the builder context",
                dialog.contains("Context dialogContext = builder.getContext()"));
        assertTrue("Sample text color must come from ThemeRegistry onSurface",
                dialog.contains("ThemeRegistry.onSurfaceColor(dialogContext"));
        assertTrue("Elevated surface must come from ThemeRegistry",
                dialog.contains("ThemeRegistry.elevatedSurfaceColor(dialogContext)"));
        assertTrue("Custom text must use the shared outlined MpFields field",
                dialog.contains("MpFields.outlinedText(dialogContext"));
        assertTrue("Preview size must use the shared Material integer slider (10sp..46sp, start 20sp)",
                dialog.contains("MpFields.integerSlider(dialogContext, 10, 46, 20"));
        assertTrue("Meta text must keep the app font",
                dialog.contains("AppFont.applyTo(meta)"));
        assertFalse("Font preview must not use the platform SeekBar",
                dialog.contains("SeekBar"));
        assertFalse("Font preview must not hardcode the sample text",
                dialog.contains("The quick brown fox"));
        assertFalse("Font preview must not hardcode the custom-text hint",
                dialog.contains("Type custom text here"));
    }

    @Test
    public void fontPreviewUsesLocalizedMetricsStrings() throws Exception {
        String source = readRepoText(FILE_VIEWERS);
        String dialog = segment(source, "private static void showFontPreviewDialog(",
                "void showPdfViewer(");

        assertTrue("Hint must be localized", dialog.contains("R.string.font_preview_custom_hint"));
        assertTrue("Sample must be localized", dialog.contains("R.string.font_preview_sample"));
        assertTrue("Paint metrics must be localized", dialog.contains("R.string.font_metrics_paint"));
        assertTrue("SFNT metrics must be localized", dialog.contains("R.string.font_metrics_sfnt"));

        String strings = readRepoText(FONT_PREVIEW_STRINGS);
        assertTrue(strings.contains("font_preview_custom_hint"));
        assertTrue(strings.contains("font_preview_sample"));
        assertTrue(strings.contains("font_metrics_paint"));
        assertTrue(strings.contains("font_metrics_sfnt"));
    }

    @Test
    public void shellScriptDialogKeepsWaveCTheming() throws Exception {
        String source = readRepoText(FILE_TOOL_DIALOGS);
        String shell = segment(source, "void showShellScriptDialog(",
                "void importSignature(");

        assertTrue("Shell dialog must keep builder context", shell.contains("builder.getContext()"));
        assertTrue("Shell dialog must keep the shared Material check box",
                shell.contains("MpFields.checkBox(dialogContext"));
        assertTrue("Shell dialog must keep MaterialCheckBox",
                shell.contains("MaterialCheckBox rootBox"));
    }

    private static String segment(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        assertTrue("Missing start marker: " + startMarker, start >= 0);
        int end = source.indexOf(endMarker, start + startMarker.length());
        assertTrue("Missing end marker: " + endMarker, end > start);
        return source.substring(start, end);
    }

    private static File locateRepoFile(String relativePath) {
        File direct = new File(relativePath);
        if (direct.exists()) return direct;
        File fromModule = new File("..", relativePath);
        if (fromModule.exists()) return fromModule;
        // Walk up from the working directory (unit tests may run from app/ or repo root).
        File dir = new File(".").getAbsoluteFile();
        for (int depth = 0; depth < 6 && dir != null; depth++) {
            File candidate = new File(dir, relativePath);
            if (candidate.exists()) return candidate;
            dir = dir.getParentFile();
        }
        throw new AssertionError("Cannot locate " + relativePath
                + " from " + new File(".").getAbsolutePath());
    }

    private static String readRepoText(String relativePath) throws Exception {
        return new String(Files.readAllBytes(locateRepoFile(relativePath).toPath()),
                StandardCharsets.UTF_8);
    }
}
