package io.github.ratul.topactivity.analysis;

import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Size;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Captures AccessibilityNodeInfo trees into immutable UI snapshots.
 */
public final class AndroidUiCapture {

    public static final int MAX_DEPTH = 128;
    public static final int MAX_NODES = 5000;
    public static final long MAX_DURATION_MS = 15000L;
    // Limit relation lookups because each lookup can cross a Binder call.
    private static final int MAX_REFERENCE_LOOKUPS = 512;
    private static final int REF_LABEL_FOR = 0;
    private static final int REF_LABELED_BY = 1;
    private static final int REF_TRAVERSAL_BEFORE = 2;
    private static final int REF_TRAVERSAL_AFTER = 3;

    private AndroidUiCapture() {
    }

    public static UiSnapshot capture(AccessibilityNodeInfo root,
                                     int screenWidth,
                                     int screenHeight,
                                     float density,
                                     int orientation,
                                     long contentVersion) {
        if (root == null) return null;
        long start = SystemClock.uptimeMillis();
        CaptureState state = new CaptureState(start);
        UiNode rootNode = captureNode(root, 0, 0, state);
        if (rootNode == null) return null;
        long elapsed = SystemClock.uptimeMillis() - start;
        return new UiSnapshot(rootNode, System.currentTimeMillis(), elapsed, contentVersion,
                rootNode.packageName, rootNode.className, screenWidth, screenHeight,
                density, orientation, state.truncated, state.skippedChildren);
    }

    private static UiNode captureNode(AccessibilityNodeInfo node, int depth, int siblingIndex,
                                      CaptureState state) {
        if (node == null) return null;
        if (state.nodes >= MAX_NODES) {
            state.truncated = true;
            return null;
        }
        if (SystemClock.uptimeMillis() - state.startMillis > MAX_DURATION_MS) {
            state.truncated = true;
            return null;
        }
        try {
            Rect boundsRect = new Rect();
            node.getBoundsInScreen(boundsRect);
            UiBounds bounds = toBounds(boundsRect);

            Rect parentRect = new Rect();
            node.getBoundsInParent(parentRect);
            UiBounds boundsInParent = toBounds(parentRect);

            UiBounds boundsInWindow = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Rect windowRect = new Rect();
                node.getBoundsInWindow(windowRect);
                boundsInWindow = toBounds(windowRect);
            }

            int declaredChildren = node.getChildCount();
            boolean hasLabelText = !UiText.isBlank(node.getText())
                    || !UiText.isBlank(node.getContentDescription());
            boolean interactive = node.isClickable() || node.isLongClickable()
                    || node.isFocusable() || node.isCheckable() || node.isEditable()
                    || node.isScrollable();
            String labelForRef = hasLabelText
                    ? captureReference(node, REF_LABEL_FOR, state) : "";
            String labeledByRef = interactive || !hasLabelText
                    ? captureReference(node, REF_LABELED_BY, state) : "";
            String traversalBeforeRef = interactive
                    ? captureReference(node, REF_TRAVERSAL_BEFORE, state) : "";
            String traversalAfterRef = interactive
                    ? captureReference(node, REF_TRAVERSAL_AFTER, state) : "";
            UiNode.Builder builder = new UiNode.Builder(bounds,
                    UiText.sanitize(node.getClassName()),
                    UiText.sanitize(node.getPackageName()))
                    .boundsInParent(boundsInParent)
                    .boundsInWindow(boundsInWindow)
                    .resourceId(UiText.sanitize(node.getViewIdResourceName()))
                    .text(UiText.sanitize(node.getText()))
                    .contentDescription(UiText.sanitize(node.getContentDescription()))
                    .error(UiText.sanitize(node.getError()))
                    .visibleToUser(node.isVisibleToUser())
                    .enabled(node.isEnabled())
                    .focusable(node.isFocusable())
                    .focused(node.isFocused())
                    .accessibilityFocused(node.isAccessibilityFocused())
                    .clickable(node.isClickable())
                    .longClickable(node.isLongClickable())
                    .checkable(node.isCheckable())
                    .checked(node.isChecked())
                    .selected(node.isSelected())
                    .scrollable(node.isScrollable())
                    .password(node.isPassword())
                    .editable(node.isEditable())
                    .multiLine(node.isMultiLine())
                    .contextClickable(node.isContextClickable())
                    .canOpenPopup(node.canOpenPopup())
                    .contentInvalid(node.isContentInvalid())
                    .labelForRef(labelForRef)
                    .labeledByRef(labeledByRef)
                    .traversalBeforeRef(traversalBeforeRef)
                    .traversalAfterRef(traversalAfterRef)
                    .inputType(node.getInputType())
                    .liveRegion(node.getLiveRegion())
                    .movementGranularities(node.getMovementGranularities())
                    .textSelectionStart(node.getTextSelectionStart())
                    .textSelectionEnd(node.getTextSelectionEnd())
                    .maxTextLength(node.getMaxTextLength())
                    .declaredChildCount(declaredChildren)
                    .windowId(node.getWindowId())
                    .rangeInfo(formatRangeInfo(node.getRangeInfo()))
                    .collectionInfo(formatCollectionInfo(node.getCollectionInfo()))
                    .collectionItemInfo(formatCollectionItemInfo(node.getCollectionItemInfo()))
                    .extras(formatExtras(node.getExtras()))
                    .siblingIndex(siblingIndex);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                builder.drawingOrder(node.getDrawingOrder())
                        .importantForAccessibility(node.isImportantForAccessibility());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.hintText(UiText.sanitize(node.getHintText()))
                        .showingHintText(node.isShowingHintText())
                        .availableExtraData(formatExtraData(node.getAvailableExtraData()));
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                builder.paneTitle(UiText.sanitize(node.getPaneTitle()))
                        .tooltipText(UiText.sanitize(node.getTooltipText()))
                        .heading(node.isHeading())
                        .dismissable(node.isDismissable())
                        .screenReaderFocusable(node.isScreenReaderFocusable());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.textEntryKey(node.isTextEntryKey());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.stateDescription(UiText.sanitize(node.getStateDescription()))
                        .extraRenderingInfo(formatExtraRenderingInfo(node.getExtraRenderingInfo()));
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                builder.uniqueId(UiText.sanitize(node.getUniqueId()))
                        .textSelectable(node.isTextSelectable());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                builder.containerTitle(UiText.sanitize(node.getContainerTitle()))
                        .accessibilityDataSensitive(node.isAccessibilityDataSensitive())
                        .requestInitialAccessibilityFocus(node.hasRequestInitialAccessibilityFocus());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                builder.granularScrollingSupported(node.isGranularScrollingSupported());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                builder.fieldRequired(node.isFieldRequired())
                        .supplementalDescription(UiText.sanitize(node.getSupplementalDescription()));
            }

