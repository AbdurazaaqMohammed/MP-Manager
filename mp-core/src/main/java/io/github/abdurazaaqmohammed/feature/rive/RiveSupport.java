package io.github.abdurazaaqmohammed.feature.rive;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/**
 * Small helpers shared by the Rive file dispatch and the preview activity.
 *
 * <p>Only the container magic is inspected here; the real format validation is
 * done by the Rive runtime when the file is loaded.</p>
 */
public final class RiveSupport {

    /** Rive files start with the ASCII magic {@code RIVE}. */
    public static final byte[] MAGIC = {'R', 'I', 'V', 'E'};

    /** Upper bound accepted by the preview so a bad file cannot exhaust the heap. */
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    private RiveSupport() {
    }

    public static boolean hasRiveHeader(byte[] header, int length) {
        if (header == null || length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) {
            if (header[i] != MAGIC[i]) return false;
        }
        return true;
    }

    /** Reads the first four bytes and compares them with the Rive magic. */
    public static boolean isRiveFile(File file) {
        if (file == null || !file.isFile() || file.length() < MAGIC.length) return false;
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] head = new byte[MAGIC.length];
            int read = in.read(head);
            return hasRiveHeader(head, read);
        } catch (IOException e) {
            return false;
        }
    }

    /** One-line summary for the toolbar subtitle. */
    public static String summary(int artboards, int animations, int stateMachines) {
        StringBuilder text = new StringBuilder();
        text.append(artboards).append(artboards == 1 ? " artboard" : " artboards");
        if (stateMachines > 0) {
            text.append(" · ").append(stateMachines)
                    .append(stateMachines == 1 ? " state machine" : " state machines");
        }
        if (animations > 0) {
            text.append(" · ").append(animations)
                    .append(animations == 1 ? " animation" : " animations");
        }
        return text.toString();
    }
}
