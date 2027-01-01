package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Accessibility node with tree metadata from UiSnapshot.
 */
public final class UiNode {

    public final UiBounds bounds;
    public final UiBounds boundsInParent;
    public final UiBounds boundsInWindow;
    public final String className;
    public final String packageName;
    public final String resourceId;
    public final String text;
    public final String contentDescription;
    public final String hintText;
    public final String paneTitle;
    public final String tooltipText;
    public final String stateDescription;
    public final String error;
    public final String uniqueId;
    public final boolean visibleToUser;
    public final boolean enabled;
    public final boolean focusable;
    public final boolean focused;
    public final boolean accessibilityFocused;
    public final boolean clickable;
    public final boolean longClickable;
    public final boolean checkable;
    public final boolean checked;
    public final boolean selected;
    public final boolean scrollable;
    public final boolean password;
    public final boolean editable;
    public final boolean multiLine;
    public final boolean heading;
    public final boolean dismissable;
    public final boolean contextClickable;
    public final boolean canOpenPopup;
    public final boolean contentInvalid;
    public final boolean showingHintText;
    public final boolean screenReaderFocusable;
    public final boolean textSelectable;
    public final boolean textEntryKey;
    public final boolean accessibilityDataSensitive;
    public final boolean granularScrollingSupported;
    public final boolean requestInitialAccessibilityFocus;
    public final boolean fieldRequired;
    public final boolean importantForAccessibility;
    public final int inputType;
    public final int liveRegion;
    public final int movementGranularities;
    public final int textSelectionStart;
    public final int textSelectionEnd;
    public final int maxTextLength;
    public final int declaredChildCount;
    public final int windowId;
    public final int drawingOrder;
    public final String containerTitle;
    public final String supplementalDescription;
    public final String availableExtraData;
    public final String extraRenderingInfo;
    public final String labelForRef;
    public final String labeledByRef;
    public final String traversalBeforeRef;
    public final String traversalAfterRef;
    public final String rangeInfo;
    public final String collectionInfo;
    public final String collectionItemInfo;
    public final String extras;
    public final List<UiAction> actions;
    public final List<UiNode> children;

    public UiNode parent;
    public int index = -1;
    public int depth;
    public int parentIndex = -1;
    public int siblingIndex;
    public int[] path = new int[0];

    private UiNode(Builder builder) {
        bounds = builder.bounds == null ? UiBounds.empty() : builder.bounds;
        boundsInParent = builder.boundsInParent;
        boundsInWindow = builder.boundsInWindow;
        className = builder.className == null ? "" : builder.className;
        packageName = builder.packageName == null ? "" : builder.packageName;
        resourceId = builder.resourceId == null ? "" : builder.resourceId;
        text = builder.text == null ? "" : builder.text;
        contentDescription = builder.contentDescription == null ? "" : builder.contentDescription;
        hintText = builder.hintText == null ? "" : builder.hintText;
        paneTitle = builder.paneTitle == null ? "" : builder.paneTitle;
        tooltipText = builder.tooltipText == null ? "" : builder.tooltipText;
        stateDescription = builder.stateDescription == null ? "" : builder.stateDescription;
        error = builder.error == null ? "" : builder.error;
        uniqueId = builder.uniqueId == null ? "" : builder.uniqueId;
        visibleToUser = builder.visibleToUser;
        enabled = builder.enabled;
        focusable = builder.focusable;
        focused = builder.focused;
        accessibilityFocused = builder.accessibilityFocused;
        clickable = builder.clickable;
        longClickable = builder.longClickable;
        checkable = builder.checkable;
        checked = builder.checked;
        selected = builder.selected;
        scrollable = builder.scrollable;
        password = builder.password;
        editable = builder.editable;
        multiLine = builder.multiLine;
        heading = builder.heading;
        dismissable = builder.dismissable;
        contextClickable = builder.contextClickable;
        canOpenPopup = builder.canOpenPopup;
        contentInvalid = builder.contentInvalid;
        showingHintText = builder.showingHintText;
        screenReaderFocusable = builder.screenReaderFocusable;
        textSelectable = builder.textSelectable;
        textEntryKey = builder.textEntryKey;
        accessibilityDataSensitive = builder.accessibilityDataSensitive;
        granularScrollingSupported = builder.granularScrollingSupported;
        requestInitialAccessibilityFocus = builder.requestInitialAccessibilityFocus;
        fieldRequired = builder.fieldRequired;
        importantForAccessibility = builder.importantForAccessibility;
        inputType = builder.inputType;
        liveRegion = builder.liveRegion;
        movementGranularities = builder.movementGranularities;
        textSelectionStart = builder.textSelectionStart;
        textSelectionEnd = builder.textSelectionEnd;
        maxTextLength = builder.maxTextLength;
        declaredChildCount = builder.declaredChildCount;
        windowId = builder.windowId;
        drawingOrder = builder.drawingOrder;
        containerTitle = builder.containerTitle == null ? "" : builder.containerTitle;
        supplementalDescription = builder.supplementalDescription == null
                ? "" : builder.supplementalDescription;
        availableExtraData = builder.availableExtraData == null ? "" : builder.availableExtraData;
        extraRenderingInfo = builder.extraRenderingInfo == null ? "" : builder.extraRenderingInfo;
        labelForRef = builder.labelForRef == null ? "" : builder.labelForRef;
        labeledByRef = builder.labeledByRef == null ? "" : builder.labeledByRef;
        traversalBeforeRef = builder.traversalBeforeRef == null ? "" : builder.traversalBeforeRef;
        traversalAfterRef = builder.traversalAfterRef == null ? "" : builder.traversalAfterRef;
        rangeInfo = builder.rangeInfo == null ? "" : builder.rangeInfo;
        collectionInfo = builder.collectionInfo == null ? "" : builder.collectionInfo;
        collectionItemInfo = builder.collectionItemInfo == null ? "" : builder.collectionItemInfo;
        extras = builder.extras == null ? "" : builder.extras;
        actions = Collections.unmodifiableList(new ArrayList<>(builder.actions));
        children = Collections.unmodifiableList(new ArrayList<>(builder.children));
        siblingIndex = builder.siblingIndex;
    }

