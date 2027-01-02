package io.github.abdu.domain.editor.fastsyntax;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import java.util.TreeMap;
import io.github.abdu.domain.editor.fastsyntax.FastSyntaxScanner;
import io.github.abdu.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdu.domain.editor.fastsyntax.FastSyntaxStyle;

public class SmaliTokenTest {
    @Test public void memberReferencesKeepDescriptorsAndRegistersSeparate() {
        String text = "invoke-static {v0}, Lexample/Foo;->bar(I)V";
        TreeMap<Integer, Integer> tokens = scan(text);
        assertEquals(FastSyntaxStyle.VARIABLE, (int) tokens.floorEntry(text.indexOf("v0")).getValue());
        assertEquals(FastSyntaxStyle.TYPE, (int) tokens.floorEntry(text.indexOf("Lexample")).getValue());
        assertEquals(FastSyntaxStyle.VARIABLE, (int) tokens.floorEntry(text.indexOf("->bar")).getValue());
    }

    @Test public void directivesUseMetaAndMethodStart() {
        assertEquals(FastSyntaxStyle.META, (int) scan(".registers 2").firstEntry().getValue());
        assertEquals(FastSyntaxStyle.METHOD_START, (int) scan(".method public foo()V").firstEntry().getValue());
    }

    private TreeMap<Integer, Integer> scan(String text) {
        FastSyntaxSpec.Builder builder = new FastSyntaxSpec.Builder();
        builder.mode = "smali";
        TreeMap<Integer, Integer> tokens = new TreeMap<>();
        new FastSyntaxScanner().scanLine(new FastSyntaxSpec(builder), text,
                FastSyntaxScanner.STATE_NORMAL, 200, (column, style, flags) -> tokens.put(column, style));
        return tokens;
    }
}
