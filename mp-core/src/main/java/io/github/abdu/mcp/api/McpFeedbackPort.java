package io.github.abdu.mcp.api;

/**
 * Transient error feedback for the MCP server. The ui-side adapter routes
 * the message to
 * {@code io.github.abdu.ui.common.components.MpFeedback.show}.
 */
public interface McpFeedbackPort {

    /** Shows {@code message} once as short transient feedback. */
    void showError(String message);
}