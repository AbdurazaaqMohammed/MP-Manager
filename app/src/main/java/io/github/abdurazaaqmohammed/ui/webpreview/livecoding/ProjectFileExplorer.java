package io.github.abdurazaaqmohammed.ui.webpreview.livecoding;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LivePreviewSyncEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.SearchHistoryPrefsPort;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Project-scoped hierarchical file explorer panel inside Live Reload.
 * Explores ONLY the active project's folders, HTML, CSS, JS, JSON, SVG, image, and font assets.
 */
public final class ProjectFileExplorer {

    public interface ExplorerListener {
        void onCodeFileSelected(String relativePath);
        void onCreateFileRequested(String relativePath);
        void onCloseExplorerRequested();
    }

    private static final class TreeRow {
        final String path;        // relative folder/file path
        final String name;
        final boolean isFolder;
        final int depth;
        boolean expanded;
        final List<TreeRow> children = new ArrayList<>();

        TreeRow(String path, String name, boolean isFolder, int depth) {
            this.path = path;
            this.name = name;
            this.isFolder = isFolder;
            this.depth = depth;
            this.expanded = depth == 0;
        }
    }

    private final Activity activity;
    private final WorkspaceStateManager stateManager;
    private final RecyclerView recyclerView;
    private final TreeAdapter adapter;
    private final View searchBar;
    private final EditText searchInput;

    private final List<String> projectFiles = new ArrayList<>();
    private final Set<String> expandedFolders = new HashSet<>();
    private final List<TreeRow> visibleRows = new ArrayList<>();
    private String searchQuery = "";
    private ExplorerListener listener;

