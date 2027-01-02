package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertFalse;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexToolsRules;

public class DexToolsRulesTest {
    private final DexToolsRules r = DexToolsRules.defaultInstance;

    @Test
    public void isExplicitSplitApkNameCases0() {
        assertFalse(r.isExplicitSplitApkName(""));
        assertFalse(r.isExplicitSplitApkName("a"));
        assertFalse(r.isExplicitSplitApkName("abc"));
        assertFalse(r.isExplicitSplitApkName("a,b"));
        assertFalse(r.isExplicitSplitApkName("/x/y/"));
        assertFalse(r.isExplicitSplitApkName(" 42 "));
        assertFalse(r.isExplicitSplitApkName("0x1F"));
        assertFalse(r.isExplicitSplitApkName("true"));
        assertFalse(r.isExplicitSplitApkName("zh-CN"));
        assertFalse(r.isExplicitSplitApkName("  "));
        assertFalse(r.isExplicitBaseApkName(""));
        assertFalse(r.isExplicitBaseApkName("a"));
        assertFalse(r.isExplicitBaseApkName("abc"));
        assertFalse(r.isExplicitBaseApkName("a,b"));
        assertFalse(r.isExplicitBaseApkName("/x/y/"));
        assertFalse(r.isExplicitBaseApkName(" 42 "));
        assertFalse(r.isExplicitBaseApkName("0x1F"));
        assertFalse(r.isExplicitBaseApkName("true"));
        assertFalse(r.isExplicitBaseApkName("zh-CN"));
        assertFalse(r.isExplicitBaseApkName("  "));
    }
}
