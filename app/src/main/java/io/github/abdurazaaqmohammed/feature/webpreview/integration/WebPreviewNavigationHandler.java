package io.github.abdurazaaqmohammed.feature.webpreview.integration;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.WebPreviewStudioActivity;

/**
 * Central navigation helper connecting Navigation Drawer, Context Menu, and Smart Opening Dialog
 * entry points to Web Preview Studio and its four independent preview tools.
 */
public final class WebPreviewNavigationHandler {

    private WebPreviewNavigationHandler() {}

    public static void openStudio(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, WebPreviewStudioActivity.class);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }

    public static void openProjectPreview(Context context, WebProject project) {
        openTool(context, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, project);
    }

    public static void openTool(Context context, WebPreviewManager.ToolTarget tool, WebProject project) {
        if (context == null || tool == null) return;
        WebPreviewManager.launchTool(context, tool, project);
    }
}
