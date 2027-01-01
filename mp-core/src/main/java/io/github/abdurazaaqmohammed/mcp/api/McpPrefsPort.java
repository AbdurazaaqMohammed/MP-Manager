package io.github.abdurazaaqmohammed.mcp.api;

import android.content.Context;

import java.io.File;

/** Preferences contract for the MCP service (port, home folder, auth token, path rules). */
public interface McpPrefsPort {

    int DEFAULT_PORT = 8787;

    int getPort(Context context);

    void setPort(Context context, int port);

    /** Home folder: base for relative paths and default output location (MT-style). */
    File getHome(Context context);

    void setHome(Context context, String path);

    boolean authEnabled(Context context);

    void setAuthEnabled(Context context, boolean enabled);

    /** Start the MCP service automatically when the main screen opens. */
    boolean isAutoStartEnabled(Context context);

    void setAutoStartEnabled(Context context, boolean enabled);

    String getToken(Context context);

    void regenerateToken(Context context);

    /** Ordered path rules, first match wins. Serialized as a JSON array of {path, mode}. */
    String getRulesJson(Context context);

    void setRulesJson(Context context, String json);
}