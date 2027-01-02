package io.github.abdurazaaqmohammed.feature.system.linux;

/**
 * Removes what a program writes for a terminal that can move a cursor, because a TextView cannot.
 *
 * <p>Colours, window titles and the like are dropped; the text they decorate is kept. A plain
 * text view can honour a few controls, so they are passed on as markers. {@code \r} redraws the
 * line it is on, and {@code \b} is applied here to the text this stream produced. ESC [ A
 * moves the cursor up one row so a progress bar can redraw a multi-line frame in place. A real
 * terminal would also need the screen to be addressed; full-screen programs are therefore out
 * of scope: their output is readable, their layout is not.
 *
 * <p>One instance follows one stream. It keeps the state of a sequence that was cut in two by a
 * read, so no escape sequence ever ends up on screen because it straddled a buffer boundary.
 */
public final class AnsiStripper {

    private static final char ESCAPE = '\u001b';
    private static final char BELL = '\u0007';
    private static final char BACKSPACE = '\b';

    /**
     * Stands for "erase from the cursor to the end of the line", which is what ESC [ K means. The
     * screen cannot resize a line on its own, so it needs the marker instead of the sequence.
     *
     * <p>The markers live in the private use area: a NUL byte used to stand for this one, which
     * made every NUL that a program wrote erase the rest of the line.
     */
    public static final char CLEAR_TO_END = '\uE000';

    /** Stands for "erase the whole screen", which is what ESC [ 2 J and ESC [ 3 J mean. */
    public static final char CLEAR_SCREEN = '\uE001';

    /**
     * Stands for "move the cursor up one row", which is what ESC [ A means. A progress bar that
     * is too wide for one line redraws its frame with it; without it every frame adds rows.
     */
    public static final char CURSOR_UP = '\uE002';

    /** Neither a NUL byte nor a marker is text that a program meant to show. */
    private static boolean isMarker(char c) {
        return c == 0 || c == CLEAR_TO_END || c == CLEAR_SCREEN || c == CURSOR_UP;
    }

    /** Nothing special is being read. */
    private static final int TEXT = 0;
    /** After ESC: the next character selects the kind of sequence. */
    private static final int ESCAPE_SEEN = 1;
    /** Inside ESC [ ... , which ends with a byte in 0x40..0x7e. */
    private static final int CONTROL_SEQUENCE = 2;
    /** Inside ESC ] ... , a string that ends with a bell or with ESC \ . */
    private static final int STRING_SEQUENCE = 3;
    /** ESC seen inside a string sequence: a backslash ends it, anything else continues it. */
    private static final int STRING_ESCAPE = 4;
    /** Inside ESC ( B : a character set is selected by a third character, which is not text. */
    private static final int CHARSET_SEQUENCE = 5;

    private final StringBuilder out = new StringBuilder();

    /** CSI parameters seen so far, needed to tell a plain ESC [ K from the rarer ESC [ 1 K . */
    private final StringBuilder csi = new StringBuilder();

    private int state = TEXT;

    /** Strips one chunk and returns the text that is to be shown for it. */
    public String feed(String chunk) {
        out.setLength(0);
        for (int i = 0; i < chunk.length(); i++) {
            char c = chunk.charAt(i);
            switch (state) {
                case TEXT:
                    if (isMarker(c)) {
                        // Control data, not text: a program that writes a NUL or a marker of its
                        // own must not be able to erase the line or the screen with it.
                        break;
                    } else if (c == ESCAPE) {
                        state = ESCAPE_SEEN;
                    } else if (c == BACKSPACE) {
                        out.append(c);
                    } else if (c == BELL) {
                        // A bell is a sound, not a character.
                        break;
                    } else {
                        out.append(c);
                    }
                    break;
                case ESCAPE_SEEN:
                    if (c == '[') {
                        csi.setLength(0);
                        state = CONTROL_SEQUENCE;
                    } else if (c == ']') {
                        state = STRING_SEQUENCE;
                    } else if (c == '(' || c == ')' || c == '*' || c == '+' || c == '-'
                            || c == '.' || c == '/') {
                        // ESC ( B selects a character set: its third character is not text and
                        // would otherwise show up as a letter in the middle of the output.
                        state = CHARSET_SEQUENCE;
                    } else if (c == ESCAPE) {
                        // A second ESC restarts the sequence.
                        break;
                    } else {
                        // Two-character sequences such as ESC M or ESC = carry nothing to show.
                        state = TEXT;
                    }
                    break;
                case CHARSET_SEQUENCE:
                    state = TEXT;
                    break;
                case CONTROL_SEQUENCE:
                    if (c >= 0x40 && c <= 0x7e) {
                        // The parameters decide how much is erased; the plain sequence and 0 are
                        // the same thing in the standard and erase to the end of the line.
                        String parameters = csi.toString();
                        if (c == 'K') {
                            if (parameters.isEmpty() || parameters.equals("0")) {
                                // A line drawn over a longer one keeps the old tail unless the
                                // program erases the rest: pass that on to the screen.
                                out.append(CLEAR_TO_END);
                            } else if (parameters.equals("2")) {
                                // Erase the whole line: a carriage return followed by an erase to
                                // the end leaves the same empty line.
                                out.append('\r').append(CLEAR_TO_END);
                            }
                        } else if (c == 'J') {
                            if (parameters.isEmpty() || parameters.equals("0")) {
                                out.append(CLEAR_TO_END);
                            } else if (parameters.equals("2") || parameters.equals("3")) {
                                // clear(1) and a full screen redraw both start from a blank screen.
                                out.append(CLEAR_SCREEN);
                            }
                        } else if (c == 'A') {
                            for (int n = cursorUpCount(parameters); n > 0; n--) {
                                out.append(CURSOR_UP);
                            }
                        }
                        state = TEXT;
                    } else if (csi.length() < 16) {
                        csi.append(c);
                    }
                    break;
                case STRING_SEQUENCE:
                    if (c == BELL) {
                        state = TEXT;
                    } else if (c == ESCAPE) {
                        state = STRING_ESCAPE;
                    }
                    break;
                case STRING_ESCAPE:
                    state = c == '\\' ? TEXT : STRING_SEQUENCE;
                    break;
                default:
                    state = TEXT;
                    break;
            }
        }
        return out.toString();
    }

    /** ESC [ A and ESC [ 1 A move up one row; a larger plain number moves that many rows. */
    private static int cursorUpCount(String parameters) {
        if (parameters.isEmpty() || parameters.equals("0")) return 1;
        int count = 0;
        for (int i = 0; i < parameters.length(); i++) {
            char c = parameters.charAt(i);
            if (c < '0' || c > '9') return 1;
            count = count * 10 + (c - '0');
            if (count > 64) return 64;
        }
        return count == 0 ? 1 : count;
    }
}