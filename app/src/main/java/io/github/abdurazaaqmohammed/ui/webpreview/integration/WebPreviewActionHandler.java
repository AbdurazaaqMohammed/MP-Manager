package io.github.abdurazaaqmohammed.ui.webpreview.integration;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebProjectEntryResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.FileTypeResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;

import android.app.Activity;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.ui.webpreview.ui.WebPreviewUiHelper;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Coordinates file-manager taps, context menu actions, archive multi-project selection,
 * and library additions for Web Preview Studio without blocking the UI thread.
 */
public final class WebPreviewActionHandler {

    // Serializes archive resolution: the single-thread executor this replaced
    // guaranteed same-target cache writes never overlapped.
    private static final Object SERIAL_LOCK = new Object();

    private static final Set<String> IN_FLIGHT_OPENS = new HashSet<>();

    private static void executeSerial(Runnable task) {
        AppExecutors.io().execute(() -> {
            synchronized (SERIAL_LOCK) {
                task.run();
            }
        });
    }

    private WebPreviewActionHandler() {}

    // Anchored at the host bottom bar when the host has one (MainActivity);
    // hosts without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @StringRes int messageRes) {
        feedback(activity, activity.getString(messageRes));
    }

    /**
     * Ordinary folders always open and navigate normally without showing any smart preview dialog.
     */
    public static void handleFolderOpen(Activity activity, File folder, Runnable fallbackOpenFolder) {
        if (fallbackOpenFolder != null) {
            fallbackOpenFolder.run();
        }
    }

    /**
     * Handles a file tap (HTML/HTM or ZIP archive): validates actual file readability and ZIP
     * contents off the UI thread before showing the smart preview/open dialog; delegates
     * immediately to standard opening for folders, CSS/JS assets, unsupported archives, and
     * unreadable files.
     */
    public static void handleFileOpen(Activity activity, File file, String fileName, Runnable fallbackOpenFile) {
        if (fallbackOpenFile == null) return;
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || file == null) {
            fallbackOpenFile.run();
            return;
        }
        WebProjectDetector.init(activity);
        if (file.isDirectory() || !file.isFile() || !file.canRead()
                || !WebProjectDetector.isQuickCandidate(file)) {
            fallbackOpenFile.run();
            return;
        }

        WebPreviewEligibilityChecker.EligibilityResult cached = WebPreviewEligibilityChecker.peekCached(file);
        if (cached != null) {
            if (cached.eligible) {
                showSmartOpeningDialog(activity, file, cached, fallbackOpenFile);
            } else {
                fallbackOpenFile.run();
            }
            return;
        }

        final String flightKey = System.identityHashCode(activity) + ":file:" + file.getAbsolutePath();
        synchronized (IN_FLIGHT_OPENS) {
            if (!IN_FLIGHT_OPENS.add(flightKey)) {
                return;
            }
        }

        executeSerial(() -> {
            WebPreviewEligibilityChecker.EligibilityResult result = WebPreviewEligibilityChecker.evaluate(file);
            activity.runOnUiThread(() -> {
                synchronized (IN_FLIGHT_OPENS) {
                    IN_FLIGHT_OPENS.remove(flightKey);
                }
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (result.eligible) {
                    showSmartOpeningDialog(activity, file, result, fallbackOpenFile);
                } else {
                    fallbackOpenFile.run();
                }
            });
        });
    }

    private static void showSmartOpeningDialog(Activity activity,
                                               File target,
                                               WebPreviewEligibilityChecker.EligibilityResult result,
                                               Runnable fallbackStandardOpen) {
        WebPreviewOpeningDialog.show(
                activity,
                target,
                result,
                chosenEntry -> openWithWebPreview(activity, target, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, chosenEntry),
                fallbackStandardOpen);
    }

    public static void openWithWebPreview(Activity activity,
                                          File target,
                                          WebPreviewManager.ToolTarget toolTarget,
                                          String overrideEntry) {
        if (activity == null || target == null) return;
        WebPreviewManager.ToolTarget effectiveTool = toolTarget == null
                ? WebPreviewManager.ToolTarget.PROJECT_PREVIEW : toolTarget;

        executeSerial(() -> {
            FileTypeResolver.FileKind kind = FileTypeResolver.resolve(target);
            if (kind == FileTypeResolver.FileKind.ZIP_ARCHIVE) {
                WebProjectEntryResolver.ArchiveResolution res =
                        WebProjectEntryResolver.resolveArchive(activity, target, overrideEntry);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (!res.success) {
                        int errRes = res.zipSlipBlocked
                                ? R.string.wp_zip_slip_blocked
                                : (res.corruptArchive ? R.string.wp_corrupt_archive : R.string.wp_unsupported_project_error);
                        feedback(activity, errRes);
                        return;
                    }
                    if (res.multiProject && res.subProjects != null && !res.subProjects.isEmpty()) {
                        showArchiveSubProjectChooser(activity, res.subProjects, sub -> executeSerial(() -> {
                            WebProject selected = WebProjectEntryResolver.selectArchiveSubProject(
                                    activity, target, sub, overrideEntry);
                            activity.runOnUiThread(() -> {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                if (selected == null) {
                                    feedback(activity, R.string.wp_unsupported_project_error);
                                } else {
                                    WebPreviewNavigationHandler.openTool(activity, effectiveTool, selected);
                                }
                            });
                        }));
                    } else if (res.singleProject != null) {
                        WebPreviewNavigationHandler.openTool(activity, effectiveTool, res.singleProject);
                    } else {
                        feedback(activity, R.string.wp_unsupported_project_error);
                    }
                });
                return;
            }

            WebProject project = WebProjectEntryResolver.resolveLocalOrSingle(activity, target, overrideEntry);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (project == null) {
                    feedback(activity, R.string.wp_unsupported_project_error);
                } else {
                    WebPreviewNavigationHandler.openTool(activity, effectiveTool, project);
                }
            });
        });
    }

    public static void addToLibrary(Activity activity, File target) {
        if (activity == null || target == null) return;
        executeSerial(() -> {
            FileTypeResolver.FileKind kind = FileTypeResolver.resolve(target);
            if (kind == FileTypeResolver.FileKind.ZIP_ARCHIVE) {
                WebProjectEntryResolver.ArchiveResolution res =
                        WebProjectEntryResolver.resolveArchive(activity, target, null);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (!res.success) {
                        int errRes = res.zipSlipBlocked
                                ? R.string.wp_zip_slip_blocked
                                : (res.corruptArchive ? R.string.wp_corrupt_archive : R.string.wp_unsupported_project_error);
                        feedback(activity, errRes);
                        return;
                    }
                    if (res.multiProject && res.subProjects != null && !res.subProjects.isEmpty()) {
                        showArchiveSubProjectChooser(activity, res.subProjects, sub -> executeSerial(() -> {
                            WebProject selected = WebProjectEntryResolver.selectArchiveSubProject(
                                    activity, target, sub, null);
                            activity.runOnUiThread(() -> {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                if (selected == null) {
                                    feedback(activity, R.string.wp_unsupported_project_error);
                                } else {
                                    feedback(activity, activity.getString(
                                            R.string.wp_added_to_library, selected.displayName));
                                }
                            });
                        }));
                    } else if (res.singleProject != null) {
                        feedback(activity, activity.getString(
                                R.string.wp_added_to_library, res.singleProject.displayName));
                    } else {
                        feedback(activity, R.string.wp_unsupported_project_error);
                    }
                });
                return;
            }

            WebProject project = WebProjectEntryResolver.resolveLocalOrSingle(activity, target, null);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (project == null) {
                    feedback(activity, R.string.wp_unsupported_project_error);
                } else {
                    feedback(activity, activity.getString(
                            R.string.wp_added_to_library, project.displayName));
                }
            });
        });
    }

    public static void inspectStructure(Activity activity, File target, ProjectStructureReport report) {
        if (activity == null || target == null || report == null) return;
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            WebPreviewUiHelper.showProjectStructureDialog(
                    activity,
                    report,
                    chosenEntry -> openWithWebPreview(
                            activity, target, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, chosenEntry));
        });
    }

    public static void refreshDetection(Activity activity, File target, Consumer<ProjectStructureReport> onUiRefreshed) {
        if (activity == null || target == null) return;
        executeSerial(() -> {
            WebProjectDetector.invalidate(target.getPath());
            ProjectStructureReport refreshed = WebProjectDetector.detectSync(target);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (onUiRefreshed != null) onUiRefreshed.accept(refreshed);
                String statusText = WebPreviewUiHelper.statusLabel(activity, refreshed.status);
                feedback(activity, activity.getString(
                        R.string.wp_detection_refreshed, statusText));
            });
        });
    }

    private static void showArchiveSubProjectChooser(Activity activity,
                                                     List<ArchiveProjectAnalyzer.ArchiveSubProject> subs,
                                                     Consumer<ArchiveProjectAnalyzer.ArchiveSubProject> onChosen) {
        String[] labels = new String[subs.size()];
        for (int i = 0; i < subs.size(); i++) {
            ArchiveProjectAnalyzer.ArchiveSubProject s = subs.get(i);
            labels[i] = (s.subdirPrefix == null || s.subdirPrefix.isEmpty() ? "/" : s.subdirPrefix)
                    + " (" + s.report.selectedEntry + ")";
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.wp_archive_multi_project_title)
                .setItems(labels, (d, which) -> onChosen.accept(subs.get(which)))
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }
}
