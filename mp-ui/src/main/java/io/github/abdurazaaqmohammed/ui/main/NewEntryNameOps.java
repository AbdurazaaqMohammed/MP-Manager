package io.github.abdurazaaqmohammed.ui.main;

import java.io.File;

/**
 * W-13 pass 1 (R19): entry-name collision resolution extracted from
 * MainActivity. Bodies byte-identical.
 */
final class NewEntryNameOps {
    private NewEntryNameOps() {
    }

    static String resolveNewEntryName(File parent, String inputStr, boolean isFolder) {
        String baseName = inputStr != null ? inputStr.trim() : "";
        String ext = "";
        if (baseName.isEmpty()) {
            baseName = isFolder ? "Folder" : "File";
        } else if (!isFolder) {
            int dot = baseName.lastIndexOf('.');
            if (dot > 0) {
                ext = baseName.substring(dot);
                baseName = baseName.substring(0, dot);
            }
        }
        File candidate = new File(parent, baseName + ext);
        if (!candidate.exists()) {
            return baseName + ext;
        }
        int counter = 1;
        while (true) {
            String candidateName = baseName + " " + counter + ext;
            if (!new File(parent, candidateName).exists()) {
                return candidateName;
            }
            counter++;
        }
    }
}