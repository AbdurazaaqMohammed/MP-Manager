package io.github.abdurazaaqmohammed.domain.system.linux;

import java.util.ArrayList;
import java.util.List;

/** Command ordering, startup merging, and recall rules. */
public final class TerminalHistory {
    public static final int MAX_HISTORY = 100;
    private final List<String> commands = new ArrayList<>();
    private int cursor;

    public boolean remember(String command) {
        boolean changed = !command.trim().isEmpty()
                && (commands.isEmpty() || !commands.get(commands.size() - 1).equals(command));
        if (changed) {
            commands.add(command);
            if (commands.size() > MAX_HISTORY) commands.remove(0);
        }
        toEnd();
        return changed;
    }

    public void mergeLoaded(List<String> loaded) {
        List<String> recent = snapshot();
        commands.clear();
        for (String command : loaded) remember(command);
        for (String command : recent) remember(command);
        toEnd();
    }

    public String recall(int delta) {
        if (commands.isEmpty()) return null;
        int next = (int) Math.max(0L, Math.min(commands.size(), (long) cursor + delta));
        if (next == cursor) return null;
        cursor = next;
        return next == commands.size() ? "" : commands.get(next);
    }

    public void toEnd() { cursor = commands.size(); }
    public List<String> snapshot() { return new ArrayList<>(commands); }
}
