package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.List;

/**
 * Human-readable names for accessibility action IDs.
 */
public final class UiActions {

    private UiActions() {
    }

    public static String actionName(int id) {
        switch (id) {
            case 1: return "ACTION_FOCUS";
            case 2: return "ACTION_CLEAR_FOCUS";
            case 4: return "ACTION_SELECT";
            case 8: return "ACTION_CLEAR_SELECTION";
            case 16: return "ACTION_CLICK";
            case 32: return "ACTION_LONG_CLICK";
            case 64: return "ACTION_ACCESSIBILITY_FOCUS";
            case 128: return "ACTION_CLEAR_ACCESSIBILITY_FOCUS";
            case 256: return "ACTION_NEXT_AT_MOVEMENT_GRANULARITY";
            case 512: return "ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY";
            case 1024: return "ACTION_NEXT_HTML_ELEMENT";
            case 2048: return "ACTION_PREVIOUS_HTML_ELEMENT";
            case 4096: return "ACTION_SCROLL_FORWARD";
            case 8192: return "ACTION_SCROLL_BACKWARD";
            case 16384: return "ACTION_COPY";
            case 32768: return "ACTION_PASTE";
            case 65536: return "ACTION_CUT";
            case 131072: return "ACTION_SET_SELECTION";
            case 262144: return "ACTION_EXPAND";
            case 524288: return "ACTION_COLLAPSE";
            case 1048576: return "ACTION_DISMISS";
            case 2097152: return "ACTION_SET_TEXT";
            case 16908342: return "ACTION_SHOW_ON_SCREEN";
            case 16908343: return "ACTION_SCROLL_TO_POSITION";
            case 16908344: return "ACTION_SCROLL_UP";
            case 16908345: return "ACTION_SCROLL_DOWN";
            case 16908346: return "ACTION_SCROLL_LEFT";
            case 16908347: return "ACTION_SCROLL_RIGHT";
            case 16908348: return "ACTION_CONTEXT_CLICK";
            case 16908349: return "ACTION_SET_PROGRESS";
            case 16908353: return "ACTION_PRESS_AND_HOLD";
            case 16908354: return "ACTION_MOVE_WINDOW";
            case 16908356: return "ACTION_SHOW_TOOLTIP";
            case 16908357: return "ACTION_HIDE_TOOLTIP";
            case 16908358: return "ACTION_IME_ENTER";
            case 16908359: return "ACTION_DRAG_START";
            case 16908360: return "ACTION_DRAG_DROP";
            case 16908361: return "ACTION_DRAG_CANCEL";
            default: return "ACTION_" + id;
        }
    }

    public static String hexId(int id) {
        return "0x" + Integer.toHexString(id).toUpperCase();
    }

    public static String describe(UiAction action) {
        if (action == null) return "";
        StringBuilder out = new StringBuilder();
        out.append(actionName(action.id)).append(" (").append(action.id)
                .append(", ").append(hexId(action.id)).append(')');
        if (!UiText.isBlank(action.label)) {
            out.append(" · label=").append(action.label);
        }
        if (!UiText.isBlank(action.description)) {
            out.append(" · ").append(action.description);
        }
        return out.toString();
    }

    public static String movementGranularities(int mask) {
        List<String> parts = new ArrayList<>();
        if ((mask & 1) != 0) parts.add("CHARACTER");
        if ((mask & 2) != 0) parts.add("WORD");
        if ((mask & 4) != 0) parts.add("LINE");
        if ((mask & 8) != 0) parts.add("PAGE");
        if ((mask & 16) != 0) parts.add("PARAGRAPH");
        if (parts.isEmpty()) return "NONE";
        return String.join(" | ", parts) + " (" + hexId(mask) + ")";
    }

    public static String liveRegion(int mode) {
        switch (mode) {
            case 0: return "NONE";
            case 1: return "POLITE";
            case 2: return "ASSERTIVE";
            default: return "UNKNOWN (" + mode + ")";
        }
    }

    public static String inputType(int type) {
        int inputClass = type & 0x0000000F;
        String className;
        switch (inputClass) {
            case 0: className = "NULL"; break;
            case 1: className = "TEXT"; break;
            case 2: className = "NUMBER"; break;
            case 3: className = "PHONE"; break;
            case 4: className = "DATETIME"; break;
            default: className = "CLASS_" + inputClass; break;
        }
        return "TYPE_CLASS_" + className + " (" + type + ", " + hexId(type) + ")";
    }
}
