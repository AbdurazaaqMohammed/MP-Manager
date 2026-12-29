package io.github.abdurazaaqmohammed.domain.files;

/**
 * Pure dispatch rules for builtin tools.
 * This class uses String, boolean, int, and enum values only.
 * No platform types appear here.
 */
public final class BuiltinToolRules {

    public static final BuiltinToolRules defaultInstance = new BuiltinToolRules();

    /** Action codes that the caller maps to concrete work. */
    public enum Action {
        NOOP,
        CANNOT_OPEN,
        EDIT_WITH_ALIAS,
        OPEN_EDITOR,
        OPEN_PAGED_EDITOR,
        OPEN_ARCHIVE,
        OPEN_IMAGE_VIEWER,
        OPEN_IMAGE_EDITOR,
        OPEN_MEDIA,
        SHOW_APK_INFO,
        OPEN_DEX_IN_ZIP,
        OPEN_DEX_FILES,
        SHOW_FONT_PREVIEW,
        SHOW_PDF_PREVIEW,
        SHOW_UNIFIED_VIEWER,
        SHOW_OFFICE_PREVIEW,
        SHOW_HTML,
        SHOW_ARSC_OPEN_WITH,
        SHOW_XML_FUNCTIONS,
        IMPORT_SIGNATURE,
        SHOW_DRAWABLE_ARCHIVE_PREVIEW,
        SHOW_DRAWABLE_FILE_PREVIEW,
        OPEN_SQLITE,
        OPEN_NATIVE,
        OPEN_SO_EDITOR,
        OPEN_BOOT,
        OPEN_CLASS,
        COMPARE_DEX,
        UNKNOWN
    }

    // Tool ids match the builtin keys used by the caller.
    private static final String TEXT = "text";
    private static final String PAGED_TEXT = "paged_text";
    private static final String ARCHIVE = "archive";
    private static final String IMAGE = "image";
    private static final String IMAGE_EDITOR = "image_editor";
    private static final String HEX = "hex";
    private static final String MEDIA = "media";
    private static final String APK = "apk";
    private static final String DEX = "dex";
    private static final String FONT = "font";
    private static final String PDF = "pdf";
    private static final String READER = "reader";
    private static final String OFFICE = "office_preview";
    private static final String HTML = "html";
    private static final String ARSC = "arsc";
    private static final String XML = "xml";
    private static final String SIG = "sig";
    private static final String DRAWABLE = "drawable_preview";
    private static final String SQLITE = "sqlite";
    private static final String NATIVE_RE = "native_re";
    private static final String SO_EDITOR = "so_editor";
    private static final String BOOT = "boot";
    private static final String CLASS = "class_info";
    private static final String DEX_COMPARE = "dex_compare";

    private static final String[] KNOWN_IDS = {
            TEXT, PAGED_TEXT, ARCHIVE, IMAGE, IMAGE_EDITOR, HEX, MEDIA, APK, DEX,
            FONT, PDF, READER, OFFICE, HTML, ARSC, XML, SIG, DRAWABLE, SQLITE,
            NATIVE_RE, SO_EDITOR, BOOT, CLASS, DEX_COMPARE
    };

    private BuiltinToolRules() {
    }

    /**
     * True when both paths exist and they point to different entries.
     * The caller applies this when the zip holder is null.
     */
    public boolean hasOriginalAlias(String filePath, String originalFilePath) {
        if (filePath == null || originalFilePath == null) return false;
        return !originalFilePath.equals(filePath);
    }

    /** True for a non-null id that this class dispatches. */
    public boolean isKnownTool(String toolId) {
        if (toolId == null) return false;
        for (String known : KNOWN_IDS) {
            if (known.equals(toolId)) return true;
        }
        return false;
    }

