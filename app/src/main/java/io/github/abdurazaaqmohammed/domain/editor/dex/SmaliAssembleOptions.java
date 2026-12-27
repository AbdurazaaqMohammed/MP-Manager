package io.github.abdurazaaqmohammed.domain.editor.dex;

import com.android.tools.smali.smali.SmaliOptions;

/**
 * Shared smali assembly options for business validation.
 * Mirrors the UI SharedSmaliUtils.ASSEMBLE_OPTIONS without a UI import.
 */
public final class SmaliAssembleOptions {

    public static final SmaliOptions OPTIONS = new SmaliOptions();

    private SmaliAssembleOptions() {
    }
}
