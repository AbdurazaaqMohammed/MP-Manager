package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.WebPreviewUiHelper;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.icons.AnimatedBadgeViewHelper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Dedicated Web Preview Studio landing activity inside MP Manager's Tools ecosystem.
 * Houses the Add Web Project import workflow, 4 independent Studio tool entries,
 * Recent Previews, and the searchable Web Preview Library.
 */
public class WebPreviewStudioActivity extends BaseActivity {

    @Override
    protected boolean shouldAutoMinimize() {
        // No ParkedState representation for this tool; never minimize it silently.
        return false;
    }

    private WebPreviewPort webPreviewPort;
    private LibraryAdapter libraryAdapter;
    private RecentAdapter recentAdapter;
    private View recentSection;
    private TextView emptyView;
    private static final String KEY_QUERY = "studio_search_query";
    private String currentQuery = "";

    private final ActivityResultLauncher<Uri> safFolderLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(),
            uri -> {
                if (uri == null) return;
                AppExecutors.io().execute(() -> {
                    WebProject project = webPreviewPort.importFromSafTree(uri.toString());
                    runOnUiThread(() -> handleImportedProject(toFeatureProject(project)));
                });
            });

    private final ActivityResultLauncher<String[]> safHtmlLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri == null) return;
                AppExecutors.io().execute(() -> {
                    File staged = webPreviewPort.resolveOrCopyUriToCache(uri.toString(), "index.html");
                    WebProject project = staged != null ? webPreviewPort.importFromLocalTarget(staged) : null;
                    runOnUiThread(() -> handleImportedProject(toFeatureProject(project)));
                });
            });

    private final ActivityResultLauncher<String[]> safZipLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri == null) return;
                AppExecutors.io().execute(() -> {
                    File staged = webPreviewPort.resolveOrCopyUriToCache(uri.toString(), "project.zip");
                    runOnUiThread(() -> {
                        if (staged != null) importArchiveFile(staged);
                        else feedback(R.string.wp_corrupt_archive);
                    });
                });
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String restoredQuery = savedInstanceState == null ? null : savedInstanceState.getString(KEY_QUERY);
        setContentView(R.layout.activity_web_preview_studio);
        webPreviewPort = ServiceLocator.get().webPreviewPort();

        MaterialToolbar toolbar = findViewById(R.id.wp_studio_toolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationContentDescription(androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> finish());

        MaterialButton addProjectBtn = findViewById(R.id.btn_add_web_project);
        addProjectBtn.setOnClickListener(v -> showImportMethodDialog());

        findViewById(R.id.card_tool_live_reload).setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.LIVE_RELOAD,
                        toFeatureProject(resolveLaunchProject())));
        findViewById(R.id.card_tool_responsive).setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.RESPONSIVE_INSPECTOR,
                        toFeatureProject(resolveLaunchProject())));
        findViewById(R.id.card_tool_js_console).setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.JS_CONSOLE,
                        toFeatureProject(resolveLaunchProject())));
        findViewById(R.id.card_tool_project_preview).setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.PROJECT_PREVIEW,
                        toFeatureProject(resolveLaunchProject())));
        AnimatedBadgeViewHelper.bindGlobeOnlyIcon(
                findViewById(R.id.icon_tool_project_preview),
                28,
                getString(R.string.tool_web_project_preview_title));

        recentSection = findViewById(R.id.recent_section);
        RecyclerView recentList = findViewById(R.id.recent_projects_list);
        recentList.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        recentAdapter = new RecentAdapter();
        recentList.setAdapter(recentAdapter);

        RecyclerView libraryList = findViewById(R.id.wp_library_list);
        libraryList.setLayoutManager(new LinearLayoutManager(this));
        libraryAdapter = new LibraryAdapter();
        libraryList.setAdapter(libraryAdapter);

        emptyView = findViewById(R.id.wp_library_empty);
        // MpFields builds the outlined field (app font applied inside
        // MpFields); the container hosts it.
        ViewGroup searchContainer = findViewById(R.id.wp_library_search_container);
        TextInputLayout searchLayout = MpFields.outlinedText(this,
                getString(R.string.wp_library_search_hint), null, false);
        searchLayout.setStartIconDrawable(R.drawable.baseline_search_24);
        // No setBoxCornerRadius* setters in this Material version; the
        // MpFields template's default corner radius applies (the former
        // XML field's 20dp pill corners are not reproduced).
        TextInputEditText searchInput = (TextInputEditText) searchLayout.getEditText();
        // MpFields uniquifies ids; this page has a single such field, and the
        // stable id keeps view-state restoration and test lookups working.
        searchInput.setId(R.id.wp_library_search);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        searchContainer.addView(searchLayout, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // attach() installs the dropdown-arrow end icon (replacing the former
        // clear_text icon, as on the other attached search fields).
        SearchHistoryDropdown.attach(searchLayout, searchInput,
                webPreviewPort.studioSearchHistoryKey(), this, null);
        // Execution point for this always-visible field is the IME done action;
        // the live watcher already filters, so we only record the query here.
        // Returning false preserves the default IME behavior.
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                String q = searchInput.getText() == null ? ""
                        : searchInput.getText().toString().trim();
                if (!q.isEmpty()) {
                    webPreviewPort.pushStudioSearchQuery(q);
                }
            }
            return false;
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s == null ? "" : s.toString();
                refreshLibraryLists();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        // Explicit bundle query instead of relying on view-state + watcher
        // timing: re-apply after the watcher is attached so it syncs
        // currentQuery and filters before the initial refresh below.
        // Framework view-restore afterwards reapplies the same text.
        if (restoredQuery != null && !restoredQuery.isEmpty()) {
            searchInput.setText(restoredQuery);
        }

        refreshLibraryLists();
        EditorLongPressHints.showIfNeeded(this, "web_preview_studio", R.string.web_preview_studio_title,
                EditorLongPressHints.hint(R.string.lp_target_web_project_row, R.string.lp_action_web_project_menu));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_QUERY, currentQuery);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLibraryLists();
    }

    private void refreshLibraryLists() {
        List<WebProject> recent = webPreviewPort.getRecentProjects();
        recentSection.setVisibility(recent.isEmpty() ? View.GONE : View.VISIBLE);
        recentAdapter.submit(recent);

        List<WebProject> items = webPreviewPort.searchProjects(currentQuery);
        libraryAdapter.submit(items);
        emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private WebProject resolveLaunchProject() {
        Intent intent = getIntent();
        String projectId = intent == null ? null : intent.getStringExtra(WebPreviewPort.EXTRA_PROJECT_ID);
        return webPreviewPort.resolveInitialProject(projectId);
    }

    private static void showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void showImportMethodDialog() {
        String[] options = {
                getString(R.string.wp_import_html_file) + "\n" + getString(R.string.wp_import_html_file_desc),
                getString(R.string.wp_import_folder) + "\n" + getString(R.string.wp_import_folder_desc),
                getString(R.string.wp_import_archive) + "\n" + getString(R.string.wp_import_archive_desc)
        };
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.wp_choose_import_method)
                .setItems(options, (d, which) -> {
                    if (which == 0) pickHtmlFile();
                    else if (which == 1) showFolderPickerSourceDialog();
                    else pickZipArchive();
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void pickHtmlFile() {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.extensions = new String[]{"html", "htm"};
        props.preferenceKey = "webpreview_import_html";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.wp_import_html_file));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) {
                safHtmlLauncher.launch(new String[]{"text/html"});
                return;
            }
            File f = new File(files[0]);
            if (!webPreviewPort.isHtmlFileName(f.getName())) {
                feedback(R.string.wp_unsupported_project_error);
                return;
            }
            AppExecutors.io().execute(() -> {
                WebProject p = webPreviewPort.importFromLocalTarget(f);
                runOnUiThread(() -> handleImportedProject(toFeatureProject(p)));
            });
        });
        picker.show();
    }

    private void showFolderPickerSourceDialog() {
        String[] items = {
                getString(R.string.wp_import_folder_saf),
                getString(R.string.wp_import_folder_local)
        };
        showDialog(BaseDialog.builder(this)
                .setTitle(R.string.wp_import_folder)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        safFolderLauncher.launch(null);
                    } else {
                        pickLocalFolder();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void pickLocalFolder() {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = "webpreview_import_folder";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.wp_import_folder_local));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File dir = new File(files[0]);
            AppExecutors.io().execute(() -> {
                WebProject p = webPreviewPort.importFromLocalTarget(dir);
                runOnUiThread(() -> handleImportedProject(toFeatureProject(p)));
            });
        });
        picker.show();
    }

    private void pickZipArchive() {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.extensions = new String[]{"zip"};
        props.preferenceKey = "webpreview_import_zip";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.wp_import_archive));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) {
                safZipLauncher.launch(new String[]{"application/zip", "application/x-zip-compressed"});
                return;
            }
            importArchiveFile(new File(files[0]));
        });
        picker.show();
    }

    private void importArchiveFile(File zipFile) {
        feedback(R.string.wp_archive_inspecting);
        AppExecutors.io().execute(() -> {
            ArchiveInspectionResult result = webPreviewPort.inspectArchive(zipFile);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (result.hasZipSlipViolation) {
                    feedback(R.string.wp_zip_slip_blocked);
                }
                if (result.errorMessage != null && result.subProjects.isEmpty()) {
                    feedback(R.string.wp_corrupt_archive);
                    return;
                }
                if (result.subProjects.isEmpty()) {
                    feedback(R.string.wp_unsupported_project_error);
                    return;
                }
                if (result.subProjects.size() > 1) {
                    String[] labels = new String[result.subProjects.size()];
                    for (int i = 0; i < result.subProjects.size(); i++) {
                        ArchiveSubProject sp = result.subProjects.get(i);
                        labels[i] = sp.displayName + " (" + sp.report.selectedEntry + ")";
                    }
                    showDialog(BaseDialog.builder(this)
                            .setTitle(R.string.wp_archive_multi_project_title)
                            .setItems(labels, (d, which) -> finishArchiveSubProjectImport(zipFile, result.subProjects.get(which)))
                            .setNegativeButton(android.R.string.cancel, null));
                } else {
                    finishArchiveSubProjectImport(zipFile, result.subProjects.get(0));
                }
            });
        });
    }

    private void finishArchiveSubProjectImport(File zipFile, ArchiveSubProject sub) {
        List<String> entries = sub.report.entryRelativePaths();
        if (entries.size() > 1) {
            WebPreviewUiHelper.showEntryPointChooser(this, entries, sub.report.selectedEntry, chosen -> {
                WebProject p = webPreviewPort.buildFromArchiveSubProject(zipFile, sub, chosen);
                handleImportedProject(toFeatureProject(p));
            });
        } else {
            WebProject p = webPreviewPort.buildFromArchiveSubProject(zipFile, sub, sub.report.selectedEntry);
            handleImportedProject(toFeatureProject(p));
        }
    }

    // This layout has no bottom bar, so feedback is unanchored.
    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    private void feedback(@StringRes int messageRes) {
        feedback(getString(messageRes));
    }

    // Partial-support warning amber is triaged intentional: Material 3
    // has no warning role (same call as the F6 hidden chip and the
    // MergeUtil banner literals). Unsupported/supported use tokens.
    static int statusTextColor(Context context, DetectionStatus status) {
        if (status == DetectionStatus.PARTIALLY_SUPPORTED) return 0xFFE6A100;
        if (status == DetectionStatus.UNSUPPORTED) {
            return MaterialColors.getColor(context,
                    com.google.android.material.R.attr.colorError, 0xFFB3261E);
        }
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32);
    }

    private void handleImportedProject(
            @Nullable io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject project) {
        if (isFinishing() || isDestroyed()) return;
        if (project == null) {
            feedback(R.string.wp_unsupported_project_error);
            return;
        }
        webPreviewPort.addOrUpdateProject(toDomainProject(project));
        refreshLibraryLists();
        feedback(getString(R.string.wp_added_to_library, project.displayName));
        WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, project);
    }

    private void showProjectActionsMenu(View anchor, WebProject project) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, R.string.wp_action_open_project_preview);
            menu.add(0, 2, 1, R.string.tool_web_live_reload_title);
            menu.add(0, 3, 2, R.string.tool_web_responsive_title);
            menu.add(0, 4, 3, R.string.tool_web_console_title);
            menu.add(0, 5, 4, R.string.wp_action_change_entry);
            menu.add(0, 6, 5, R.string.wp_action_inspect_structure);
            menu.add(0, 7, 6, R.string.wp_action_rescan);
            menu.add(0, 8, 7, R.string.wp_action_rename);
            menu.add(0, 9, 8, R.string.wp_action_remove);
        }, item -> {
            switch (item.getItemId()) {
                case 1 -> WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, toFeatureProject(project));
                case 2 -> WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.LIVE_RELOAD, toFeatureProject(project));
                case 3 -> WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.RESPONSIVE_INSPECTOR, toFeatureProject(project));
                case 4 -> WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.JS_CONSOLE, toFeatureProject(project));
                case 5 -> WebPreviewUiHelper.showEntryPointChooser(this, project.availableEntries, project.safeEntryPath(), entry -> {
                    webPreviewPort.setProjectEntryPoint(project.id, entry);
                    project.entryPointRelativePath = entry;
                    refreshLibraryLists();
                });
                case 6 -> AppExecutors.io().execute(() -> {
                    ProjectStructureReport report = webPreviewPort.rescanProject(project);
                    runOnUiThread(() -> {
                        refreshLibraryLists();
                        WebPreviewUiHelper.showProjectStructureDialog(this, toFeatureReport(report), entry -> {
                            webPreviewPort.setProjectEntryPoint(project.id, entry);
                            project.entryPointRelativePath = entry;
                            WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, toFeatureProject(project));
                        });
                    });
                });
                case 7 -> AppExecutors.io().execute(() -> {
                    ProjectStructureReport report = webPreviewPort.rescanProject(project);
                    runOnUiThread(() -> {
                        refreshLibraryLists();
                        feedback(getString(R.string.wp_rescan_done,
                                WebPreviewUiHelper.statusLabel(this, toFeatureStatus(report.status))));
                    });
                });
                case 8 -> WebPreviewUiHelper.showRenameDialog(this, toFeatureProject(project), this::refreshLibraryLists);
                case 9 -> {
                    webPreviewPort.removeProject(project.id);
                    refreshLibraryLists();
                    feedback(R.string.wp_removed_from_library);
                }
            }
            return true;
        });
    }

    private final class RecentAdapter extends RecyclerView.Adapter<RecentAdapter.VH> {
        private final List<WebProject> items = new ArrayList<>();

        void submit(List<WebProject> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(parent.getContext());
            int m = dpPx(4);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(m, m, m, m);
            card.setLayoutParams(lp);
            card.setMinimumHeight(dpPx(48));
            card.setRadius(dpPx(16));
            card.setStrokeWidth(dpPx(1));
            card.setCardElevation(0);
            card.setStrokeColor(MaterialColors.getColor(parent, com.google.android.material.R.attr.colorOutlineVariant, 0xFF888888));
            card.setCardBackgroundColor(MaterialColors.getColor(parent, com.google.android.material.R.attr.colorSurfaceContainerLow, 0xFFF5F5F5));

            TextView tv = new TextView(parent.getContext());
            tv.setPadding(dpPx(14), dpPx(10), dpPx(14), dpPx(10));
            tv.setTextColor(MaterialColors.getColor(parent, com.google.android.material.R.attr.colorOnSurface, 0xFF000000));
            AppFont.applyTo(tv);
            card.addView(tv);
            return new VH(card, tv);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            WebProject p = items.get(position);
            h.label.setText(p.displayName + " · " + p.safeEntryPath());
            h.itemView.setOnClickListener(v ->
                    WebPreviewManager.launchTool(WebPreviewStudioActivity.this,
                            WebPreviewManager.ToolTarget.PROJECT_PREVIEW, toFeatureProject(p)));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final TextView label;
            VH(View itemView, TextView label) {
                super(itemView);
                this.label = label;
            }
        }
    }

    private final class LibraryAdapter extends RecyclerView.Adapter<LibraryAdapter.VH> {
        private final List<WebProject> items = new ArrayList<>();

        void submit(List<WebProject> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_web_project, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            WebProject p = items.get(position);
            if (p.type == WebProjectType.HTML_FILE) {
                h.icon.setVisibility(View.GONE);
                AnimatedBadgeViewHelper.bindGlobeOnlyIcon(h.composeIcon, 28, null);
            } else {
                AnimatedBadgeViewHelper.clearIcon(h.composeIcon);
                h.icon.setVisibility(View.VISIBLE);
                int iconRes = switch (p.type) {
                    case ARCHIVE -> R.drawable.baseline_folder_zip_24;
                    case FOLDER, SAF_TREE -> R.drawable.folder_24px;
                    default -> R.drawable.ic_globe_transparent_interior;
                };
                h.icon.setImageResource(iconRes);
                ImageViewCompat.setImageTintList(h.icon, ColorStateList.valueOf(
                        MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32)));
            }

            h.title.setText(p.displayName);
            String typeStr = WebPreviewUiHelper.typeLabel(WebPreviewStudioActivity.this, toFeatureType(p.type));
            String entryStr = getString(R.string.wp_entry_point, p.safeEntryPath());
            h.meta.setText(typeStr + "  ·  " + entryStr);

            h.status.setText(WebPreviewUiHelper.statusLabel(WebPreviewStudioActivity.this, toFeatureStatus(p.detectionStatus)));
            h.status.setTextColor(statusTextColor(h.itemView.getContext(), toFeatureStatus(p.detectionStatus)));

            h.path.setText(p.originalPath != null ? p.originalPath : "");
            String imported = getString(R.string.wp_imported_at, WebPreviewUiHelper.formatDateTime(p.importTimestamp));
            String lastPrev = p.lastPreviewedTimestamp > 0
                    ? getString(R.string.wp_last_previewed, WebPreviewUiHelper.formatDateTime(p.lastPreviewedTimestamp))
                    : getString(R.string.wp_never_previewed);
            h.dates.setText(imported + "  ·  " + lastPrev);

            h.itemView.setOnClickListener(v ->
                    WebPreviewManager.launchTool(WebPreviewStudioActivity.this,
                            WebPreviewManager.ToolTarget.PROJECT_PREVIEW, toFeatureProject(p)));
            h.itemView.setOnLongClickListener(v -> {
                showProjectActionsMenu(h.moreBtn, p);
                return true;
            });
            h.moreBtn.setOnClickListener(v -> showProjectActionsMenu(v, p));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final ImageView icon;
            final ImageView composeIcon;
            final TextView title, meta, status, path, dates;
            final ImageButton moreBtn;

            VH(View v) {
                super(v);
                icon = v.findViewById(R.id.wp_item_icon);
                composeIcon = v.findViewById(R.id.wp_item_compose_icon);
                title = v.findViewById(R.id.wp_item_title);
                meta = v.findViewById(R.id.wp_item_meta);
                status = v.findViewById(R.id.wp_item_status);
                path = v.findViewById(R.id.wp_item_path);
                dates = v.findViewById(R.id.wp_item_dates);
                moreBtn = v.findViewById(R.id.wp_item_more);
            }
        }
    }

    private static io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject toFeatureProject(
            WebProject src) {
        if (src == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject dst =
                new io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject();
        dst.id = src.id;
        dst.displayName = src.displayName;
        dst.type = toFeatureType(src.type);
        dst.originalPath = src.originalPath;
        dst.safTreeUri = src.safTreeUri;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.archiveProjectSubdir = src.archiveProjectSubdir;
        dst.importTimestamp = src.importTimestamp;
        dst.lastPreviewedTimestamp = src.lastPreviewedTimestamp;
        dst.detectionStatus = toFeatureStatus(src.detectionStatus);
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    private static io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport toFeatureReport(
            ProjectStructureReport src) {
        if (src == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport dst =
                new io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport();
        dst.status = toFeatureStatus(src.status);
        dst.type = toFeatureType(src.type);
        dst.rootPath = src.rootPath;
        dst.displayTitle = src.displayTitle;
        dst.entryPoints = new ArrayList<>();
        if (src.entryPoints != null) {
            for (io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint ep : src.entryPoints) {
                if (ep != null) {
                    dst.entryPoints.add(new io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint(
                            ep.relativePath, ep.displayName, ep.priorityScore, ep.isIndex));
                }
            }
        }
        dst.selectedEntry = src.selectedEntry;
        dst.htmlCount = src.htmlCount;
        dst.cssCount = src.cssCount;
        dst.jsCount = src.jsCount;
        dst.imageCount = src.imageCount;
        dst.fontCount = src.fontCount;
        dst.otherAssetCount = src.otherAssetCount;
        dst.missingDependencies = src.missingDependencies == null
                ? new ArrayList<>() : new ArrayList<>(src.missingDependencies);
        dst.allFiles = src.allFiles == null ? new ArrayList<>() : new ArrayList<>(src.allFiles);
        return dst;
    }

    private static WebProject toDomainProject(
            io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject src) {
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
                ? null : io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus.valueOf(src.detectionStatus.name());
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    private static io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType toFeatureType(
            WebProjectType type) {
        return type == null ? null
                : io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.valueOf(type.name());
    }

    private static DetectionStatus toFeatureStatus(
            io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus status) {
        return status == null ? null : DetectionStatus.valueOf(status.name());
    }
}
