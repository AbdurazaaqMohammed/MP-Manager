package io.github.abdurazaaqmohammed.domain.files;

/**
 * Search options for XML search, supporting MT-style typed scanning across
 * binary and plain XML files.
 */
public final class XmlSearchOptions {

    public enum XmlSearchType {
        XML,
        STRING,
        RESOURCE_ID,
        COLOR,
        INTEGER
    }

    public final XmlSearchType type;
    public final boolean searchSubfolders;
    public final boolean id2Name;
    public final boolean matchCase;
    public final boolean regex;

    public XmlSearchOptions(
            XmlSearchType type,
            boolean searchSubfolders,
            boolean id2Name,
            boolean matchCase,
            boolean regex) {
        this.type = type != null ? type : XmlSearchType.XML;
        this.searchSubfolders = searchSubfolders;
        this.id2Name = id2Name;
        this.matchCase = matchCase;
        this.regex = regex;
    }

    public static XmlSearchOptions defaults(boolean searchSubfolders, boolean matchCase, boolean regex) {
        return new XmlSearchOptions(XmlSearchType.XML, searchSubfolders, false, matchCase, regex);
    }
}
