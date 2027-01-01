package io.github.abdurazaaqmohammed.ui.webpreview.integration;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import io.github.abdurazaaqmohammed.ui.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioActivity;

/**
 * Central navigation helper connecting Navigation Drawer, Context Menu, and Smart Opening Dialog
 * entry points to Web Preview Studio and its four independent preview tools.
 */
public final class WebPreviewNavigationHandler {

    private WebPreviewNavigationHandler() {}


    public static void openProjectPreview(Context context, WebProject project) {
        openTool(context, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, project);
    }

    public static void openTool(Context context, WebPreviewManager.ToolTarget tool, WebProject project) {
        if (context == null || tool == null) return;
        WebPreviewManager.launchTool(context, tool, project);
    }
}
