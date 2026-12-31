package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.File;
import java.util.List;

/**
 * Holder for one imported custom syntax definition.
 * Moved verbatim from the nested class at
 * feature/editor/CustomSyntaxManager.java:58-67.
 * The constructor is widened to public so feature.editor can build it.
 */
public final class CustomSyntaxInfo {
    public final String displayName;
    public final String scopeName;
    public final List<String> extensions;
    public final File file;

    public CustomSyntaxInfo(String displayName, String scopeName, List<String> extensions, File file) {
        this.displayName = displayName; this.scopeName = scopeName;
        this.extensions = extensions; this.file = file;
    }
}