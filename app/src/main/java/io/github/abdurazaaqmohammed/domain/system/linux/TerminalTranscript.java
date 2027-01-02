package io.github.abdurazaaqmohammed.domain.system.linux;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Bounded transcript and incremental frame rules, independent of Android. */
public class TerminalTranscript {
    public static final int MAX_LINES = 4000;
    public static final int MAX_CELL_CHARS = 4000;
    private static final int TAB_WIDTH = 8;
    private static final int VIEW_SLACK = 60;
    public final ArrayDeque<String> lines = new ArrayDeque<>();
    public final StringBuilder currentLine = new StringBuilder();
    public int cursor;
    /** Column of the cursor, counted in screen cells rather than in characters. */
    public int cursorCol;
    public int viewFrom;
    public int sentFrom = -1;
    public int sentLines;
    public String sentCurrent = "";
    /** Reused tail buffer. Only touched on the main thread, like the fields above. */
    private final ArrayList<String> frameScratch = new ArrayList<>();

    public boolean hasContent() {
        return !lines.isEmpty() || currentLine.length() > 0;
    }

    public void clearTranscript() {
        lines.clear();
        currentLine.setLength(0);
        cursor = 0;
        cursorCol = 0;
        viewFrom = 0;
        sentFrom = -1;
    }

    public void consume(CharSequence text, char clearToEnd) {
        consume(text, clearToEnd, Character.MIN_VALUE);
    }

    /**
     * Consumes what a terminal wrote. {@code clearToEnd} erases the rest of the line and
     * {@code clearScreen} erases everything; a NUL character turns the screen clear off.
     */
    public void consume(CharSequence text, char clearToEnd, char clearScreen) {
        consume(text, clearToEnd, clearScreen, Character.MIN_VALUE);
    }

    /**
     * Consumes what a terminal wrote. {@code clearToEnd} erases the rest of the line,
     * {@code clearScreen} erases everything, and {@code cursorUp} moves the cursor one row up so
     * a multi-line frame can be drawn again in place. A NUL character turns the screen clear off.
     */
    public void consume(CharSequence text, char clearToEnd, char clearScreen, char cursorUp) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                cursor = 0;
                cursorCol = 0;
            } else if (c == '\n') {
                lines.addLast(currentLine.toString());
                currentLine.setLength(0);
                cursor = 0;
                cursorCol = 0;
                if (lines.size() > MAX_LINES) {
                    lines.removeFirst();
                    sentFrom = -1;
                }
            } else if (c == '\b') {
                backspace();
            } else if (c == clearToEnd) {
                currentLine.setLength(cursor);
            } else if (clearScreen != Character.MIN_VALUE && c == clearScreen) {
                // clear(1) starts from a blank screen, so the rows above go as well.
                lines.clear();
                currentLine.setLength(0);
                cursor = 0;
                cursorCol = 0;
                viewFrom = 0;
                sentFrom = -1;
            } else if (cursorUp != Character.MIN_VALUE && c == cursorUp) {
                // Step back onto the previous row so the next frame overwrites it.
                if (cursor == 0 && currentLine.length() == 0 && !lines.isEmpty()) {
                    currentLine.append(lines.removeLast());
                    cursor = 0;
                    cursorCol = 0;
                    // A row left the committed list, so no delta can describe the screen now.
                    sentFrom = -1;
                }
            } else if (c == '\t') {
                // Stop on the next tab stop of the row that the terminal shows.
                int spaces = TAB_WIDTH - cursorCol % TAB_WIDTH;
                for (int j = 0; j < spaces; j++) writeChar(' ');
            } else if (c >= ' ') writeChar(c);
        }
    }

    /** Removes the previous character. A surrogate pair is removed as one unit. */
    private void backspace() {
        if (cursor == 0) return;
        int chars = 1;
        int code = currentLine.charAt(cursor - 1);
        if (Character.isLowSurrogate(currentLine.charAt(cursor - 1)) && cursor > 1
                && Character.isHighSurrogate(currentLine.charAt(cursor - 2))) {
            chars = 2;
            code = Character.toCodePoint(currentLine.charAt(cursor - 2), currentLine.charAt(cursor - 1));
        }
        currentLine.delete(cursor - chars, cursor);
        cursor -= chars;
        cursorCol = Math.max(0, cursorCol - cellWidth(code));
    }

    private void writeChar(char c) {
        boolean pair = Character.isLowSurrogate(c) && cursor > 0
                && Character.isHighSurrogate(currentLine.charAt(cursor - 1));
        if (cursor >= MAX_CELL_CHARS && !pair) {
            lines.addLast(currentLine.toString());
            currentLine.setLength(0);
            cursor = 0;
            cursorCol = 0;
            if (lines.size() > MAX_LINES) lines.removeFirst();
            sentFrom = -1;
        }
        if (pair) currentLine.insert(cursor, c);
        else if (cursor < currentLine.length()) {
            int end = cursor + Character.charCount(Character.codePointAt(currentLine, cursor));
            currentLine.replace(cursor, end, String.valueOf(c));
        } else currentLine.append(c);
        cursor++;
        cursorCol += pair ? cellWidth(Character.toCodePoint(currentLine.charAt(cursor - 2), c)) - 1 : cellWidth(c);
    }

    /** Screen cells that one character takes. Wide scripts and emoji take two cells. */
    private static int cellWidth(int code) {
        int type = Character.getType(code);
        if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                || type == Character.FORMAT) return 0;
        if (code < 0x1100) return 1;
        if (code <= 0x115F
                || (code >= 0x2E80 && code <= 0xA4CF && code != 0x303F)
                || (code >= 0xAC00 && code <= 0xD7A3)
                || (code >= 0xF900 && code <= 0xFAFF)
                || (code >= 0xFE30 && code <= 0xFE6F)
                || (code >= 0xFF00 && code <= 0xFF60)
                || (code >= 0xFFE0 && code <= 0xFFE6)
                || (code >= 0x1F300 && code <= 0x1F64F)
                || (code >= 0x1F900 && code <= 0x1F9FF)
                || (code >= 0x20000 && code <= 0x3FFFD)) return 2;
        return 1;
    }

    public String render(int viewLines) {
        List<String> window = tailFrom(frameFrom(viewLines));
        StringBuilder view = new StringBuilder();
        for (int i = 0; i < window.size(); i++) view.append(window.get(i)).append('\n');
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
        List<String> fresh = tailFrom(from + sentLines);
        if (fresh.size() != added) return null;
        String firstLine = fresh.get(0);
        if (!hasPrefix(firstLine, sentCurrent)) return null;
        StringBuilder delta = new StringBuilder();
        delta.append(firstLine, sentCurrent.length(), firstLine.length()).append('\n');
        for (int i = 1; i < fresh.size(); i++) delta.append(fresh.get(i)).append('\n');
        return delta.append(currentLine).toString();
    }

    /**
     * Copies the rows from {@code from} to the end into the shared scratch list, in order.
     * Walks the deque backwards so the cost follows the visible window, not the scrollback.
     */
    private List<String> tailFrom(int from) {
        frameScratch.clear();
        if (from < 0) from = 0;
        int count = lines.size() - from;
        if (count <= 0) return frameScratch;
        Iterator<String> tail = lines.descendingIterator();
        for (int i = 0; i < count && tail.hasNext(); i++) frameScratch.add(tail.next());
        Collections.reverse(frameScratch);
        return frameScratch;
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