    public boolean hasChildren() {
        return !children.isEmpty();
    }

    public UiNode child(int index) {
        if (index < 0 || index >= children.size()) return null;
        return children.get(index);
    }

    public boolean hasOwnLabel() {
        return !UiText.isBlank(text)
                || !UiText.isBlank(contentDescription)
                || !UiText.isBlank(hintText)
                || !UiText.isBlank(paneTitle)
                || !UiText.isBlank(stateDescription);
    }

    public boolean isLabeledInSubtree() {
        if (hasOwnLabel()) return true;
        for (UiNode child : children) {
            if (child.isLabeledInSubtree()) return true;
        }
        return false;
    }

    public String displayLabel() {
        if (!UiText.isBlank(contentDescription)) return contentDescription;
        if (!UiText.isBlank(text)) return text;
        String id = UiText.shortResourceId(resourceId);
        if (!id.isEmpty()) return id;
        return UiText.shortClassName(className);
    }

    public static final class Builder {
        private final UiBounds bounds;
        private final String className;
        private final String packageName;
        private UiBounds boundsInParent;
        private UiBounds boundsInWindow;
        private String resourceId = "";
        private String text = "";
        private String contentDescription = "";
        private String hintText = "";
        private String paneTitle = "";
        private String tooltipText = "";
        private String stateDescription = "";
        private String error = "";
        private String uniqueId = "";
        private boolean visibleToUser = true;
        private boolean enabled = true;
        private boolean focusable;
        private boolean focused;
        private boolean accessibilityFocused;
        private boolean clickable;
        private boolean longClickable;
        private boolean checkable;
        private boolean checked;
        private boolean selected;
        private boolean scrollable;
        private boolean password;
        private boolean editable;
        private boolean multiLine;
        private boolean heading;
        private boolean dismissable;
        private boolean contextClickable;
        private boolean canOpenPopup;
        private boolean contentInvalid;
        private boolean showingHintText;
        private boolean screenReaderFocusable;
        private boolean textSelectable;
        private boolean textEntryKey;
        private boolean accessibilityDataSensitive;
        private boolean granularScrollingSupported;
        private boolean requestInitialAccessibilityFocus;
        private boolean fieldRequired;
        private boolean importantForAccessibility = true;
        private int inputType;
        private int liveRegion;
        private int movementGranularities;
        private int textSelectionStart = -1;
        private int textSelectionEnd = -1;
        private int maxTextLength = -1;
        private int declaredChildCount;
        private int windowId = -1;
        private int drawingOrder;
        private String containerTitle = "";
        private String supplementalDescription = "";
        private String availableExtraData = "";
        private String extraRenderingInfo = "";
        private String labelForRef = "";
        private String labeledByRef = "";
        private String traversalBeforeRef = "";
        private String traversalAfterRef = "";
        private String rangeInfo = "";
        private String collectionInfo = "";
        private String collectionItemInfo = "";
        private String extras = "";
        private final List<UiAction> actions = new ArrayList<>();
        private final List<UiNode> children = new ArrayList<>();
        private int siblingIndex;

        public Builder(UiBounds bounds, String className, String packageName) {
            this.bounds = bounds;
            this.className = className;
            this.packageName = packageName;
        }

