package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

/** SD.md cases 10-12 for AxmlReplaceOptionRules (card AXML-1b-2). */
public class AxmlReplaceOptionRulesTest {

    @Test(expected = IllegalArgumentException.class)
    public void rejectsGroupRefLikeEngineTest() {
        AxmlReplaceOptionRules.validateOptions(new AxmlReplaceOptions(
                AxmlReplaceMode.TEXT, "([0-9]+)", "$2", true, true));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingFields() {
        AxmlReplaceOptionRules.validateOptions(new AxmlReplaceOptions(
                AxmlReplaceMode.TEXT, null, "x", false, false));
    }

    @Test(expected = IllegalArgumentException.class)
    public void stringModeCompilesPatternOnly() {
        AxmlReplaceOptionRules.validateOptions(new AxmlReplaceOptions(
                AxmlReplaceMode.STRING, "[", "y", true, true));
    }
}