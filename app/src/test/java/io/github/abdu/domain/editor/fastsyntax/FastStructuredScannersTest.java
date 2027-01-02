package io.github.abdu.domain.editor.fastsyntax;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import io.github.abdu.domain.editor.fastsyntax.FastScanUtil;
import io.github.abdu.domain.editor.fastsyntax.FastStructuredScanners;
import io.github.abdu.domain.editor.fastsyntax.FastSyntaxSpec;

public class FastStructuredScannersTest {

    private static FastSyntaxSpec spec() {
        FastSyntaxSpec.Builder b = new FastSyntaxSpec.Builder();
        b.constants = new HashSet<>(Arrays.asList("true", "false"));
        b.keywords = new HashSet<>(Arrays.asList("null"));
        return new FastSyntaxSpec(b);
    }

    @Test
    public void json_line_emits_expected_span_sequence() {
        List<String> out = new ArrayList<>();
        FastScanUtil.EmittingSink sink = new FastScanUtil.EmittingSink(
                (col, style, flags) -> out.add(col + ":" + style), 0);
        String s = "{\"a\": true} // tail";
        int state = FastStructuredScanners.scanJsonLine(spec(), s, s.length(),
                FastStructuredScanners.STATE_NORMAL, sink);
        assertEquals(FastStructuredScanners.STATE_NORMAL, state);
        assertEquals(Arrays.asList("0:12", "1:13", "4:12", "6:8", "10:12", "12:3"), out);
    }

    @Test
    public void block_comment_resume_then_constant() {
        List<String> out = new ArrayList<>();
        FastScanUtil.EmittingSink sink = new FastScanUtil.EmittingSink(
                (col, style, flags) -> out.add(col + ":" + style), 0);
        String s = "rest */ true";
        int state = FastStructuredScanners.scanJsonLine(spec(), s, s.length(),
                FastStructuredScanners.STATE_BLOCK_COMMENT_BASE, sink);
        assertEquals(FastStructuredScanners.STATE_NORMAL, state);
        assertEquals(Arrays.asList("0:3", "8:8"), out);
    }
}