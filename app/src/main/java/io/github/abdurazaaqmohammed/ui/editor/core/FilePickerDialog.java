package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;







import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Environment;
import android.os.Handler;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.ui.main.SortDirectionToggle;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;

public class FilePickerDialog {

    public static final int SINGLE_MODE = 0;
    public static final int MULTI_MODE = 1;

    public static final int FILE_SELECT = 0;
    public static final int DIR_SELECT = 1;
    public static final int FILE_AND_DIR_SELECT = 2;

    private static final String PREF_SORT = "custom_picker_sort";
    private static final String PREF_REVERSE = "custom_picker_reverse";
    private static final String PREF_FILTER = "custom_picker_filter";

    public interface OnFileSelectedListener {
        void onFileSelected(String[] files);
    }

    public static class Properties {
        public int selection_mode = SINGLE_MODE;
        public int selection_type = FILE_SELECT;
        public File root;
        public File offset;
        public String[] extensions;
        public String preferenceKey;
        public boolean restoreLastPath = true;
        public boolean allowFileNameInput = false;
        public String defaultFileName;
        public String fileNameHint;
        public String requiredExtension;
    }

    private final Context context;
    private final Properties props;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private final AtomicInteger loadGeneration = new AtomicInteger(0);
    private SharedPreferences settings;
    private OnFileSelectedListener listener;
    private String title;
    private AlertDialog dialog;
    private TextView pathView;
    private TextInputLayout fileNameLayout;
    private TextInputEditText fileNameInput;
    private PickerIconLoader iconLoader;
    private PickerAdapter adapter;
    private final Set<String> selectedPaths = new LinkedHashSet<>();
    private final List<File> entries = new ArrayList<>();
    private File currentDir;
    private File loadedDir;
    private File[] loadedRawFiles;
    private String nameFilter = "";
    private Runnable cancelListener;
    private boolean delivered;

    public FilePickerDialog(Context context, Properties properties) {
        this.context = context;
        this.props = properties;
    }

