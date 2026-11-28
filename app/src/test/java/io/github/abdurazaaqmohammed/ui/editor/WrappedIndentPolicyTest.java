package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Pure JVM unit tests for {@link WrappedIndentPolicy}. */
public class WrappedIndentPolicyTest {

    @Test
    public void countLeadingWhitespace_handlesSpacesTabsAndMixedPrefixes() {
        assertEquals(0, WrappedIndentPolicy.countLeadingWhitespace(null));
        assertEquals(0, WrappedIndentPolicy.countLeadingWhitespace(""));
        assertEquals(0, WrappedIndentPolicy.countLeadingWhitespace(".method public a()V"));
        assertEquals(4, WrappedIndentPolicy.countLeadingWhitespace("    invoke-virtual {v0}, Lfoo;"));
        assertEquals(2, WrappedIndentPolicy.countLeadingWhitespace("\t\treturn-void"));
        assertEquals(5, WrappedIndentPolicy.countLeadingWhitespace("  \t  const/4 v0, 0x1"));
    }

    @Test
    public void countLeadingWhitespace_returnsZeroForWhitespaceOnlyLines() {
        assertEquals(0, WrappedIndentPolicy.countLeadingWhitespace("    "));
        assertEquals(0, WrappedIndentPolicy.countLeadingWhitespace("\t  \t"));
    }

    @Test
    public void computeVisualIndentWidth_clampsWhenViewportIsNarrow() {
        assertEquals(48f, WrappedIndentPolicy.computeVisualIndentWidth(48f, 400f, 120f), 0.001f);
        assertEquals(280f, WrappedIndentPolicy.computeVisualIndentWidth(350f, 400f, 120f), 0.001f);
        assertEquals(0f, WrappedIndentPolicy.computeVisualIndentWidth(48f, 100f, 120f), 0.001f);
        assertEquals(0f, WrappedIndentPolicy.computeVisualIndentWidth(0f, 400f, 120f), 0.001f);
    }

    @Test
    public void computeContinuationWrapWidth_reservesIndentWithoutCollapsing() {
        assertEquals(336, WrappedIndentPolicy.computeContinuationWrapWidth(400, 48f, 16f, 64));
        assertEquals(64, WrappedIndentPolicy.computeContinuationWrapWidth(400, 380f, 16f, 64));
        assertEquals(64, WrappedIndentPolicy.computeContinuationWrapWidth(40, 20f, 0f, 64));
    }
}
