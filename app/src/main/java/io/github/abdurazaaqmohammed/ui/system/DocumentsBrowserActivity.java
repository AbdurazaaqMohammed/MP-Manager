package io.github.abdurazaaqmohammed.ui.system;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import android.content.Context;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.io.SafFs;

/**
 * The "Documents providers" screen: it collects Storage Access Framework
 * locations and nothing else. Tapping one hands it to {@link MainActivity},
 * which browses it in a pane like any other folder.
 *
 * <p>Only the system picker can grant a location. That is not a shortcut being
 * skipped: a provider that keeps its data behind
 * {@code android.permission.MANAGE_DOCUMENTS} (the one MP-Manager injects into
 * a patched APK, and the ones other apps ship for their own data) can be bound
 * by the system Documents UI alone. So the list is exactly what the user has
 * granted through the picker — the same set the system Files app offers —
 * rather than a guess at which providers exist.</p>
 */
public class DocumentsBrowserActivity extends BaseActivity {

    private static final String PREFS = "documents_browser";
    private static final String KEY_SCROLL_POS = "docs_scroll_pos";
    private static final String KEY_TREES = "granted_trees";
    private static final int REQ_PICK_TREE = 4711;

    private static final String[] ROOT_PROJECTION = {
            DocumentsContract.Root.COLUMN_TITLE,
            DocumentsContract.Root.COLUMN_SUMMARY,
    };