            List<AccessibilityNodeInfo.AccessibilityAction> actionList = node.getActionList();
            if (actionList != null) {
                for (AccessibilityNodeInfo.AccessibilityAction action : actionList) {
                    if (action == null) continue;
                    builder.action(new UiAction(action.getId(),
                            UiText.sanitize(action.getLabel(), 512),
                            UiText.sanitize(action.toString(), 512)));
                }
            }

            state.nodes++;
            if (declaredChildren > 0) {
                if (depth >= MAX_DEPTH - 1) {
                    state.truncated = true;
                    state.skippedChildren += declaredChildren;
                } else {
                    for (int i = 0; i < declaredChildren; i++) {
                        if (state.nodes >= MAX_NODES
                                || SystemClock.uptimeMillis() - state.startMillis > MAX_DURATION_MS) {
                            state.truncated = true;
                            state.skippedChildren += declaredChildren - i;
                            break;
                        }
                        AccessibilityNodeInfo child = null;
                        try {
                            child = node.getChild(i);
                            if (child == null) {
                                state.skippedChildren++;
                                continue;
                            }
                            UiNode captured = captureNode(child, depth + 1, i, state);
                            if (captured != null) builder.child(captured);
                        } catch (RuntimeException e) {
                            state.skippedChildren++;
                        } finally {
                            if (child != null) {
                                try {
                                    child.recycle();
                                } catch (RuntimeException ignored) {
                                }
                            }
                        }
                    }
                }
            }
            return builder.build();
        } catch (RuntimeException e) {
            state.skippedChildren++;
            return null;
        }
    }

    private static UiBounds toBounds(Rect rect) {
        if (rect == null) return UiBounds.empty();
        return new UiBounds(rect.left, rect.top, rect.right, rect.bottom);
    }

    private static String formatRangeInfo(AccessibilityNodeInfo.RangeInfo info) {
        if (info == null) return "";
        return "type=" + rangeTypeName(info.getType())
                + ", min=" + info.getMin()
                + ", max=" + info.getMax()
                + ", current=" + info.getCurrent();
    }

    private static String rangeTypeName(int type) {
        switch (type) {
            case AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT: return "INT";
            case AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT: return "FLOAT";
            default: return "UNKNOWN_" + type;
        }
    }

    private static String formatCollectionInfo(AccessibilityNodeInfo.CollectionInfo info) {
        if (info == null) return "";
        StringBuilder out = new StringBuilder();
        out.append("rows=").append(info.getRowCount())
                .append(", columns=").append(info.getColumnCount())
                .append(", hierarchical=").append(info.isHierarchical())
                .append(", selectionMode=").append(selectionModeName(info.getSelectionMode()));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            out.append(", itemCount=").append(info.getItemCount())
                    .append(", importantForAccessibilityItemCount=")
                    .append(info.getImportantForAccessibilityItemCount());
        }
        return out.toString();
    }

    private static String selectionModeName(int mode) {
        switch (mode) {
            case AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_NONE: return "NONE";
            case AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE: return "SINGLE";
            case AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_MULTIPLE: return "MULTIPLE";
            default: return "UNKNOWN_" + mode;
        }
    }

    private static String formatCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo info) {
        if (info == null) return "";
        StringBuilder out = new StringBuilder();
        out.append("row=").append(info.getRowIndex())
                .append(", rowSpan=").append(info.getRowSpan())
                .append(", column=").append(info.getColumnIndex())
                .append(", columnSpan=").append(info.getColumnSpan())
                .append(", heading=").append(info.isHeading())
                .append(", selected=").append(info.isSelected());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            String rowTitle = info.getRowTitle();
            String columnTitle = info.getColumnTitle();
            if (!UiText.isBlank(rowTitle)) {
                out.append(", rowTitle=").append(UiText.sanitize(rowTitle, 256));
            }
            if (!UiText.isBlank(columnTitle)) {
                out.append(", columnTitle=").append(UiText.sanitize(columnTitle, 256));
            }
        }
        return out.toString();
    }

    private static String captureReference(AccessibilityNodeInfo node, int kind,
                                           CaptureState state) {
        if (state.referenceLookupsRemaining <= 0) return "";
        state.referenceLookupsRemaining--;
        try {
            AccessibilityNodeInfo ref;
            switch (kind) {
                case REF_LABEL_FOR:
                    ref = node.getLabelFor();
                    break;
                case REF_LABELED_BY:
                    ref = node.getLabeledBy();
                    break;
                case REF_TRAVERSAL_BEFORE:
                    ref = node.getTraversalBefore();
                    break;
                default:
                    ref = node.getTraversalAfter();
                    break;
            }
            return formatReference(ref);
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String formatReference(AccessibilityNodeInfo ref) {
        if (ref == null) return "";
        try {
            StringBuilder out = new StringBuilder();
            out.append("windowId=").append(ref.getWindowId());
            appendField(out, "package", UiText.sanitize(ref.getPackageName(), 256));
            appendField(out, "class", UiText.sanitize(ref.getClassName(), 256));
            appendField(out, "id", UiText.sanitize(ref.getViewIdResourceName(), 256));
            appendField(out, "text", UiText.sanitize(ref.getText(), 512));
            appendField(out, "description", UiText.sanitize(ref.getContentDescription(), 512));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appendField(out, "uniqueId", UiText.sanitize(ref.getUniqueId(), 256));
            }
            Rect rect = new Rect();
            ref.getBoundsInScreen(rect);
            out.append(", bounds=[").append(rect.left).append(',').append(rect.top)
                    .append("][").append(rect.right).append(',').append(rect.bottom).append(']');
            return out.toString();
        } catch (RuntimeException e) {
            return "";
        } finally {
            try {
                ref.recycle();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void appendField(StringBuilder out, String name, String value) {
        if (!UiText.isBlank(value)) out.append(", ").append(name).append('=').append(value);
    }

    private static String formatExtraData(List<String> data) {
        if (data == null || data.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (String item : data) {
            if (count >= 50 || out.length() >= 4000) break;
            String value = UiText.sanitize(item, 256);
            if (value.isEmpty()) continue;
            if (out.length() > 0) out.append(", ");
            out.append(value);
            count++;
        }
        if (data.size() > count) out.append(", ...");
        return out.toString();
    }

    private static String formatExtraRenderingInfo(AccessibilityNodeInfo.ExtraRenderingInfo info) {
        if (info == null) return "";
        try {
            StringBuilder out = new StringBuilder();
            Size layoutSize = info.getLayoutSize();
            if (layoutSize != null) {
                out.append("layout=").append(layoutSize.getWidth()).append('x')
                        .append(layoutSize.getHeight()).append(", ");
            }
            out.append("alpha=").append(String.format(Locale.ROOT, "%.2f", info.getAlpha()))
                    .append(", textSizePx=").append(String.format(Locale.ROOT, "%.2f",
                            info.getTextSizeInPx()))
                    .append(", textSizeUnit=").append(info.getTextSizeUnit())
                    .append(", backgroundColor=").append(formatColor(info.getBackgroundColor()))
                    .append(", textColor=").append(formatColor(info.getTextColor()))
                    .append(", hintTextColor=").append(formatColor(info.getHintTextColor()))
                    .append(", linkTextColor=").append(formatColor(info.getLinkTextColor()));
            return out.toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String formatColor(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    private static String formatExtras(Bundle extras) {
        if (extras == null || extras.isEmpty()) return "";
        try {
            List<String> keys = new ArrayList<>(extras.keySet());
            Collections.sort(keys);
            StringBuilder out = new StringBuilder();
            int count = 0;
            for (String key : keys) {
                if (count >= 50 || out.length() >= 4000) break;
                Object value;
                try {
                    value = extras.get(key);
                } catch (RuntimeException e) {
                    value = "<unreadable>";
                }
                if (count > 0) out.append('\n');
                out.append(key).append('=').append(UiText.sanitize(String.valueOf(value), 600));
                count++;
            }
            if (keys.size() > count) out.append("\n... ").append(keys.size() - count).append(" more");
            return out.toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static final class CaptureState {
        final long startMillis;
        int nodes;
        int skippedChildren;
        int referenceLookupsRemaining = MAX_REFERENCE_LOOKUPS;
        boolean truncated;

        CaptureState(long startMillis) {
            this.startMillis = startMillis;
        }
    }
}
