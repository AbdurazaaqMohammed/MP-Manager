package io.github.abdurazaaqmohammed.ui.editor.dex.views;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper;
import io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability;

/** Unit tests ensuring editor {@code >>} jump gating never fires in unsupported non-DEX editors. */
public class TextActionGoToHelperTest {

    @Test
    public void noneCapabilitySuppressesManifestAndPlainTextSelections() {
        String manifestLine = "    <uses-permission android:name=\"android.permission.FOREGROUND_SERVICE\" />";
        assertEquals(
                "NotAvailable",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.NONE,
                        manifestLine,
                        manifestLine.indexOf("FOREGROUND_SERVICE"),
                        "android.permission.FOREGROUND_SERVICE"
                )
        );
    }

    @Test
    public void labelsOnlyAllowsSmaliLabelsButSkipsStringsAndDescriptors() {
        assertEquals(
                ":cond_0",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.LABELS_ONLY,
                        "    if-eqz v0, :cond_0",
                        16,
                        ":cond_0"
                )
        );
        assertEquals(
                "NotAvailable",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.LABELS_ONLY,
                        "    const-string v0, \"hello\"",
                        23,
                        "hello"
                )
        );
        assertEquals(
                "NotAvailable",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.LABELS_ONLY,
                        "    invoke-virtual {v0}, Lcom/example/Foo;->bar()V",
                        28,
                        "Lcom/example/Foo;"
                )
        );
    }

    @Test
    public void fullDexExtractsDescriptorsStringsLabelsAndBoundedSelections() {
        assertEquals(
                "Lcom/example/Foo;->bar()V",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.FULL_DEX,
                        "    invoke-virtual {v0}, Lcom/example/Foo;->bar()V",
                        44,
                        null
                )
        );
        assertEquals(
                "\"hello world\"",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.FULL_DEX,
                        "    const-string v0, \"hello world\"",
                        25,
                        "hello world"
                )
        );
        assertEquals(
                "\"token\"",
                TextActionGoToHelper.resolveGoToTarget(
                        GoToCapability.FULL_DEX,
                        "plain text",
                        0,
                        "token"
                )
        );
    }

    @Test
    public void oversizedLinesSkipRegexScanningSafely() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < TextActionGoToHelper.MAX_DESCRIPTOR_SCAN + 64; i++) {
            sb.append('L');
        }
        String longLine = sb.toString();
        assertEquals(
                "NotAvailable",
                TextActionGoToHelper.resolveGoToTarget(GoToCapability.FULL_DEX, longLine, 10, null)
        );
        assertEquals("NotAvailable", TextActionGoToHelper.extractSmaliLabel(longLine, 5));
        assertEquals("NotAvailable", TextActionGoToHelper.extractStringLiteral(longLine, 5));
    }
}
