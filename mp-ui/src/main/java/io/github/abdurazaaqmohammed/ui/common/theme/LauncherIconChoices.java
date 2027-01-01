package io.github.abdurazaaqmohammed.ui.common.theme;

import java.util.List;

/**
 * Bundled launcher-icon choices offered by the theme editor's launcher row.
 * The settings host supplies the implementation (it owns the alias list);
 * ui.common stays free of ui.main imports.
 */
public interface LauncherIconChoices {

    /** One bundled choice: stable identifier plus its label resource. */
    final class Entry {
        public final String id;
        public final int labelRes;

        public Entry(String id, int labelRes) {
            this.id = id;
            this.labelRes = labelRes;
        }
    }

    /** Choices in display order; element [0] is the default icon. */
    List<Entry> entries();
}
