package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import java.io.File;

/** Delegation of the MCP preferences port onto the mp-data McpPrefs implementation. */
public final class McpPrefsPortImpl implements io.github.abdurazaaqmohammed.mcp.api.McpPrefsPort {

    public McpPrefsPortImpl() {
    }

    @Override
    public int getPort(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.McpPrefs.getPort(context);
    }

    @Override
    public void setPort(Context context, int port) {
        io.github.abdurazaaqmohammed.data.prefs.McpPrefs.setPort(context, port);
    }

    @Override
    public File getHome(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.McpPrefs.getHome(context);
    }

    @Override
    public void setHome(Context context, String path) {
        io.github.abdurazaaqmohammed.data.prefs.McpPrefs.setHome(context, path);
    }

    @Override
    public boolean authEnabled(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.McpPrefs.authEnabled(context);
    }

    @Override
    public void setAuthEnabled(Context context, boolean enabled) {
        io.github.abdurazaaqmohammed.data.prefs.McpPrefs.setAuthEnabled(context, enabled);
    }

    @Override
    public boolean isAutoStartEnabled(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.McpPrefs.isAutoStartEnabled(context);
    }

    @Override
    public void setAutoStartEnabled(Context context, boolean enabled) {
        io.github.abdurazaaqmohammed.data.prefs.McpPrefs.setAutoStartEnabled(context, enabled);
    }

    @Override
    public String getToken(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.McpPrefs.getToken(context);
    }

    @Override
    public void regenerateToken(Context context) {
        io.github.abdurazaaqmohammed.data.prefs.McpPrefs.regenerateToken(context);
    }

    @Override
    public String getRulesJson(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.McpPrefs.getRulesJson(context);
    }

    @Override
    public void setRulesJson(Context context, String json) {
        io.github.abdurazaaqmohammed.data.prefs.McpPrefs.setRulesJson(context, json);
    }
}