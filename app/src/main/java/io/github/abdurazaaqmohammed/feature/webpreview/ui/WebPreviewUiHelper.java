package io.github.abdurazaaqmohammed.feature.webpreview.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

/** Shared Material 3 dialog and formatting helpers across Web Preview Studio activities. */
public final class WebPreviewUiHelper {

    private WebPreviewUiHelper() {}

    public static String statusLabel(Context ctx, DetectionStatus status) {
        if (status == null) return ctx.getString(R.string.wp_status_unsupported);
        return switch (status) {
            case SUPPORTED -> ctx.getString(R.string.wp_status_supported);
            case PARTIALLY_SUPPORTED -> ctx.getString(R.string.wp_status_partial);
            case UNSUPPORTED -> ctx.getString(R.string.wp_status_unsupported);
        };
    }

    public static String typeLabel(Context ctx, WebProjectType type) {
        if (type == null) return ctx.getString(R.string.wp_type_folder);
        return switch (type) {
            case HTML_FILE -> ctx.getString(R.string.wp_type_html);
            case ARCHIVE -> ctx.getString(R.string.wp_type_archive);
            case SAF_TREE -> ctx.getString(R.string.wp_type_saf);
            case FOLDER -> ctx.getString(R.string.wp_type_folder);
        };
    }

