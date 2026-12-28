package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

/**
 * On-device checks for the Google Translate web provider.
 *
 * <p>The local JVM tests cannot run them: the mockable android.jar stubs
 * {@code org.json}. This device has the real implementation.
 */
public class AutoTranslateClientInstrumentedTest {

    @Test
    public void googleWebRequestMatchesTheWebProtocolShape() {
        assertEquals("[[[\"MkEWBc\",\"[[\\\"apple\\\",\\\"auto\\\",\\\"zh-CN\\\"]]\"]]]",
                AutoTranslateClient.googleWebRequest("apple", "auto", "zh-CN"));
        assertEquals("[[[\"MkEWBc\",\"[[\\\"hi\\\",\\\"auto\\\",\\\"en\\\"]]\"]]]",
                AutoTranslateClient.googleWebRequest("hi", "", "en"));
    }

    @Test
    public void googleWebResponseParsingJoinsSegments() throws Exception {
        String response = ")]}'\n\n[[\"wrb.fr\",\"MkEWBc\","
                + "\"[null,[[[null,null,null,null,null,[[\\\"Hello \\\",null],"
                + "[\\\"world\\\",null]]]]]]\",null,null,null,\"\"]]";
        assertEquals("Hello world", AutoTranslateClient.parseGoogleWebResponse(response));
    }

    @Test
    public void googleWebResponseParsingRejectsGarbage() {
        try {
            AutoTranslateClient.parseGoogleWebResponse("not a translation response");
            fail("Expected a parse error");
        } catch (Exception expected) {
            // The provider must report a parse error, not return junk.
        }
    }
}
