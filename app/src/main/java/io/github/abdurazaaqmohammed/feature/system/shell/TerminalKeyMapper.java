package io.github.abdurazaaqmohammed.feature.system.shell;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java key sequence, font-zoom, exit-code formatting, and Termux / {@code /data/local/tmp}
 * command helpers for {@link io.github.abdurazaaqmohammed.ui.system.shell.CommandShellActivity}.
 */
public final class TerminalKeyMapper {

    public static final String LOCAL_TMP_DIR = "/data/local/tmp";
    public static final String TERMUX_PACKAGE = "com.termux";
    public static final String TERMUX_RUN_COMMAND_ACTION = "com.termux.RUN_COMMAND";
    public static final String TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService";
    public static final String TERMUX_BASH_PATH = "/data/data/com.termux/files/usr/bin/bash";
    public static final float MIN_FONT_SP = 9f;
    public static final float MAX_FONT_SP = 24f;
    public static final float DEFAULT_FONT_SP = 12f;

    public enum Key {
        ESC,
        TAB,
        CTRL,
        ALT,
        UP,
        DOWN,
        LEFT,
        RIGHT,
        PGUP,
        PGDN,
        HOME,
        END
    }

    private TerminalKeyMapper() {
    }

    @NonNull
    public static String escapeSequenceFor(@NonNull Key key) {
        switch (key) {
            case ESC:
                return "\u001B";
            case TAB:
                return "\t";
            case UP:
                return "\u001B[A";
            case DOWN:
                return "\u001B[B";
            case RIGHT:
                return "\u001B[C";
            case LEFT:
                return "\u001B[D";
            case HOME:
                return "\u001B[H";
            case END:
                return "\u001B[F";
            case PGUP:
                return "\u001B[5~";
            case PGDN:
                return "\u001B[6~";
            case CTRL:
            case ALT:
            default:
                return "";
        }
    }

    /** xterm modifiers: Alt adds 2, Ctrl adds 4 to the default modifier value of 1. */
    @NonNull
    public static String escapeSequenceFor(@NonNull Key key, boolean ctrl, boolean alt) {
        if (!ctrl && !alt) return escapeSequenceFor(key);
        int modifier = 1 + (alt ? 2 : 0) + (ctrl ? 4 : 0);
        switch (key) {
            case UP: return "\u001B[1;" + modifier + "A";
            case DOWN: return "\u001B[1;" + modifier + "B";
            case RIGHT: return "\u001B[1;" + modifier + "C";
            case LEFT: return "\u001B[1;" + modifier + "D";
            case HOME: return "\u001B[1;" + modifier + "H";
            case END: return "\u001B[1;" + modifier + "F";
            case PGUP: return "\u001B[5;" + modifier + "~";
            case PGDN: return "\u001B[6;" + modifier + "~";
            default:
                String seq = escapeSequenceFor(key);
                return alt && !seq.isEmpty() ? applyAlt(seq) : seq;
        }
    }

    @Nullable
    public static String applyModifiers(char ch, boolean ctrl, boolean alt) {
        String seq = ctrl ? applyCtrl(ch) : String.valueOf(ch);
        return seq != null && alt ? applyAlt(seq) : seq;
    }

    @Nullable
    public static String applyCtrl(char ch) {
        char upper = Character.toUpperCase(ch);
        if (upper >= 'A' && upper <= 'Z') {
            return String.valueOf((char) (upper - 'A' + 1));
        }
        switch (ch) {
            case '@':
            case ' ':
                return "\u0000";
            case '[':
                return "\u001B";
            case '\\':
                return "\u001C";
            case ']':
                return "\u001D";
            case '^':
                return "\u001E";
            case '_':
                return "\u001F";
            default:
                return null;
        }
    }

    @NonNull
    public static String applyAlt(@Nullable String input) {
        return input == null ? "\u001B" : ("\u001B" + input);
    }

    public static float clampFontSizeSp(float sp) {
        return Math.max(MIN_FONT_SP, Math.min(MAX_FONT_SP, sp));
    }

    @NonNull
    public static String formatExitBadge(int exitCode) {
        return "EXIT " + exitCode;
    }

    @NonNull
    public static String[] buildTermuxArguments(@Nullable String command) {
        String safe = (command == null || command.trim().isEmpty()) ? "pwd && ls -la" : command.trim();
        return new String[]{"-c", safe};
    }
}
