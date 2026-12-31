package io.github.abdurazaaqmohammed.domain.files;

/**
 * Typed key for built-in sidebar tools. Tool ids are frozen; they are
 * persisted in tool catalogs and menus.
 */
public enum SidebarTarget {
    RECYCLE_BIN("recycle_bin"),
    FTP_SERVER("ftp_server"),
    NETWORK_CLIENT("network_client"),
    ARCHIVE_PASSWORDS("archive_passwords"),
    COLOR_PICKER("color_picker"),
    LAYOUT("layout");

    private final String key;

    SidebarTarget(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    /** Maps a raw tool id; unknown or null ids map to null. */
    public static SidebarTarget fromKey(String id) {
        for (SidebarTarget target : values()) {
            if (target.key.equals(id)) return target;
        }
        return null;
    }
}