package io.github.abdurazaaqmohammed.domain.compare.elf;

import java.util.ArrayList;
import java.util.List;

/** Structural ELF comparison result. */
public final class ElfDiff {
    public static final int MAX_STORED_CHANGES = 2000;

    public final ElfSnapshot a;
    public final ElfSnapshot b;
    public final List<ElfFieldChange> summary = new ArrayList<>();
    public final List<ElfChange> sections = new ArrayList<>();
    public final List<ElfChange> symbols = new ArrayList<>();
    public final List<ElfChange> functions = new ArrayList<>();
    public boolean truncated;

    private final Object sourceHandle;

    public ElfDiff(ElfSnapshot a, ElfSnapshot b) {
        this(a, b, null);
    }

    public ElfDiff(ElfSnapshot a, ElfSnapshot b, Object sourceHandle) {
        this.a = a == null ? new ElfSnapshot() : a;
        this.b = b == null ? new ElfSnapshot() : b;
        this.sourceHandle = sourceHandle;
    }

    public Object sourceHandle() {
        return sourceHandle;
    }

    public int addedCount(List<ElfChange> changes) {
        return count(changes, ElfChange.Kind.ADDED);
    }

    public int removedCount(List<ElfChange> changes) {
        return count(changes, ElfChange.Kind.REMOVED);
    }

    public int changedCount(List<ElfChange> changes) {
        return count(changes, ElfChange.Kind.CHANGED);
    }

    private static int count(List<ElfChange> changes, ElfChange.Kind kind) {
        int n = 0;
        if (changes == null) return 0;
        for (ElfChange change : changes) {
            if (change != null && change.kind == kind) n++;
        }
        return n;
    }

    /** Full text report suitable for copy/export. */
    public String report() {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("ELF comparison report\n");
        sb.append("A: ").append(a.label).append(" (").append(a.path).append(")\n");
        sb.append("B: ").append(b.label).append(" (").append(b.path).append(")\n");
        sb.append('\n');
        sb.append("Summary\n");
        for (ElfFieldChange field : summary) {
            sb.append("  ").append(field.label).append(": ").append(field.left);
            if (field.changed()) sb.append("  ->  ").append(field.right);
            sb.append(field.changed() ? "  [changed]" : "").append('\n');
        }
        appendSection(sb, "Sections", sections);
        appendSection(sb, "Symbols", symbols);
        appendSection(sb, "Functions", functions);
        if (truncated) {
            sb.append("\nSome change lists were capped at ")
                    .append(MAX_STORED_CHANGES).append(" entries.\n");
        }
        sb.append("\nStatic comparison only. Neither file was executed.\n");
        return sb.toString();
    }

    private static void appendSection(StringBuilder sb, String title, List<ElfChange> changes) {
        sb.append('\n').append(title).append(": ")
                .append(count(changes, ElfChange.Kind.ADDED)).append(" added, ")
                .append(count(changes, ElfChange.Kind.REMOVED)).append(" removed, ")
                .append(count(changes, ElfChange.Kind.CHANGED)).append(" changed\n");
        if (changes == null) return;
        for (ElfChange change : changes) {
            if (change == null) continue;
            sb.append("  ").append(change.symbol()).append(' ').append(change.key);
            if (change.kind == ElfChange.Kind.CHANGED) {
                sb.append(": ").append(change.detail);
            } else if (!change.detail.isEmpty()) {
                sb.append(" (").append(change.detail).append(')');
            }
            sb.append('\n');
        }
    }
}