    /**
     * Full dispatch for one tool id.
     * hasOriginal: alias path exists and differs.
     * fileReady: the target file exists and is a regular file.
     * fromArchive: the item comes from a zip entry.
     * contentValid: content check passed (APK, DEX, ELF, boot image).
     */
    public Action actionFor(String toolId, boolean hasOriginal, boolean fileReady,
                            boolean fromArchive, boolean contentValid) {
        if (toolId == null) return Action.UNKNOWN;
        switch (toolId) {
            case TEXT:
            case HEX:
                if (hasOriginal) return Action.EDIT_WITH_ALIAS;
                return fileReady ? Action.OPEN_EDITOR : Action.CANNOT_OPEN;
            case PAGED_TEXT:
                if (!fileReady) return Action.CANNOT_OPEN;
                return fromArchive ? Action.OPEN_EDITOR : Action.OPEN_PAGED_EDITOR;
            case ARCHIVE:
                return fileReady ? Action.OPEN_ARCHIVE : Action.CANNOT_OPEN;
            case IMAGE:
                return fileReady ? Action.OPEN_IMAGE_VIEWER : Action.NOOP;
            case IMAGE_EDITOR:
                return fileReady ? Action.OPEN_IMAGE_EDITOR : Action.NOOP;
            case MEDIA:
                return fileReady ? Action.OPEN_MEDIA : Action.NOOP;
            case APK:
                if (!fileReady) return Action.NOOP;
                return contentValid ? Action.SHOW_APK_INFO : Action.CANNOT_OPEN;
            case DEX:
                if (!fileReady) return Action.NOOP;
                return contentValid ? Action.OPEN_DEX_IN_ZIP : Action.OPEN_DEX_FILES;
            case FONT:
                return fileReady ? Action.SHOW_FONT_PREVIEW : Action.NOOP;
            case PDF:
                return fileReady ? Action.SHOW_PDF_PREVIEW : Action.NOOP;
            case READER:
                return fileReady ? Action.SHOW_UNIFIED_VIEWER : Action.NOOP;
            case OFFICE:
                return fileReady ? Action.SHOW_OFFICE_PREVIEW : Action.NOOP;
            case HTML:
                return fileReady ? Action.SHOW_HTML : Action.NOOP;
            case ARSC:
                return fileReady ? Action.SHOW_ARSC_OPEN_WITH : Action.NOOP;
            case XML:
                return fileReady ? Action.SHOW_XML_FUNCTIONS : Action.NOOP;
            case SIG:
                return fileReady ? Action.IMPORT_SIGNATURE : Action.NOOP;
            case DRAWABLE:
                if (!fileReady) return Action.NOOP;
                return fromArchive ? Action.SHOW_DRAWABLE_ARCHIVE_PREVIEW
                                   : Action.SHOW_DRAWABLE_FILE_PREVIEW;
            case SQLITE:
                return fileReady ? Action.OPEN_SQLITE : Action.NOOP;
            case NATIVE_RE:
                if (!fileReady) return Action.NOOP;
                return contentValid ? Action.OPEN_NATIVE : Action.CANNOT_OPEN;
            case SO_EDITOR:
                if (!fileReady) return Action.NOOP;
                return contentValid ? Action.OPEN_SO_EDITOR : Action.CANNOT_OPEN;
            case BOOT:
                if (!fileReady) return Action.NOOP;
                return contentValid ? Action.OPEN_BOOT : Action.CANNOT_OPEN;
            case CLASS:
                return fileReady ? Action.OPEN_CLASS : Action.NOOP;
            case DEX_COMPARE:
                return fileReady ? Action.COMPARE_DEX : Action.NOOP;
            default:
                return Action.UNKNOWN;
        }
    }

    /**
     * Content gate for tools that check file content first.
     * Returns UNKNOWN for an id with no content check.
     */
    public Action contentActionFor(String toolId, boolean contentValid) {
        if (toolId == null) return Action.UNKNOWN;
        switch (toolId) {
            case APK:
                return contentValid ? Action.SHOW_APK_INFO : Action.CANNOT_OPEN;
            case DEX:
                return contentValid ? Action.OPEN_DEX_IN_ZIP : Action.OPEN_DEX_FILES;
            case NATIVE_RE:
                return contentValid ? Action.OPEN_NATIVE : Action.CANNOT_OPEN;
            case SO_EDITOR:
                return contentValid ? Action.OPEN_SO_EDITOR : Action.CANNOT_OPEN;
            case BOOT:
                return contentValid ? Action.OPEN_BOOT : Action.CANNOT_OPEN;
            default:
                return Action.UNKNOWN;
        }
    }

}