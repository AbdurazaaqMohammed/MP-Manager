package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import java.io.File;

final class MainCompareOps {
    private final MainActivity main;

    MainCompareOps(MainActivity activity) {
        this.main = activity;
    }

    File outermostArchive(File staged) {
        File cur = staged;
        try {
            for (int i = 0; i < 6 && cur != null; i++) {
                ArchiveParent p = main.archiveParentOf(cur.getAbsolutePath());
                if (p == null || p.outerZip() == null || !p.outerZip().isFile()) break;
                cur = p.outerZip();
            }
        } catch (Exception ignored) {
        }
        return cur;
    }
}