    private RecyclerView list;
    private TextView emptyView;
    private ProgressBar progress;
    private RowAdapter adapter;
    private int pendingScrollPosition = -1;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingScrollPosition = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
        }
        ListPageScaffold scaffold = ListPageScaffold.bind(this,
                getString(R.string.docs_browser_title));
        setSupportActionBar(scaffold.toolbar());
        scaffold.setOnUp(this::finish);
        list = scaffold.list();
        // The instrumented dialogs test looks the list up by its old id.
        list.setId(R.id.docs_list);
        // The screen renders its own empty state; loadLocations toggles views.
        // Pin the pre-load state the old layout started with.
        list.setVisibility(View.VISIBLE);
        emptyView = scaffold.emptyView();
        emptyView.setId(R.id.docs_empty);
        emptyView.setVisibility(View.GONE);
        scaffold.setEmptyText(getString(R.string.docs_empty));
        list.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        LinearLayout header = scaffold.header();
        header.setVisibility(View.VISIBLE);
        LinearLayout addBar = new LinearLayout(this);
        addBar.setOrientation(LinearLayout.HORIZONTAL);
        addBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        int padH = UiButtons.dp(this, 12);
        int padV = UiButtons.dp(this, 4);
        addBar.setPaddingRelative(padH, padV, padH, padV);
        View add = UiButtons.create(this, R.string.docs_add_location, UiButtons.Variant.TONAL);
        add.setOnClickListener(v -> pickTree());
        addBar.addView(add, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.addView(addBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(progress, progressParams);
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        SafFs.init(this);
        loadLocations();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadLocations();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (list != null && list.getLayoutManager() instanceof LinearLayoutManager manager) {
            outState.putInt(KEY_SCROLL_POS, manager.findFirstVisibleItemPosition());
        }
    }

    private UiStorePort.Store prefs() {
        return ServiceLocator.get().uiStore().open(PREFS);
    }

    private Set<String> grantedTrees() {
        // A copy: the set handed out by getStringSet must not be mutated.
        return new LinkedHashSet<>(prefs().getStringSet(KEY_TREES, Collections.emptySet()));
    }

    /** Records a persisted SAF tree grant so it also appears in Documents providers. */
    public static void recordGrantedTree(Context context, Uri treeUri) {
        if (context == null || treeUri == null) return;
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREFS);
        Set<String> granted = new LinkedHashSet<>(
                prefs.getStringSet(KEY_TREES, Collections.emptySet()));
        if (granted.add(treeUri.toString())) {
            prefs.edit().putStringSet(KEY_TREES, granted).apply();
        }
    }

    private void loadLocations() {
        progress.setVisibility(View.VISIBLE);
        io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
            List<Row> out = new ArrayList<>();
            java.util.Map<String, String> customLabels = sidebarPins().labels();
            for (String value : grantedTrees()) {
                Uri uri;
                try {
                    uri = Uri.parse(value);
                } catch (Exception e) {
                    continue;
                }
                Row row = new Row();
                row.treeUri = uri;
                String custom = customLabels.get(SidebarPinsPort.SAF_PREFIX + value);
                row.title = !TextUtils.isEmpty(custom) ? custom : displayName(uri);
                row.subtitle = uri.getAuthority();
                out.add(row);
            }
            io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(this, () -> {
                progress.setVisibility(View.GONE);
                adapter.submitList(out);
                if (pendingScrollPosition >= 0 && !out.isEmpty()) {
                    list.scrollToPosition(Math.min(pendingScrollPosition, out.size() - 1));
                    pendingScrollPosition = -1;
                }
                boolean empty = out.isEmpty();
                emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
                list.setVisibility(empty ? View.GONE : View.VISIBLE);
            });
        });
    }

    /** Root title from the provider, falling back to its root summary and authority. */
    private String displayName(Uri treeUri) {
        return treeDisplayName(this, treeUri);
    }

    /** Root title of a tree, resolvable from anywhere (sidebar pins use it). */
    public static String treeDisplayName(Context context, Uri treeUri) {
        Cursor cursor = null;
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            cursor = context.getContentResolver().query(
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (!TextUtils.isEmpty(name)) return name;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                }
            }
        }
        // The root summary names the location ("App data (internal,
        // /data/data)") when the document query is not allowed.
        try {
            Cursor roots = context.getContentResolver().query(
                    DocumentsContract.buildRootsUri(treeUri.getAuthority()), ROOT_PROJECTION, null, null, null);
            if (roots != null) {
                try {
                    if (roots.moveToFirst()) {
                        String summary = roots.getString(1);
                        if (!TextUtils.isEmpty(summary)) return summary;
                    }
                } finally {
                    roots.close();
                }
            }
        } catch (Exception ignored) {
        }
        return treeUri.getAuthority();
    }

    private void pickTree() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_TREE);
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.docs_no_picker), null);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_TREE || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContentResolver().takePersistableUriPermission(uri, flags);
        } catch (Exception ignored) {
            // Not persistable: the tree still works for this session, it just
            // will not be listed after a restart.
        }
        recordGrantedTree(this, uri);
        loadLocations();
    }

    /** Live sidebar refresh when MainActivity is up (pin changes from here). */
    private void refreshMainSidebar() {
        MainActivity main = MainActivity.current();
        if (main != null && !main.isFinishing()) {
            main.refreshSidebar(main.getSidebarSectionOrder());
        }
    }

    private void forgetTree(Uri uri) {
        Set<String> granted = grantedTrees();
        if (!granted.remove(uri.toString())) return;
        prefs().edit().putStringSet(KEY_TREES, granted).apply();
        sidebarPins().remove(SidebarPinsPort.SAF_PREFIX + uri);
        sidebarPins().setCustomLabel(SidebarPinsPort.SAF_PREFIX + uri, null);
        refreshMainSidebar();
        try {
            getContentResolver().releasePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        loadLocations();
    }

    private void showEditPinLabelDialog(Uri uri, String currentTitle) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        com.google.android.material.textfield.TextInputLayout inputBox =
                MpFields.outlinedText(dialogContext, null, null, false);
        android.widget.EditText input = inputBox.getEditText();
        input.setSingleLine(true);
        input.setText(currentTitle);
        input.setSelection(currentTitle == null ? 0 : currentTitle.length());
        androidx.appcompat.app.AlertDialog dialog = DialogUtil.showStyled(builder
                .setTitle(R.string.edit)
                .setView(inputBox)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String next = input.getText() == null ? "" : input.getText().toString().trim();
                    sidebarPins().setCustomLabel(SidebarPinsPort.SAF_PREFIX + uri, next);
                    refreshMainSidebar();
                    loadLocations();
                })
                .setNeutralButton(R.string.reset, (d, w) -> {
                    sidebarPins().setCustomLabel(SidebarPinsPort.SAF_PREFIX + uri, null);
                    refreshMainSidebar();
                    loadLocations();
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(dialog);
    }

    private static SidebarPinsPort sidebarPins() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().sidebarPins();
    }

    /** Hands the location to the file manager: it browses it in a pane. */
    private void openInPane(Uri treeUri) {
        if (treeUri == null) return;
        Intent intent = new Intent(this, MainActivity.class)
                .putExtra("safTree", treeUri.toString())
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }


    private static final class Row {
        Uri treeUri;
        String title;
        String subtitle;
    }

    private static final DiffUtil.ItemCallback<Row> ROW_DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull Row oldItem, @NonNull Row newItem) {
            return Objects.equals(oldItem.treeUri, newItem.treeUri);
        }

        @Override
        public boolean areContentsTheSame(@NonNull Row oldItem, @NonNull Row newItem) {
            return Objects.equals(oldItem.title, newItem.title)
                    && Objects.equals(oldItem.subtitle, newItem.subtitle);
        }
    };

    private final class RowAdapter extends ListAdapter<Row, RowAdapter.RowHolder> {
        private final LayoutInflater inflater = LayoutInflater.from(DocumentsBrowserActivity.this);

        RowAdapter() {
            super(ROW_DIFF);
        }

        @NonNull
        @Override
        public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = inflater.inflate(android.R.layout.simple_list_item_2, parent, false);
            android.util.TypedValue tv = new android.util.TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
                v.setBackgroundResource(tv.resourceId);
            }
            return new RowHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RowHolder holder, int position) {
            Row row = getItem(position);
            holder.title.setText(row.title);
            boolean hasSubtitle = !TextUtils.isEmpty(row.subtitle);
            holder.subtitle.setVisibility(hasSubtitle ? View.VISIBLE : View.GONE);
            holder.subtitle.setText(row.subtitle);
            holder.itemView.setOnClickListener(v -> openInPane(row.treeUri));
            holder.itemView.setOnLongClickListener(v -> {
                String pin = SidebarPinsPort.SAF_PREFIX + row.treeUri;
                boolean pinnedNow = sidebarPins().isPinned(pin);
                androidx.appcompat.app.AlertDialog actions = DialogUtil.showStyled(
                        BaseDialog.builder(DocumentsBrowserActivity.this)
                        .setTitle(row.title)
                        .setItems(new String[]{
                                getString(pinnedNow ? R.string.unpin_from_sidebar : R.string.pin_to_sidebar),
                                getString(R.string.edit),
                                getString(R.string.docs_forget)},
                                (d, which) -> {
                                    if (which == 0) {
                                        if (pinnedNow) sidebarPins().remove(pin);
                                        else sidebarPins().add(pin);
                                        refreshMainSidebar();
                                    } else if (which == 1) {
                                        showEditPinLabelDialog(row.treeUri, row.title);
                                    } else {
                                        forgetTree(row.treeUri);
                                    }
                                })
                        .setNegativeButton(android.R.string.cancel, null));
                DialogUtil.applyAppFont(actions);
                return true;
            });
        }

        final class RowHolder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView subtitle;

            RowHolder(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(android.R.id.text1);
                subtitle = itemView.findViewById(android.R.id.text2);
            }
        }
    }
}
