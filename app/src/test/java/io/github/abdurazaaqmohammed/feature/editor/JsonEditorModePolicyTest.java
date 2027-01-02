package io.github.abdurazaaqmohammed.feature.editor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.feature.editor.JsonEditorModePolicy;

public class JsonEditorModePolicyTest {

    @Test
    public void scopeOrExtensionStillDetectJson() {
        assertTrue(JsonEditorModePolicy.isJson(false, false, "source.json", null, null, null));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, "data.json", null, null));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, null, "trace.har", null));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, "data.geojson", null, null));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, "12345", "file.json (root)", null));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, "FILE.JSON", null, null));
    }

    @Test
    public void contentSniffCoversPlainModeAndMissingExtension() {
        // Plain fallback (no requested scope) with a provider-style numeric name.
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, "12345", "12345",
                "{\"name\":\"value\"}"));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, null, null,
                "  \n\t[{\"k\":1}]"));
        assertTrue(JsonEditorModePolicy.isJson(false, false, null, null, null,
                "\uFEFF{\"k\":\"v\"}"));
    }

    @Test
    public void nonJsonContentAndExcludedModesAreRejected() {
        assertFalse(JsonEditorModePolicy.isJson(false, false, null, "notes.txt", "notes.txt",
                "hello \"world\""));
        assertFalse(JsonEditorModePolicy.isJson(false, false, null, null, null, "[1,2,3]"));
        assertFalse(JsonEditorModePolicy.isJson(false, false, null, null, null, ""));
        assertFalse(JsonEditorModePolicy.isJson(false, false, null, null, null, null));
        assertFalse(JsonEditorModePolicy.isJson(true, false, "source.json", "a.json", null, "{\"k\":\"v\"}"));
        assertFalse(JsonEditorModePolicy.isJson(false, true, "source.json", "a.json", null, "{\"k\":\"v\"}"));
    }

    @Test
    public void looksLikeJsonOnlyReadsTheHead() {
        StringBuilder head = new StringBuilder("{");
        for (int i = 0; i < 9000; i++) head.append(' ');
        head.append("\"late\"");
        assertFalse(JsonEditorModePolicy.looksLikeJson(head));
        assertTrue(JsonEditorModePolicy.looksLikeJson("{\"a\":1}"));
    }
}
