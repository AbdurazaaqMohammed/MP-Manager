package io.github.abdurazaaqmohammed.domain.settings;

import java.util.List;

/** Lists removable engine packs. Linux user files are not engine packs. */
public interface InstalledExtraPacks {
    enum Id { DJVU, NATIVE_RE }

    final class Entry {
        public final Id id;
        public final long size;

        public Entry(Id id, long size) {
            this.id = id;
            this.size = size;
        }
    }

    List<Entry> installed();
    boolean delete(Id id);
}