        public Builder boundsInParent(UiBounds value) { boundsInParent = value; return this; }
        public Builder boundsInWindow(UiBounds value) { boundsInWindow = value; return this; }
        public Builder resourceId(String value) { resourceId = value; return this; }
        public Builder text(String value) { text = value; return this; }
        public Builder contentDescription(String value) { contentDescription = value; return this; }
        public Builder hintText(String value) { hintText = value; return this; }
        public Builder paneTitle(String value) { paneTitle = value; return this; }
        public Builder tooltipText(String value) { tooltipText = value; return this; }
        public Builder stateDescription(String value) { stateDescription = value; return this; }
        public Builder error(String value) { error = value; return this; }
        public Builder uniqueId(String value) { uniqueId = value; return this; }
        public Builder visibleToUser(boolean value) { visibleToUser = value; return this; }
        public Builder enabled(boolean value) { enabled = value; return this; }
        public Builder focusable(boolean value) { focusable = value; return this; }
        public Builder focused(boolean value) { focused = value; return this; }
        public Builder accessibilityFocused(boolean value) { accessibilityFocused = value; return this; }
        public Builder clickable(boolean value) { clickable = value; return this; }
        public Builder longClickable(boolean value) { longClickable = value; return this; }
        public Builder checkable(boolean value) { checkable = value; return this; }
        public Builder checked(boolean value) { checked = value; return this; }
        public Builder selected(boolean value) { selected = value; return this; }
        public Builder scrollable(boolean value) { scrollable = value; return this; }
        public Builder password(boolean value) { password = value; return this; }
        public Builder editable(boolean value) { editable = value; return this; }
        public Builder multiLine(boolean value) { multiLine = value; return this; }
        public Builder heading(boolean value) { heading = value; return this; }
        public Builder dismissable(boolean value) { dismissable = value; return this; }
        public Builder contextClickable(boolean value) { contextClickable = value; return this; }
        public Builder canOpenPopup(boolean value) { canOpenPopup = value; return this; }
        public Builder contentInvalid(boolean value) { contentInvalid = value; return this; }
        public Builder showingHintText(boolean value) { showingHintText = value; return this; }
        public Builder screenReaderFocusable(boolean value) { screenReaderFocusable = value; return this; }
        public Builder textSelectable(boolean value) { textSelectable = value; return this; }
        public Builder textEntryKey(boolean value) { textEntryKey = value; return this; }
        public Builder accessibilityDataSensitive(boolean value) { accessibilityDataSensitive = value; return this; }
        public Builder granularScrollingSupported(boolean value) { granularScrollingSupported = value; return this; }
        public Builder requestInitialAccessibilityFocus(boolean value) { requestInitialAccessibilityFocus = value; return this; }
        public Builder fieldRequired(boolean value) { fieldRequired = value; return this; }
        public Builder importantForAccessibility(boolean value) { importantForAccessibility = value; return this; }
        public Builder inputType(int value) { inputType = value; return this; }
        public Builder liveRegion(int value) { liveRegion = value; return this; }
        public Builder movementGranularities(int value) { movementGranularities = value; return this; }
        public Builder textSelectionStart(int value) { textSelectionStart = value; return this; }
        public Builder textSelectionEnd(int value) { textSelectionEnd = value; return this; }
        public Builder maxTextLength(int value) { maxTextLength = value; return this; }
        public Builder declaredChildCount(int value) { declaredChildCount = value; return this; }
        public Builder windowId(int value) { windowId = value; return this; }
        public Builder drawingOrder(int value) { drawingOrder = value; return this; }
        public Builder containerTitle(String value) { containerTitle = value; return this; }
        public Builder supplementalDescription(String value) { supplementalDescription = value; return this; }
        public Builder availableExtraData(String value) { availableExtraData = value; return this; }
        public Builder extraRenderingInfo(String value) { extraRenderingInfo = value; return this; }
        public Builder labelForRef(String value) { labelForRef = value; return this; }
        public Builder labeledByRef(String value) { labeledByRef = value; return this; }
        public Builder traversalBeforeRef(String value) { traversalBeforeRef = value; return this; }
        public Builder traversalAfterRef(String value) { traversalAfterRef = value; return this; }
        public Builder rangeInfo(String value) { rangeInfo = value; return this; }
        public Builder collectionInfo(String value) { collectionInfo = value; return this; }
        public Builder collectionItemInfo(String value) { collectionItemInfo = value; return this; }
        public Builder extras(String value) { extras = value; return this; }
        public Builder siblingIndex(int value) { siblingIndex = value; return this; }
        public Builder action(UiAction value) { if (value != null) actions.add(value); return this; }
        public Builder child(UiNode value) { if (value != null) children.add(value); return this; }

        public UiNode build() {
            return new UiNode(this);
        }
    }
}
