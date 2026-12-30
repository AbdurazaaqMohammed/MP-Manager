package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class FastScanUtilTest {
    @Test
    public void capIncludesDefaultAndStillTracksBlockComments() {
        FastSyntaxSpec.Builder builder = new FastSyntaxSpec.Builder();
        builder.blockComments = new FastSyntaxSpec.BlockComment[] {
                new FastSyntaxSpec.BlockComment("/*", "*/", false)
        };
        FastSyntaxSpec spec = new FastSyntaxSpec(builder);
        List<Integer> styles = new ArrayList<>();
        FastSyntaxScanner scanner = new FastSyntaxScanner();
        int state = scanner.scanLine(spec, "1+2+3 /*", FastSyntaxScanner.STATE_NORMAL,
                2, (col, style, flags) -> styles.add(style));

        assertEquals(List.of(FastSyntaxStyle.NUMBER, FastSyntaxStyle.DEFAULT), styles);
        assertNotEquals(FastSyntaxScanner.STATE_NORMAL, state);
        styles.clear();
        int next = scanner.scanLine(spec, "end */", state, 1,
                (col, style, flags) -> styles.add(style));
        assertEquals(List.of(FastSyntaxStyle.DEFAULT), styles);
        assertEquals(FastSyntaxScanner.STATE_NORMAL, next);
    }
}
