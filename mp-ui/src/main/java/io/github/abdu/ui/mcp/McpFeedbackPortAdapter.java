package io.github.abdu.ui.mcp;

import android.content.Context;

import io.github.abdu.mcp.api.McpFeedbackPort;
import io.github.abdu.ui.common.components.MpFeedback;

/**
 * UI adapter that routes MCP error feedback through {@link MpFeedback}. The
 * service context is not an Activity, so MpFeedback takes the Toast path.
 */
public final class McpFeedbackPortAdapter implements McpFeedbackPort {

    private final Context context;

    public McpFeedbackPortAdapter(Context context) {
        this.context = context;
    }

    @Override
    public void showError(String message) {
        MpFeedback.show(context, message, null);
    }
}