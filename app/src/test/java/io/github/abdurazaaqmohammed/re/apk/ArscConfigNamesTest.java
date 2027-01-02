package io.github.abdurazaaqmohammed.re.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import io.github.abdu.re.apk.ArscConfigNames;

/** Unit tests for pure ARSC config qualifier normalization and label formatting. */
public class ArscConfigNamesTest {

    @Test
    public void normalizeQualifiersAcceptsDefaultAndStripsTypePrefix() {
        assertEquals("", ArscConfigNames.normalizeQualifiers("string", ""));
        assertEquals("", ArscConfigNames.normalizeQualifiers("string", "  default "));
        assertEquals("", ArscConfigNames.normalizeQualifiers("string", "string"));
        assertEquals("", ArscConfigNames.normalizeQualifiers("string", "string-default"));
        assertEquals("-fr", ArscConfigNames.normalizeQualifiers("string", "string-fr"));
        assertEquals("-en-rUS", ArscConfigNames.normalizeQualifiers("string", "-en-rUS"));
        assertEquals("-ar-rEG", ArscConfigNames.normalizeQualifiers("string", "ar-rEG"));
        assertEquals("-night-xhdpi-v4", ArscConfigNames.normalizeQualifiers("drawable", "drawable-night-xhdpi-v4"));
    }

    @Test
    public void normalizeQualifiersRejectsMalformedDashesAndWhitespace() {
        assertNull(ArscConfigNames.normalizeQualifiers("string", "-"));
        assertNull(ArscConfigNames.normalizeQualifiers("string", "en--US"));
        assertNull(ArscConfigNames.normalizeQualifiers("string", "fr-"));
        assertNull(ArscConfigNames.normalizeQualifiers("string", "en us"));
    }

    @Test
    public void formatDisplayLabelAndErrorJoinStayClean() {
        assertEquals("string", ArscConfigNames.formatDisplayLabel("string", ""));
        assertEquals("string-ca", ArscConfigNames.formatDisplayLabel("string", "-ca"));
        assertEquals("string-de", ArscConfigNames.formatDisplayLabel("string", "de"));
        assertEquals("foo, bar", ArscConfigNames.joinErrors(Arrays.asList("foo", "", "bar")));
    }
}
