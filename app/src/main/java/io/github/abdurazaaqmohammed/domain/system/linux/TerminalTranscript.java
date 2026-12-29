package io.github.abdurazaaqmohammed.domain.system.linux;

import java.util.ArrayDeque;
import java.util.Iterator;

/** Bounded transcript and incremental frame rules, independent of Android. */
public class TerminalTranscript {
    public static final int MAX_LINES = 4000;
    public static final int MAX_CELL_CHARS = 4000;
    private static final int TAB_WIDTH = 8;
    private static final int VIEW_SLACK = 60;
    public final ArrayDeque<String> lines = new ArrayDeque<>();
    public final StringBuilder currentLine = new StringBuilder();
    public int cursor;
    public int viewFrom;
    public int sentFrom = -1;
    public int sentLines;
    public String sentCurrent = "";

    public boolean hasContent() {
        return !lines.isEmpty() || currentLine.length() > 0;
    }

    public void clearTranscript() {
        lines.clear();
        currentLine.setLength(0);
        cursor = 0;
        viewFrom = 0;
        sentFrom = -1;
    }

    public void consume(CharSequence text, char clearToEnd) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') cursor = 0;
            else if (c == '\n') {
                lines.addLast(currentLine.toString());
                currentLine.setLength(0);
                cursor = 0;
                if (lines.size() > MAX_LINES) {
                    lines.removeFirst();
                    sentFrom = -1;
                }
            } else if (c == '\b') {
                if (cursor > 0) currentLine.deleteCharAt(--cursor);
            } else if (c == clearToEnd) {
                currentLine.setLength(cursor);
            } else if (c == '\t') {
                // Use a fixed count because a full cell wraps the cursor to zero.
                int spaces = TAB_WIDTH - cursor % TAB_WIDTH;
                for (int j = 0; j < spaces; j++) writeChar(' ');
            } else if (c >= ' ') writeChar(c);
        }
    }

    private void writeChar(char c) {
        if (cursor == MAX_CELL_CHARS) {
            lines.addLast(currentLine.toString());
            currentLine.setLength(0);
            cursor = 0;
            if (lines.size() > MAX_LINES) lines.removeFirst();
            sentFrom = -1;
        }
        if (cursor < currentLine.length()) currentLine.setCharAt(cursor, c);
        else currentLine.append(c);
        cursor++;
    }

    public String render(int viewLines) {
        int from = frameFrom(viewLines);
        StringBuilder view = new StringBuilder();
        int index = 0;
        for (String line : lines) {
            if (index++ >= from) view.append(line).append('\n');
        }
        return view.append(currentLine).toString();
    }

    public String renderDelta(int viewLines) {
        int before = viewFrom;
        int from = frameFrom(viewLines);
        int added = lines.size() - from - sentLines;
        if (from != before || sentFrom != from || added < 0) return null;
        if (added == 0) {
            return hasPrefix(currentLine, sentCurrent)
                    ? currentLine.substring(sentCurrent.length()) : null;
        }
        StringBuilder delta = new StringBuilder();
        int index = 0;
        boolean first = true;
        for (String line : lines) {
            if (index++ < from + sentLines) continue;
            if (first) {
                if (!hasPrefix(line, sentCurrent)) return null;
                delta.append(line, sentCurrent.length(), line.length());
                first = false;
            } else delta.append(line);
            delta.append('\n');
        }
        return delta.append(currentLine).toString();
    }

    public void markFrame() {
        sentFrom = viewFrom;
        sentLines = Math.max(0, lines.size() - viewFrom);
        sentCurrent = currentLine.toString();
    }

    private int frameFrom(int viewLines) {
        if (lines.size() - viewFrom > Math.max(0, viewLines) + VIEW_SLACK)
            viewFrom = Math.max(0, lines.size() - Math.max(0, viewLines));
        if (viewFrom > lines.size()) viewFrom = 0;
        return viewFrom;
    }

    private static boolean hasPrefix(CharSequence text, String prefix) {
        if (text.length() < prefix.length()) return false;
        for (int i = 0; i < prefix.length(); i++)
            if (text.charAt(i) != prefix.charAt(i)) return false;
        return true;
    }

    public String dumpTranscript(int maxChars) {
        if (maxChars <= 0) return "";
        ArrayDeque<String> tail = new ArrayDeque<>();
        int length = currentLine.length();
        Iterator<String> iterator = lines.descendingIterator();
        while (length < maxChars && iterator.hasNext()) {
            String line = iterator.next();
            tail.addFirst(line);
            length += line.length() + 1;
        }
        StringBuilder kept = new StringBuilder(length);
        for (String line : tail) kept.append(line).append('\n');
        kept.append(currentLine);
        return kept.substring(Math.max(0, kept.length() - maxChars));
    }
}
