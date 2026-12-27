package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * One string or URL/endpoint extracted from a Dart/Flutter binary.
 */
public record DartStringEntry(
        String text,
        String category) {
    public DartStringEntry {
        text = text == null ? "" : text;
        category = category == null ? "" : category;
    }

}