    public ProjectFileExplorer(Activity activity, View root, WorkspaceStateManager stateManager) {
        this.activity = activity;
        this.stateManager = stateManager;
        this.recyclerView = root.findViewById(R.id.lr_explorer_recycler);
        this.searchBar = root.findViewById(R.id.lr_explorer_search_bar);
        this.searchInput = root.findViewById(R.id.lr_explorer_search_input);
        // Inflater factory does not reach this TextInputEditText's typeface.
        AppFont.applyTo(searchInput);
        // Material re-parents the EditText into an internal layout, so walk up
        // to the enclosing TextInputLayout instead of taking the direct parent.
        Object searchParent = searchInput == null ? null : searchInput.getParent();
        TextInputLayout searchLayout = null;
        while (searchParent instanceof View parentView) {
            if (parentView instanceof TextInputLayout layout) {
                searchLayout = layout;
                break;
            }
            searchParent = parentView.getParent();
        }
        if (searchLayout != null) {
            SearchHistoryDropdown.attach(searchLayout, searchInput,
                    SearchHistoryPrefsPort.KEY_LIVE_EXPLORER_SEARCH, activity, null);
        }

        this.adapter = new TreeAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        recyclerView.setAdapter(adapter);

        root.findViewById(R.id.lr_explorer_back_btn).setOnClickListener(v -> {
            if (listener != null) listener.onCloseExplorerRequested();
        });
        root.findViewById(R.id.lr_explorer_expand_btn).setOnClickListener(v -> {
            if (listener != null) listener.onCloseExplorerRequested();
        });
        final View searchBtn = root.findViewById(R.id.lr_explorer_search_btn);
        searchBtn.setOnClickListener(v -> {
            if (searchBar.getVisibility() == View.VISIBLE) {
                searchBar.setVisibility(View.GONE);
                pushCurrentSearchQuery();
                searchInput.setText("");
                searchBtn.setContentDescription(
                        activity.getString(R.string.wp_lc_search_files_hint));
            } else {
                searchBar.setVisibility(View.VISIBLE);
                searchBtn.setContentDescription(
                        activity.getString(R.string.wp_lc_close_search));
                searchInput.requestFocus();
            }
        });
        root.findViewById(R.id.lr_explorer_search_close).setOnClickListener(v -> {
            searchBar.setVisibility(View.GONE);
            pushCurrentSearchQuery();
            searchInput.setText("");
            searchBtn.setContentDescription(
                    activity.getString(R.string.wp_lc_search_files_hint));
        });
        root.findViewById(R.id.lr_explorer_add_btn).setOnClickListener(v -> promptNewFileDialog());

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                rebuildVisibleRows();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void pushCurrentSearchQuery() {
        String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        if (!query.isEmpty()) {
            ServiceLocator.get().searchHistoryPrefs()
                    .push(SearchHistoryPrefsPort.KEY_LIVE_EXPLORER_SEARCH, query);
        }
    }

    public void setListener(ExplorerListener listener) {
        this.listener = listener;
    }

    public void refreshTreeAsync() {
        WebProject project = stateManager.getProject();
        if (project == null) {
            projectFiles.clear();
            rebuildVisibleRows();
            return;
        }
        AppExecutors.io().execute(() -> {
            List<String> files = WebPreviewManager.listProjectFiles(activity, project);
            List<String> scoped = filterToActiveWebProject(project, files);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                projectFiles.clear();
                projectFiles.addAll(scoped);
                // Expand root & first-level subfolders automatically on initial load
                if (expandedFolders.isEmpty()) {
                    expandedFolders.add("");
                }
                rebuildVisibleRows();
            });
        });
    }

    public List<String> getProjectFilesSnapshot() {
        return new ArrayList<>(projectFiles);
    }

    // The LiveReload layout has no bottom bar, so feedback is unanchored.
    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, null);
    }

    private void feedback(@StringRes int messageRes) {
        feedback(activity.getString(messageRes));
    }

    private static void showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public void promptNewFileDialog() {
        if (stateManager.isReadOnlyProject()) {
            feedback(R.string.wp_lc_readonly_notice);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = UiButtons.dp(dialogContext, 20);
        LinearLayout box = new LinearLayout(dialogContext);
        box.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.wp_lc_new_file_hint), null, false);
        EditText input = field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        showDialog(builder
                .setTitle(R.string.wp_lc_new_file)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String raw = input.getText().toString().trim();
                    String clean = HtmlEntryPointResolver.normalizeRelativePath(raw);
                    if (clean.isEmpty() || clean.contains("..") || clean.endsWith("/")) {
                        feedback(R.string.wp_lc_new_file_error);
                        return;
                    }
                    if (listener != null) {
                        listener.onCreateFileRequested(clean);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    public void notifyBufferDirtyChanged() {
        adapter.notifyDataSetChanged();
    }

    private List<String> filterToActiveWebProject(WebProject project, List<String> rawFiles) {
        List<String> out = new ArrayList<>();
        if (rawFiles == null) return out;
        String entry = HtmlEntryPointResolver.normalizeRelativePath(project.safeEntryPath());
        boolean singleHtmlMode = project.type == WebProjectType.HTML_FILE;
        for (String raw : rawFiles) {
            String rel = HtmlEntryPointResolver.normalizeRelativePath(raw);
            if (rel.isEmpty()) continue;
            if (rel.startsWith(".git/") || rel.contains("/node_modules/") || rel.startsWith("node_modules/")) {
                continue;
            }
            if (singleHtmlMode) {
                if (rel.equals(entry) || isWebWorkspaceAsset(rel)) {
                    out.add(rel);
                }
            } else {
                out.add(rel);
            }
        }
        if (!entry.isEmpty() && !out.contains(entry)) {
            out.add(0, entry);
        }
        return out;
    }

    private static boolean isWebWorkspaceAsset(String rel) {
        String lower = rel.toLowerCase(Locale.ROOT);
        return WorkspaceStateManager.isEditableCodeFile(lower)
                || lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".ico")
                || lower.endsWith(".woff") || lower.endsWith(".woff2") || lower.endsWith(".ttf")
                || lower.endsWith(".otf") || lower.endsWith(".mp3") || lower.endsWith(".mp4");
    }

    private void rebuildVisibleRows() {
        visibleRows.clear();
        WebProject project = stateManager.getProject();
        String rootLabel = project != null ? project.displayName : "Project";
        TreeRow rootNode = new TreeRow("", rootLabel, true, 0);
        Map<String, TreeRow> folderMap = new HashMap<>();
        folderMap.put("", rootNode);

        for (String rel : projectFiles) {
            if (!searchQuery.isEmpty() && !rel.toLowerCase(Locale.ROOT).contains(searchQuery)) {
                continue;
            }
            String[] parts = rel.split("/");
            StringBuilder acc = new StringBuilder();
            TreeRow parent = rootNode;
            for (int i = 0; i < parts.length; i++) {
                String seg = parts[i];
                if (seg.isEmpty()) continue;
                if (acc.length() > 0) acc.append('/');
                acc.append(seg);
                String curPath = acc.toString();
                boolean isLastFile = (i == parts.length - 1);
                if (!isLastFile) {
                    TreeRow dir = folderMap.get(curPath);
                    if (dir == null) {
                        dir = new TreeRow(curPath, seg, true, i + 1);
                        dir.expanded = !searchQuery.isEmpty() || expandedFolders.contains(curPath);
                        folderMap.put(curPath, dir);
                        parent.children.add(dir);
                    }
                    parent = dir;
                } else {
                    TreeRow fileNode = new TreeRow(curPath, seg, false, i + 1);
                    parent.children.add(fileNode);
                }
            }
        }

        sortChildrenRecursive(rootNode);
        flattenNode(rootNode);
        adapter.notifyDataSetChanged();
    }

    private void sortChildrenRecursive(TreeRow node) {
        node.children.sort((a, b) -> {
            if (a.isFolder != b.isFolder) return a.isFolder ? -1 : 1;
            return a.name.compareToIgnoreCase(b.name);
        });
        for (TreeRow child : node.children) {
            if (child.isFolder) sortChildrenRecursive(child);
        }
    }

    private void flattenNode(TreeRow node) {
        visibleRows.add(node);
        if (node.isFolder && (!searchQuery.isEmpty() || node.depth == 0 || expandedFolders.contains(node.path))) {
            for (TreeRow child : node.children) {
                flattenNode(child);
            }
        }
    }

    private void showBinaryAssetInfoDialog(String relPath) {
        File root = stateManager.getDiskRoot();
        String sizeStr = "-";
        if (root != null) {
            try {
                File f = LivePreviewSyncEngine.resolveCanonicalChild(root, relPath);
                if (f.isFile()) {
                    sizeStr = Formatter.formatShortFileSize(activity, f.length());
                }
            } catch (Exception ignored) {
            }
        }
        String mime = WebViewEngine.guessMimeType(relPath);
        String msg = activity.getString(R.string.wp_lc_binary_asset_info, relPath, mime, sizeStr);
        showDialog(BaseDialog.builder(activity)
                .setTitle(R.string.wp_lc_binary_asset_title)
                .setMessage(msg)
                .setPositiveButton(R.string.wp_lc_copy_rel_path, (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("path", relPath));
                        feedback(relPath);
                    }
                })
                .setNegativeButton(android.R.string.ok, null));
    }

    private static int badgeColorForFile(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return 0xFFE44D26;
        if (lower.endsWith(".css")) return 0xFF264DE4;
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return 0xFFD9A300;
        if (lower.endsWith(".json")) return 0xFF2E7D32;
        if (lower.endsWith(".svg")) return 0xFF8E24AA;
        if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".ico")) return 0xFF00838F;
        if (lower.endsWith(".woff") || lower.endsWith(".woff2") || lower.endsWith(".ttf") || lower.endsWith(".otf")) return 0xFF5D4037;
        return 0xFF546E7A;
    }

    private static String badgeLabelForFile(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "HTML";
        if (lower.endsWith(".css")) return "CSS";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "JS";
        if (lower.endsWith(".json")) return "JSON";
        if (lower.endsWith(".svg")) return "SVG";
        if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".ico")) return "IMG";
        if (lower.endsWith(".woff") || lower.endsWith(".woff2") || lower.endsWith(".ttf") || lower.endsWith(".otf")) return "FONT";
        return "TXT";
    }

    private final class TreeAdapter extends RecyclerView.Adapter<TreeVH> {
        @NonNull
        @Override
        public TreeVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_project_tree_node, parent, false);
            return new TreeVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull TreeVH holder, int position) {
            TreeRow row = visibleRows.get(position);
            float density = activity.getResources().getDisplayMetrics().density;
            int padStart = (int) ((10 + row.depth * 18) * density);
            holder.root.setPaddingRelative(padStart, holder.root.getPaddingTop(),
                    holder.root.getPaddingEnd(), holder.root.getPaddingBottom());

            WebProject project = stateManager.getProject();
            String entry = project != null ? HtmlEntryPointResolver.normalizeRelativePath(project.safeEntryPath()) : "";
            String activeFile = stateManager.getActiveFilePath();

            if (row.isFolder) {
                boolean expanded = row.depth == 0 || !searchQuery.isEmpty() || expandedFolders.contains(row.path);
                holder.chevron.setVisibility(View.VISIBLE);
                holder.chevron.setImageResource(expanded ? R.drawable.arrow_drop_down_24px : R.drawable.chevron_right_24px);
                holder.folderIcon.setVisibility(View.VISIBLE);
                holder.typeBadge.setVisibility(View.GONE);
                holder.entryBadge.setVisibility(View.GONE);
                holder.dirtyDot.setVisibility(View.GONE);
                holder.root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                holder.name.setText(row.name);
                holder.root.setOnClickListener(v -> {
                    if (row.depth == 0) return;
                    if (expandedFolders.contains(row.path)) {
                        expandedFolders.remove(row.path);
                    } else {
                        expandedFolders.add(row.path);
                    }
                    rebuildVisibleRows();
                });
            } else {
                holder.chevron.setVisibility(View.INVISIBLE);
                holder.folderIcon.setVisibility(View.GONE);
                holder.typeBadge.setVisibility(View.VISIBLE);
                holder.typeBadge.setText(badgeLabelForFile(row.path));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(4 * density);
                bg.setColor(badgeColorForFile(row.path));
                holder.typeBadge.setBackground(bg);

                boolean isActive = row.path.equals(activeFile);
                boolean isEntry = row.path.equals(entry);
                WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(row.path);
                boolean dirty = buf != null && buf.dirty;

                holder.name.setText(row.name);
                holder.entryBadge.setVisibility(isEntry ? View.VISIBLE : View.GONE);
                holder.dirtyDot.setVisibility(dirty ? View.VISIBLE : View.GONE);
                if (isActive) {
                    TypedValue tv = new TypedValue();
                    if (activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorPrimaryContainer, tv, true)) {
                        holder.root.setBackgroundColor(ColorStateList.valueOf(tv.data).withAlpha(110).getDefaultColor());
                    }
                } else {
                    holder.root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                }

                holder.root.setOnClickListener(v -> {
                    if (WorkspaceStateManager.isEditableCodeFile(row.path)) {
                        if (listener != null) listener.onCodeFileSelected(row.path);
                    } else {
                        showBinaryAssetInfoDialog(row.path);
                    }
                });
            }
        }

        @Override
        public int getItemCount() {
            return visibleRows.size();
        }
    }

    private static final class TreeVH extends RecyclerView.ViewHolder {
        final View root;
        final ImageView chevron;
        final ImageView folderIcon;
        final TextView typeBadge;
        final TextView name;
        final TextView entryBadge;
        final View dirtyDot;

        TreeVH(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.node_root);
            chevron = itemView.findViewById(R.id.node_chevron);
            folderIcon = itemView.findViewById(R.id.node_folder_icon);
            typeBadge = itemView.findViewById(R.id.node_type_badge);
            name = itemView.findViewById(R.id.node_name);
            entryBadge = itemView.findViewById(R.id.node_entry_badge);
            dirtyDot = itemView.findViewById(R.id.node_dirty_dot);
        }
    }
}
