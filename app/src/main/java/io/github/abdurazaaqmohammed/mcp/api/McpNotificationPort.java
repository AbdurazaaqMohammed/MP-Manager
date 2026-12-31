package io.github.abdurazaaqmohammed.mcp.api;

/**
 * Builds and shows the MCP foreground notification. The ui-side adapter
 * owns the notification channel, the notification builder, and the
 * PendingIntents, including the tap action that opens the MCP settings
 * activity. {@code T} is the hosting {@code android.app.Service}.
 */
public interface McpNotificationPort<T> {

    /** Creates the notification channel on Android O and above. */
    void createChannel();

    /** Builds the notification and starts {@code service} in the foreground. */
    void startForeground(T service, int notificationId);

    /** Builds the notification and starts {@code service} in the foreground
     *  with {@code foregroundServiceType}. */
    void startForeground(T service, int notificationId, int foregroundServiceType);

    /** Re-posts the notification for {@code service}. */
    void update(T service, int notificationId);
}