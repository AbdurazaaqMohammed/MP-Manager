package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Stores an immutable snapshot of the persisted text editor session. */
public final class TextSessionRecord {

    public final List<Tab> tabs;
    public final int currentIndex;

    public TextSessionRecord(List<Tab> tabs, int currentIndex) {
        this.tabs = Collections.unmodifiableList(new ArrayList<>(tabs));
        this.currentIndex = currentIndex;
    }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TextSessionRecord)) return false;
        TextSessionRecord that = (TextSessionRecord) other;
        return currentIndex == that.currentIndex && tabs.equals(that.tabs);
    }

    @Override public int hashCode() {
        return 31 * tabs.hashCode() + currentIndex;
    }

    /** Stores one persisted tab entry from persistSession. */
    public static final class Tab {
        public final String title;
        /** Maps to the "file" JSON field. */
        public final String path;
        public final String uri;
        public final String rootOriginal;
        public final String zipFile;
        public final String zipEntry;
        public final boolean modified;
        public final String textCharset;
        public final boolean textBom;
        public final String readCharset;
        public final boolean readBom;
        public final boolean readOnly;
        public final boolean lightweight;
        public final boolean hasLongLine;
        public final String charset;
        public final boolean pendingArchive;
        public final String content;

        public Tab(String title, String path, String uri, String rootOriginal,
                   String zipFile, String zipEntry, boolean modified,
                   String textCharset, boolean textBom,
                   String readCharset, boolean readBom,
                   boolean readOnly, boolean lightweight, boolean hasLongLine,
                   String charset, boolean pendingArchive, String content) {
            this.title = title;
            this.path = path;
            this.uri = uri;
            this.rootOriginal = rootOriginal;
            this.zipFile = zipFile;
            this.zipEntry = zipEntry;
            this.modified = modified;
            this.textCharset = textCharset;
            this.textBom = textBom;
            this.readCharset = readCharset;
            this.readBom = readBom;
            this.readOnly = readOnly;
            this.lightweight = lightweight;
            this.hasLongLine = hasLongLine;
            this.charset = charset;
            this.pendingArchive = pendingArchive;
            this.content = content;
        }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Tab)) return false;
            Tab that = (Tab) other;
            return modified == that.modified
                    && textBom == that.textBom
                    && readBom == that.readBom
                    && readOnly == that.readOnly
                    && lightweight == that.lightweight
                    && hasLongLine == that.hasLongLine
                    && pendingArchive == that.pendingArchive
                    && Objects.equals(title, that.title)
                    && Objects.equals(path, that.path)
                    && Objects.equals(uri, that.uri)
                    && Objects.equals(rootOriginal, that.rootOriginal)
                    && Objects.equals(zipFile, that.zipFile)
                    && Objects.equals(zipEntry, that.zipEntry)
                    && Objects.equals(textCharset, that.textCharset)
                    && Objects.equals(readCharset, that.readCharset)
                    && Objects.equals(charset, that.charset)
                    && Objects.equals(content, that.content);
        }

        @Override public int hashCode() {
            return Objects.hash(title, path, uri, rootOriginal, zipFile, zipEntry,
                    modified, textCharset, textBom, readCharset, readBom,
                    readOnly, lightweight, hasLongLine, charset, pendingArchive, content);
        }
    }
}