    public void setDialogSelectionListener(OnFileSelectedListener listener) {
        this.listener = listener;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * Called when the dialog goes away without a selection, so a host that is
     * only a picker entry point (the SAF activity) can close itself too.
     */
    public void setOnCancelListener(Runnable listener) {
        this.cancelListener = listener;
    }

    public void show() {
        settings = PreferenceManager.getDefaultSharedPreferences(context);
        iconLoader = new PickerIconLoader(context);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View view = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_file_picker, null);
        pathView = view.findViewById(R.id.file_picker_path);
        fileNameLayout = view.findViewById(R.id.file_picker_filename_layout);
        fileNameInput = view.findViewById(R.id.file_picker_filename);
        ImageButton sortButton = view.findViewById(R.id.file_picker_sort);
        EditText searchView = view.findViewById(R.id.file_picker_search);
        AppFont.applyTo(pathView);
        AppFont.applyTo(searchView);
        if (props.allowFileNameInput && fileNameLayout != null && fileNameInput != null) {
            fileNameLayout.setVisibility(View.VISIBLE);
            AppFont.applyTo(fileNameInput);
            if (!TextUtils.isEmpty(props.fileNameHint)) fileNameLayout.setHint(props.fileNameHint);
            if (!TextUtils.isEmpty(props.defaultFileName)) {
                fileNameInput.setText(props.defaultFileName);
                int dot = props.defaultFileName.lastIndexOf('.');
                if (dot > 0) fileNameInput.setSelection(0, dot);
                else fileNameInput.setSelection(props.defaultFileName.length());
            }
            fileNameInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void afterTextChanged(Editable s) {
                    if (fileNameLayout.getError() != null) fileNameLayout.setError(null);
                }
            });
        }
        searchView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                nameFilter = s.toString().toLowerCase(Locale.ROOT);
                reloadCurrent();
            }
        });
        FastScrollerRecyclerView recyclerView = view.findViewById(R.id.file_picker_list);
        recyclerView.setLayoutManager(new LinearLayoutManager(dialogContext));
        recyclerView.setAdapter(adapter = new PickerAdapter());

        currentDir = resolveStartDir();

        sortButton.setOnClickListener(v -> showSortDialog());
        try {
            ImageButton refreshButton = view.findViewById(R.id.file_picker_refresh);
            if (refreshButton != null) refreshButton.setOnClickListener(v -> refresh());
        } catch (Exception ignored) { }
        pathView.setOnClickListener(v -> {
            MaterialAlertDialogBuilder pathBuilder = BaseDialog.builder(context);
            View textInputLayout = LayoutInflater.from(pathBuilder.getContext())
                    .inflate(R.layout.material_edittext, null);
            EditText input = textInputLayout.findViewById(R.id.m_et_edittext);
            AppFont.applyTo(input);
            input.setText(((TextView) v).getText());
            AlertDialog ad = DialogUtil.showHorizontal(pathBuilder
                    .setTitle(R.string.path)
                    .setView(textInputLayout)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setNeutralButton(android.R.string.paste, null) // Note: Need to set it after otherwise the dialog auto close
                    .setPositiveButton(android.R.string.ok, null));
            applyChrome(ad);
            ad.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v1 -> {
                File inputPath = new File(input.getText().toString());
                if (isAccessibleDirectory(inputPath)) {
                    loadDirectory(inputPath);
                    ad.dismiss();
                } else {
                    feedback("Failed to navigate to " + inputPath);
                }
            });
            ad.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v2 -> {
                int selectionStart = input.getSelectionStart();
                int selectionEnd = input.getSelectionEnd();
                if (selectionStart != selectionEnd) {
                    input.getText().delete(selectionStart, selectionEnd);
                }
                CharSequence text = ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)).getText();
                if (TextUtils.isEmpty(text)) feedback(R.string.nothing_found_to_paste);
                else input.getText().insert(selectionStart, text);
            });
        });

        builder.setTitle(title != null ? title : context.getString(R.string.select))
                .setView(KeyboardUtil.boundedScroll(dialogContext, view, 1f))
                .setNegativeButton(android.R.string.cancel, null);
        if (props.allowFileNameInput) {
            builder.setPositiveButton(R.string.save, null);
        } else if (props.selection_mode == MULTI_MODE) {
            builder.setPositiveButton(R.string.select, (d, w) -> returnSelection());
        } else if (props.selection_type == DIR_SELECT || props.selection_type == FILE_AND_DIR_SELECT) {
            builder.setPositiveButton(R.string.select, (d, w) -> selectAndReturn(new String[]{currentDir.getAbsolutePath()}));
        }
        dialog = builder.create();
        KeyboardUtil.resizeForIme(dialog);
        dialog.setOnDismissListener(d -> {
            loadGeneration.incrementAndGet();
            if (!delivered && cancelListener != null) cancelListener.run();
        });
        loadDirectory(currentDir);
        // Refresh when the dialog window regains focus (files may have changed while open).
        try {
            dialog.setOnShowListener(d -> {
                DialogUtil.keepButtonsHorizontal(dialog);
                if (props.allowFileNameInput) {
                    Button saveBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
                    if (saveBtn != null) {
                        saveBtn.setOnClickListener(v1 -> confirmFileNameSave());
                    }
                }
                try {
                    Window w = dialog.getWindow();
                    if (w != null && w.getDecorView() != null) vFocusHelper(w.getDecorView());
                } catch (Exception ignored) { }
            });
        } catch (Exception ignored) { }
        sortButton.setOnLongClickListener(v -> { refresh(); return true; });
        dialog.show();
        applyChrome(dialog);
    }

    private void vFocusHelper(View decor) {
        try {
            decor.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) refresh();
            });
        } catch (Exception ignored) { }
    }

    private File resolveStartDir() {
        String saved = props.restoreLastPath ? settings.getString(prefLastPath(), null) : null;
        if (saved != null) {
            File savedDir = new File(saved);
            if (isAccessibleDirectory(savedDir)) return savedDir;
        }
        if (props.offset != null && isAccessibleDirectory(props.offset)) return props.offset;
        if (props.root != null && isAccessibleDirectory(props.root)) return props.root;
        return Environment.getExternalStorageDirectory();
    }

    private boolean isAccessibleDirectory(File directory) {
        if (directory.isDirectory() && directory.canRead()) return true;
        return PrivilegeManager.Files.fileOpsConfigured(context)
                && PrivilegeManager.Files.fileOpsOn(context)
                && PrivilegeManager.Files.isDirectory(context, directory.getAbsolutePath());
    }

    public String getCurrentDirectory() {
        return currentDir == null ? null : currentDir.getAbsolutePath();
    }

    private String prefLastPath() {
        return FilePickerSupport.resolveLastPathPreferenceKey(props.preferenceKey);
    }

    private void confirmFileNameSave() {
        String raw = fileNameInput != null && fileNameInput.getText() != null
                ? fileNameInput.getText().toString() : "";
        String normalized = FilePickerSupport.normalizeSaveFileName(raw, props.requiredExtension);
        if (normalized == null) {
            if (fileNameLayout != null) fileNameLayout.setError(context.getString(R.string.invalid_filename));
            return;
        }
        if (fileNameLayout != null) fileNameLayout.setError(null);
        File targetDir = currentDir != null ? currentDir : resolveStartDir();
        selectAndReturn(new String[]{new File(targetDir, normalized).getAbsolutePath()});
    }

    private void loadDirectory(File dir) {
        if (dir == null) return;
        final boolean dirChanged = !dir.equals(loadedDir);
        currentDir = dir;
        pathView.setText(dir.getAbsolutePath());
        if (props.restoreLastPath) {
            settings.edit().putString(prefLastPath(), dir.getAbsolutePath()).apply();
        }
        if (!dirChanged && loadedRawFiles != null) {
            bindRawFiles(loadedRawFiles);
            return;
        }
        entries.clear();
        adapter.notifyDataSetChanged();
        final int seq = loadGeneration.incrementAndGet();
        AppExecutors.io().execute(() -> {
            File[] raw = fetchRawDirectoryEntries(dir);
            mainHandler.post(() -> {
                if (seq != loadGeneration.get() || !dir.equals(currentDir)) return;
                if (context instanceof Activity a && (a.isFinishing() || a.isDestroyed())) return;
                loadedDir = dir;
                loadedRawFiles = raw;
                bindRawFiles(raw);
            });
        });
    }

    @Nullable
    private File[] fetchRawDirectoryEntries(File dir) {
        File[] files = dir.listFiles();
        boolean needsStat = files == null || files.length == 0;
        if (files != null) {
            for (File entry : files) {
                if (!entry.isDirectory() && !entry.isFile()) {
                    needsStat = true;
                    break;
                }
            }
        }
        if (needsStat && PrivilegeManager.Files.fileOpsConfigured(context)
                && PrivilegeManager.Files.fileOpsOn(context)) {
            // Android/data, /data and friends cannot be listed by this uid;
            // borrow the root/Shizuku backend so the picker browses exactly the
            // folders the file manager does.
            try {
                File[] elevated = PrivilegeManager.Files.listWithStat(context, dir.getAbsolutePath());
                if (elevated != null) files = elevated;
            } catch (Exception ignored) {
            }
        }
        return files;
    }

    private void bindRawFiles(@Nullable File[] files) {
        entries.clear();
        if (files != null) {
            List<File> list = new ArrayList<>();
            for (File f : files) {
                if (f == null) continue;
                if (f.isFile() && !passesExtension(f)) continue;
                if (!matchesFilter(f)) continue;
                if (!nameFilter.isEmpty() && !f.getName().toLowerCase(Locale.ROOT).contains(nameFilter)) continue;
                list.add(f);
            }
            sortFiles(list);
            entries.addAll(list);
        }
        adapter.notifyDataSetChanged();
    }

    private boolean passesExtension(File f) {
        if (props.extensions == null || props.extensions.length == 0) return true;
        String ext = FilenameUtils.getExtension(f.getName()).toLowerCase(Locale.ROOT);
        for (String allowed : props.extensions) {
            String a = allowed.toLowerCase(Locale.ROOT);
            if (a.startsWith(".")) a = a.substring(1);
            if (ext.equals(a)) return true;
        }
        return false;
    }

    private boolean matchesFilter(File f) {
        int filter = settings.getInt(PREF_FILTER, 0); // 0 all, 1 files, 2 folders
        if (filter == 0) return true;
        return (filter == 1) ? f.isFile() : f.isDirectory();
    }

    private void sortFiles(List<File> list) {
        int sortBy = settings.getInt(PREF_SORT, 0); // 0 name, 1 size, 2 date, 3 type
        boolean reverse = settings.getBoolean(PREF_REVERSE, false);
        list.sort((f1, f2) -> {
            int result;
            switch (sortBy) {
                case 1:
                    result = Long.compare(f1.length(), f2.length());
                    break;
                case 2:
                    result = Long.compare(f1.lastModified(), f2.lastModified());
                    break;
                case 3:
                    result = extOf(f1).compareToIgnoreCase(extOf(f2));
                    if (result == 0) result = FileSorting.compareNaturalIgnoreCase(f1.getName(), f2.getName());
                    break;
                default:
                    result = FileSorting.compareNaturalIgnoreCase(f1.getName(), f2.getName());
                    break;
            }
            if (f1.isDirectory() && !f2.isDirectory()) return -1;
            if (!f1.isDirectory() && f2.isDirectory()) return 1;
            return reverse ? -result : result;
        });
    }

    private static String extOf(File f) {
        return FilenameUtils.getExtension(f.getName());
    }

    private void showSortDialog() {
        int sortBy = settings.getInt(PREF_SORT, 0);
        boolean reverse = settings.getBoolean(PREF_REVERSE, false);
        String[] options = {
                context.getString(R.string.sort_name),
                context.getString(R.string.sort_size),
                context.getString(R.string.sort_date),
                "Type"
        };
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        RadioGroup group = new RadioGroup(dialogContext);
        group.setPadding(dp(dialogContext, 16), dp(dialogContext, 8),
                dp(dialogContext, 16), dp(dialogContext, 8));
        for (int i = 0; i < options.length; i++) {
            RadioButton rb = new RadioButton(dialogContext);
            rb.setText(options[i]);
            rb.setId(i);
            rb.setMinimumHeight(dp(dialogContext, 48));
            AppFont.applyTo(rb);
            if (i == sortBy) rb.setChecked(true);
            group.addView(rb);
        }
        SortDirectionToggle directionToggle = new SortDirectionToggle(dialogContext);
        directionToggle.setDescending(reverse);
        applyAppFontToTexts(directionToggle);
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(group);
        content.addView(directionToggle);
        AlertDialog sortDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.sort_by)
                .setView(boundedScroll(dialogContext, content))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    settings.edit()
                            .putInt(PREF_SORT, group.getCheckedRadioButtonId())
                            .putBoolean(PREF_REVERSE, directionToggle.isDescending())
                            .apply();
                    reloadCurrent();
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(sortDialog);
    }

    private void reloadCurrent() {
        loadDirectory(currentDir);
    }

    public void dismiss() {
        cancelListener = null;
        loadGeneration.incrementAndGet();
        try {
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (Exception ignored) {
        }
    }

    public void refresh() {
        try {
            loadedDir = null;
            loadedRawFiles = null;
            if (currentDir != null) loadDirectory(currentDir);
        } catch (Exception ignored) { }
    }

    private void handleClick(File f) {
        if (f.isDirectory()) {
            loadDirectory(f);
        } else if (props.allowFileNameInput && fileNameInput != null) {
            String name = f.getName();
            fileNameInput.setText(name);
            fileNameInput.setSelection(name.length());
            if (fileNameLayout != null) fileNameLayout.setError(null);
        } else {
            if (props.selection_mode == MULTI_MODE) toggleSelection(f);
            else selectAndReturn(new String[]{f.getAbsolutePath()});
        }
    }

    private boolean handleLongClick(File f) {
        if (props.selection_mode == MULTI_MODE) {
            toggleSelection(f);
            return true;
        }
        if (f.isDirectory() && props.selection_mode == SINGLE_MODE
                && (props.selection_type == DIR_SELECT || props.selection_type == FILE_AND_DIR_SELECT)) {
            selectAndReturn(new String[]{f.getAbsolutePath()});
            return true;
        }
        return false;
    }

    private void toggleSelection(File f) {
        String path = f.getAbsolutePath();
        if (!selectedPaths.add(path)) selectedPaths.remove(path);
        adapter.notifyDataSetChanged();
    }

    private void selectAndReturn(String[] paths) {
        delivered = true;
        if (listener != null) listener.onFileSelected(paths);
        dialog.dismiss();
    }

    // The picker is not always hosted by an Activity (e.g. a stored context);
    // MpFeedback's Context overload keeps the plain Toast shape for those.
    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    private void feedback(CharSequence message) {
        if (context instanceof Activity activity) {
            MpFeedback.show(activity, message, null);
        } else {
            MpFeedback.show(context, message, null);
        }
    }

    private void returnSelection() {
        if (selectedPaths.isEmpty()) {
            feedback(R.string.select_none);
            return;
        }
        delivered = true;
        if (listener != null) listener.onFileSelected(selectedPaths.toArray(new String[0]));
        dialog.dismiss();
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static void applyAppFontToTexts(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyAppFontToTexts(group.getChildAt(i));
            }
        }
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Bounded-scroll precedent (48dp minimum viewport, 55% cap): AppCompat
     * replaces custom-view LayoutParams during attachment, so measurement
     * is bounded instead, respecting the space left by the title/actions.
     */
    private static NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(cap55, Math.max(0, available));
                }
                int minViewport = Math.min(dp(getContext(), 48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private class PickerAdapter extends RecyclerView.Adapter<PickerAdapter.ViewHolder> {

        @Override
        public int getItemCount() {
            return entries.size() + 1;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ViewHolder holder = new ViewHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.dialog_file_picker_item, parent, false));
            AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
            int scale = prefs.fileListScale();
            int padV = prefs.rowPaddingVerticalPx(scale);
            holder.itemView.setPaddingRelative(
                    holder.itemView.getPaddingStart(), padV, holder.itemView.getPaddingEnd(), padV);
            holder.itemView.setMinimumHeight(prefs.rowMinHeightPx(scale));
            holder.fileNameView.setTextSize(prefs.nameTextSize(scale));
            float density = holder.itemView.getResources().getDisplayMetrics().density;
            int iconPx = Math.max(1, Math.round(30f * scale / 100f * density));
            ViewGroup.LayoutParams iconLp = holder.fileIconView.getLayoutParams();
            if (iconLp != null && (iconLp.width != iconPx || iconLp.height != iconPx)) {
                iconLp.width = iconLp.height = iconPx;
                holder.fileIconView.setLayoutParams(iconLp);
            }
            AppFont.applyTo(holder.fileNameView);
            AppFont.applyTo(holder.fileDateView);
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (position == 0) {
                FileNameTextView.setFileName(holder.fileNameView, "..", true);
                iconLoader.setupUpView(holder.fileIconView, holder.fileDateView);
                holder.itemView.setBackgroundColor(Color.TRANSPARENT);
                if (holder.selectIndicatorView != null) holder.selectIndicatorView.setVisibility(View.GONE);
                holder.itemView.setOnClickListener(v -> {
                    File parent = currentDir.getParentFile();
                    if (parent != null) loadDirectory(parent);
                });
                return;
            }
            File f = entries.get(position - 1);
            iconLoader.setupFileView(f, holder.fileIconView, holder.fileDateView);
            FileNameTextView.setFileName(holder.fileNameView, f.getName(), f.isDirectory());
            boolean selected = selectedPaths.contains(f.getAbsolutePath());
            Context itemContext = holder.itemView.getContext();
            int primary = MaterialColors.getColor(itemContext,
                    com.google.android.material.R.attr.colorPrimary, 0xFF3399FF);
            holder.itemView.setBackgroundColor(selected
                    ? ColorUtils.setAlphaComponent(primary, 0x22) : Color.TRANSPARENT);
            if (holder.selectIndicatorView != null) {
                if (props.selection_mode == MULTI_MODE) {
                    holder.selectIndicatorView.setVisibility(View.VISIBLE);
                    holder.selectIndicatorView.setImageResource(selected ? R.drawable.baseline_check_circle_24 : R.drawable.ic_circle_outline_24);
                    holder.selectIndicatorView.setColorFilter(selected ? primary
                            : MaterialColors.getColor(itemContext,
                                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888));
                    holder.selectIndicatorView.setOnClickListener(v -> toggleSelection(f));
                } else {
                    holder.selectIndicatorView.setVisibility(View.GONE);
                }
            }
            holder.itemView.setOnClickListener(v -> handleClick(f));
            holder.itemView.setOnLongClickListener(v -> handleLongClick(f));
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView fileNameView, fileDateView;
            final ImageView fileIconView;
            final ImageView selectIndicatorView;

            ViewHolder(View v) {
                super(v);
                fileNameView = v.findViewById(R.id.fileName);
                fileIconView = v.findViewById(R.id.fileIcon);
                fileDateView = v.findViewById(R.id.fileDate);
                selectIndicatorView = v.findViewById(R.id.selectIndicator);
            }
        }
    }
}
