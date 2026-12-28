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
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Shared Material 3 dialog and formatting helpers across Web Preview Studio activities. */
public final class WebPreviewUiHelper {

    private WebPreviewUiHelper() {}

    // Anchored at the host bottom bar when the host has one (MainActivity);
    // hosts without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @StringRes int messageRes) {
        feedback(activity, activity.getString(messageRes));
    }

    private static void showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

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
        List<WebProject> projects = toFeatureProjects(
                ServiceLocator.get().webPreviewPort().getAllProjects());
        if (projects.isEmpty()) {
            feedback(activity, R.string.wp_no_project_selected);
            return;
        }
        String[] labels = new String[projects.size()];
        for (int i = 0; i < projects.size(); i++) {
            WebProject p = projects.get(i);
            labels[i] = p.displayName + " (" + p.safeEntryPath() + ")";
        }
        showDialog(BaseDialog.builder(activity)
                .setTitle(R.string.wp_select_project)
                .setItems(labels, (d, which) -> onSelected.accept(projects.get(which)))
                .setNegativeButton(android.R.string.cancel, null));
    }

    public static void showRecentProjectsDialog(Activity activity,
                                                String activeProjectId,
                                                Consumer<WebProject> onSelected) {
        List<io.github.abdurazaaqmohammed.domain.viewer.web.WebProject> domainRecent =
                ServiceLocator.get().webPreviewPort().getRecentProjects();
        if (domainRecent.isEmpty()) {
            domainRecent = ServiceLocator.get().webPreviewPort().getAllProjects();
        }
        List<WebProject> recent = toFeatureProjects(domainRecent);
        if (recent.isEmpty()) {
            feedback(activity, R.string.wp_lc_no_recent_projects);
            return;
        }
        final List<WebProject> projects = recent;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.widget.ArrayAdapter<WebProject> adapter = new android.widget.ArrayAdapter<>(
                builder.getContext(), android.R.layout.simple_list_item_2, android.R.id.text1, projects) {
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
                    AppFont.applyTo(title);
                    String loc = (p.originalPath != null && !p.originalPath.isEmpty())
                            ? p.originalPath
                            : p.safeEntryPath();
                    subtitle.setText(loc);
                    subtitle.setMaxLines(1);
                    subtitle.setEllipsize(android.text.TextUtils.TruncateAt.START);
                    subtitle.setAlpha(0.75f);
                    AppFont.applyTo(subtitle);
                }
                return row;
            }
        };
        showDialog(builder
                .setTitle(R.string.wp_lc_previous_projects)
                .setAdapter(adapter, (d, which) -> onSelected.accept(projects.get(which)))
                .setNegativeButton(android.R.string.cancel, null));
    }

    public static void showEntryPointChooser(Activity activity, List<String> entries,
                                             String currentEntry, Consumer<String> onSelected) {
        if (entries == null || entries.isEmpty()) {
            feedback(activity, R.string.wp_unsupported_project_error);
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
        showDialog(BaseDialog.builder(activity)
                .setTitle(R.string.wp_select_entry_title)
                .setSingleChoiceItems(items, checked, (d, which) -> chosen[0] = which)
                .setPositiveButton(android.R.string.ok, (d, w) -> onSelected.accept(items[chosen[0]]))
                .setNegativeButton(android.R.string.cancel, null));
    }

    public static void showRenameDialog(Activity activity, WebProject project, Runnable onRenamed) {
        if (project == null) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = UiButtons.dp(dialogContext, 20);
        LinearLayout box = new LinearLayout(dialogContext);
        box.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.wp_action_rename), null, false);
        EditText input = field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(project.displayName);
        input.setSelection(input.getText().length());
        box.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        showDialog(builder
                .setTitle(R.string.wp_action_rename)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String next = input.getText().toString().trim();
                    if (!next.isEmpty()) {
                        ServiceLocator.get().webPreviewPort().renameProject(project.id, next);
                        feedback(activity, R.string.wp_renamed_toast);
                        if (onRenamed != null) onRenamed.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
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

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = UiButtons.dp(dialogContext, 20);
        TextView tv = new TextView(dialogContext);
        tv.setText(sb.toString());
        AppFont.applyTo(tv);
        tv.setTextIsSelectable(true);
        tv.setPadding(pad, pad / 2, pad, pad / 2);
        ScrollView sv = new ScrollView(dialogContext);
        sv.addView(tv);

        builder.setTitle(report.displayTitle != null && !report.displayTitle.isEmpty()
                        ? report.displayTitle : activity.getString(R.string.wp_struct_title))
                .setView(sv)
                .setNegativeButton(android.R.string.ok, null);
        if (onOpenEntry != null && report.isPreviewable() && report.selectedEntry != null && !report.selectedEntry.isEmpty()) {
            builder.setPositiveButton(R.string.wp_action_open_preview, (d, w) -> onOpenEntry.accept(report.selectedEntry));
        }
        showDialog(builder);
    }

    public static void confirmExternalNavigation(Activity activity, Uri uri) {
        if (activity.isFinishing() || activity.isDestroyed() || uri == null) return;
        showDialog(BaseDialog.builder(activity)
                .setTitle(R.string.wp_external_link_title)
                .setMessage(activity.getString(R.string.wp_external_link_msg, uri.toString()))
                .setPositiveButton(R.string.wp_open_external, (d, w) -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                        feedback(activity, R.string.no_apps_found);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static List<WebProject> toFeatureProjects(
            List<io.github.abdurazaaqmohammed.domain.viewer.web.WebProject> src) {
        List<WebProject> out = new ArrayList<>();
        if (src != null) {
            for (io.github.abdurazaaqmohammed.domain.viewer.web.WebProject p : src) {
                if (p != null) out.add(toFeatureProject(p));
            }
        }
        return out;
    }

    private static WebProject toFeatureProject(
            io.github.abdurazaaqmohammed.domain.viewer.web.WebProject src) {
        if (src == null) return null;
        WebProject dst = new WebProject();
        dst.id = src.id;
        dst.displayName = src.displayName;
        dst.type = src.type == null ? null : WebProjectType.valueOf(src.type.name());
        dst.originalPath = src.originalPath;
        dst.safTreeUri = src.safTreeUri;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.archiveProjectSubdir = src.archiveProjectSubdir;
        dst.importTimestamp = src.importTimestamp;
        dst.lastPreviewedTimestamp = src.lastPreviewedTimestamp;
        dst.detectionStatus = src.detectionStatus == null
                ? null : DetectionStatus.valueOf(src.detectionStatus.name());
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }
}
