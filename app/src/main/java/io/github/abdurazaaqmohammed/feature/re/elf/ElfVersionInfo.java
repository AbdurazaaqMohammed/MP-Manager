package io.github.abdurazaaqmohammed.feature.re.elf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * GNU symbol versioning data: one required-version entry (.gnu.version_r) or
 * one defined-version entry (.gnu.version_d). Parsers live in {@link ElfAnalysis}.
 */
public final class ElfVersionInfo {

    /** One version required from an imported shared library. */
    public static final class Need {
        public final String library;
        public final List<Aux> versions;

        Need(String library, List<Aux> versions) {
            this.library = library;
            this.versions = Collections.unmodifiableList(versions);
        }

        public static final class Aux {
            public final int index;      // vna_other & 0x7fff
            public final String name;    // version string, e.g. GLIBC_2.17
            public final boolean weak;   // vna_flags & 1
            public final boolean hidden; // vna_flags & 2

            Aux(int index, String name, boolean weak, boolean hidden) {
                this.index = index;
                this.name = name;
                this.weak = weak;
                this.hidden = hidden;
            }
        }

        @Override
        public String toString() {
            List<String> names = new ArrayList<>(versions.size());
            for (Aux aux : versions) names.add(aux.name);
            return library + ": " + names;
        }
    }

    /** One version defined by this object (the SONAME itself or a version node). */
    public static final class Definition {
        public final int index;   // vd_ndx & 0x7fff
        public final String name; // first vda_name
        public final boolean base; // vd_flags & 1

        Definition(int index, String name, boolean base) {
            this.index = index;
            this.name = name;
            this.base = base;
        }

        @Override
        public String toString() {
            return name + (base ? " (base)" : "");
        }
    }

    private ElfVersionInfo() {
    }
}
