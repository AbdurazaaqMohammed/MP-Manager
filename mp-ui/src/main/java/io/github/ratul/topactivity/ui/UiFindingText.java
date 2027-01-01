package io.github.ratul.topactivity.ui;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.analysis.UiFinding;
import io.github.ratul.topactivity.analysis.UiNode;
import io.github.ratul.topactivity.analysis.UiSnapshot;
import io.github.ratul.topactivity.analysis.UiText;

/**
 * Formats UI findings with localized string resources.
 */
public final class UiFindingText {

    private UiFindingText() {
    }

    public static String message(Context context, UiFinding finding) {
        switch (finding.type) {
            case ZERO_SIZE_VISIBLE:
                return context.getString(R.string.ui_analysis_issue_zero_size,
                        finding.value1, finding.value2);
            case OFFSCREEN_VISIBLE:
                return context.getString(R.string.ui_analysis_issue_offscreen);
            case SMALL_TOUCH_TARGET:
                return context.getString(R.string.ui_analysis_issue_small_target,
                        finding.value1, finding.value2);
            case UNLABELED_CLICKABLE:
                return context.getString(R.string.ui_analysis_issue_unlabeled_clickable);
            case DISABLED_CLICKABLE:
                return context.getString(R.string.ui_analysis_issue_disabled_clickable);
            case PASSWORD_FIELD:
                return context.getString(R.string.ui_analysis_issue_password);
            case DEEP_NESTING:
                return context.getString(R.string.ui_analysis_issue_deep_nesting, finding.value1);
            case TRUNCATED_SNAPSHOT:
                return context.getString(R.string.ui_analysis_issue_truncated,
                        finding.value1, finding.value2);
            case IMAGE_WITHOUT_LABEL:
                return context.getString(R.string.ui_analysis_issue_image_label);
            case EMPTY_EDITABLE:
                return context.getString(R.string.ui_analysis_issue_editable_hint);
            case DUPLICATE_ID:
                return context.getString(R.string.ui_analysis_issue_duplicate_id, finding.value1);
            default:
                return finding.code();
        }
    }

    public static String severityLabel(Context context, UiFinding.Severity severity) {
        switch (severity) {
            case ERROR:
                return context.getString(R.string.ui_analysis_severity_error);
            case WARNING:
                return context.getString(R.string.ui_analysis_severity_warning);
            default:
                return context.getString(R.string.ui_analysis_severity_info);
        }
    }

    public static String nodeMeta(Context context, UiSnapshot snapshot, UiFinding finding) {
        UiNode node = snapshot == null ? null : snapshot.nodeAt(finding.nodeIndex);
        String label = node == null ? "" : UiText.preview(node.displayLabel(), 48);
        if (UiText.isBlank(label)) label = context.getString(android.R.string.unknownName);
        return context.getString(R.string.ui_analysis_issue_node, finding.nodeIndex, label);
    }
}
