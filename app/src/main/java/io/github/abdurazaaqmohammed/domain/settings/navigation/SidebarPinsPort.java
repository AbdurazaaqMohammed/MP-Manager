package io.github.abdurazaaqmohammed.domain.settings.navigation;

import java.util.List;
import java.util.Map;

/**
 * Sidebar pins: provider locations and saved network profiles shown among the
 * storage volumes in the main left drawer. Implementations live in data.
 *
 * <p>Each pin is one encoded string, the shape the rest of the sidebar uses
 * for its own ids:</p>
 * <ul>
 *   <li>{@code saf:<treeUri>} — a granted DocumentsProvider tree;</li>
 *   <li>{@code ftp:<profileName>} — an FTP client profile by name.</li>
 *   <li>{@code sftp:<profileName>} / {@code webdav:<profileName>} / {@code smb:<profileName>} — encrypted network profiles.</li>
 * </ul>
 */
public interface SidebarPinsPort {

    String SAF_PREFIX = "saf:";
    String FTP_PREFIX = "ftp:";
    String SFTP_PREFIX = "sftp:";
    String WEBDAV_PREFIX = "webdav:";
    String SMB_PREFIX = "smb:";

    /** Pins in saved order; safe on any thread. */
    List<String> pins();

    void add(String pin);

    void remove(String pin);

    boolean isPinned(String pin);

    /** Moves {@code pin} to the front of the pinned list. */
    boolean moveToTop(String pin);

    /** Replaces the pin order using {@code orderedPins}, preserving any omitted existing pins. */
    void saveOrder(List<String> orderedPins);

    /** Preserve the pin's position and custom label when a saved configuration is renamed. */
    void replace(String oldPin, String newPin);

    /** Returns custom display labels keyed by encoded pin id. */
    Map<String, String> labels();

    String customLabel(String pin);

    /** Sets or clears (when null/blank) a custom display label for a pinned entry. */
    void setCustomLabel(String pin, String label);
}