    public static String formatDateTime(long ms) {
        if (ms <= 0L) return "-";
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(ms));
    }

    public static void showProjectSwitcher(Activity activity, Consumer<WebProject> onSelected) {
        List<WebProject> projects = WebPreviewManager.library(activity).getAllProjects();
        if (projects.isEmpty()) {
            Toast.makeText(activity, R.string.wp_no_project_selected, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[projects.size()];
        for (int i = 0; i < projects.size(); i++) {
            WebProject p = projects.get(i);
            labels[i] = p.displayName + " (" + p.safeEntryPath() + ")";
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.wp_select_project)
                .setItems(labels, (d, which) -> onSelected.accept(projects.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showRecentProjectsDialog(Activity activity,
                                                String activeProjectId,
                                                Consumer<WebProject> onSelected) {
        List<WebProject> recent = WebPreviewManager.library(activity).getRecentProjects();
        if (recent.isEmpty()) {
            recent = WebPreviewManager.library(activity).getAllProjects();
        }
        if (recent.isEmpty()) {
            Toast.makeText(activity, R.string.wp_lc_no_recent_projects, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<WebProject> projects = recent;
        android.widget.ArrayAdapter<WebProject> adapter = new android.widget.ArrayAdapter<>(
                activity, android.R.layout.simple_list_item_2, android.R.id.text1, projects) {
            @Override
            public android.view.View getView(int position, android.view.View convertView, ViewGroup parent) {
                android.view.View row = super.getView(position, convertView, parent);
                TextView title = row.findViewById(android.R.id.text1);
                TextView subtitle = row.findViewById(android.R.id.text2);
                WebProject p = getItem(position);
                if (p != null) {
                    boolean isActive = activeProjectId != null && activeProjectId.equals(p.id);
                    String name = p.displayName != null ? p.displayName : p.safeEntryPath();
                    title.setText(isActive
                            ? name + " · [" + activity.getString(R.string.wp_lc_active_project_badge) + "]"
                            : name);
                    title.setTypeface(null, isActive ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                    String loc = (p.originalPath != null && !p.originalPath.isEmpty())
                            ? p.originalPath
                            : p.safeEntryPath();
                    subtitle.setText(loc);
                    subtitle.setMaxLines(1);
                    subtitle.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                    subtitle.setAlpha(0.75f);
                }
                return row;
            }
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.wp_lc_previous_projects)
                .setAdapter(adapter, (d, which) -> onSelected.accept(projects.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showEntryPointChooser(Activity activity, List<String> entries,
                                             String currentEntry, Consumer<String> onSelected) {
        if (entries == null || entries.isEmpty()) {
            Toast.makeText(activity, R.string.wp_unsupported_project_error, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = entries.toArray(new String[0]);
        int checked = 0;
        for (int i = 0; i < items.length; i++) {
            if (items[i].equals(currentEntry)) {
                checked = i;
                break;
            }
        }
        final int[] chosen = {checked};
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.wp_select_entry_title)
                .setSingleChoiceItems(items, checked, (d, which) -> chosen[0] = which)
                .setPositiveButton(android.R.string.ok, (d, w) -> onSelected.accept(items[chosen[0]]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showRenameDialog(Activity activity, WebProject project, Runnable onRenamed) {
        if (project == null) return;
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);
        LinearLayout box = new LinearLayout(activity);
        box.setPadding(pad, pad / 2, pad, 0);
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(project.displayName);
        input.setSelection(input.getText().length());
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.wp_action_rename)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String next = input.getText().toString().trim();
                    if (!next.isEmpty()) {
                        WebPreviewManager.library(activity).rename(project.id, next);
                        Toast.makeText(activity, R.string.wp_renamed_toast, Toast.LENGTH_SHORT).show();
                        if (onRenamed != null) onRenamed.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showProjectStructureDialog(Activity activity,
                                                  ProjectStructureReport report,
                                                  Consumer<String> onOpenEntry) {
        if (activity.isFinishing() || activity.isDestroyed() || report == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(activity.getString(R.string.wp_struct_status, statusLabel(activity, report.status))).append("\n\n");
        if (report.rootPath != null && !report.rootPath.isEmpty()) {
            sb.append(activity.getString(R.string.wp_struct_root, report.rootPath)).append("\n\n");
        }
        sb.append(activity.getString(R.string.wp_struct_counts,
                report.htmlCount, report.cssCount, report.jsCount, report.imageCount, report.fontCount))
                .append("\n\n");

        sb.append(activity.getString(R.string.wp_struct_entries)).append(":\n");
        if (report.entryPoints == null || report.entryPoints.isEmpty()) {
            sb.append("• ").append(activity.getString(R.string.wp_status_unsupported)).append("\n");
        } else {
            for (HtmlEntryPoint ep : report.entryPoints) {
                sb.append("• ").append(ep.relativePath);
                if (ep.relativePath.equals(report.selectedEntry)) sb.append(" ★");
                sb.append("\n");
            }
        }
        sb.append("\n").append(activity.getString(R.string.wp_struct_missing_deps)).append(":\n");
        if (report.missingDependencies == null || report.missingDependencies.isEmpty()) {
            sb.append("• ").append(activity.getString(R.string.wp_struct_no_missing)).append("\n");
        } else {
            int max = Math.min(report.missingDependencies.size(), 25);
            for (int i = 0; i < max; i++) {
                sb.append("• ").append(report.missingDependencies.get(i)).append("\n");
            }
            if (report.missingDependencies.size() > max) {
                sb.append("… +").append(report.missingDependencies.size() - max).append("\n");
            }
        }

        float density = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);
        TextView tv = new TextView(activity);
        tv.setText(sb.toString());
        tv.setTextIsSelectable(true);
        tv.setPadding(pad, pad / 2, pad, pad / 2);
        ScrollView sv = new ScrollView(activity);
        sv.addView(tv);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity)
                .setTitle(report.displayTitle != null && !report.displayTitle.isEmpty()
                        ? report.displayTitle : activity.getString(R.string.wp_struct_title))
                .setView(sv)
                .setNegativeButton(android.R.string.ok, null);
        if (onOpenEntry != null && report.isPreviewable() && report.selectedEntry != null && !report.selectedEntry.isEmpty()) {
            builder.setPositiveButton(R.string.wp_action_open_preview, (d, w) -> onOpenEntry.accept(report.selectedEntry));
        }
        builder.show();
    }

    public static void confirmExternalNavigation(Activity activity, Uri uri) {
        if (activity.isFinishing() || activity.isDestroyed() || uri == null) return;
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.wp_external_link_title)
                .setMessage(activity.getString(R.string.wp_external_link_msg, uri.toString()))
                .setPositiveButton(R.string.wp_open_external, (d, w) -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                        Toast.makeText(activity, R.string.no_apps_found, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
