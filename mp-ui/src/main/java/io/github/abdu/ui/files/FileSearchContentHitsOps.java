// Split from FileSearchController: find-in-files content hits dialog and hit opening.
package io.github.abdu.ui.files;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import io.github.abdu.domain.files.ContentHit;
import io.github.abdu.domain.files.FileGlobRules;
import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.common.views.ResponsiveButtonBar;
import io.github.abdu.ui.editor.text.TextEditorActivity;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.archive.ZipCompat;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class FileSearchContentHitsOps {
    private FileSearchContentHitsOps() {}
    static final class XmlFileGroup {
        final String displayName;
        final String fileName;
        final String directoryPath;
        final List<ContentHit> hits = new ArrayList<>();

        XmlFileGroup(String displayName) {
            this.displayName = displayName;
            int lastSlash = displayName.lastIndexOf('/');
            if (lastSlash >= 0) {
                this.fileName = displayName.substring(lastSlash + 1);
                this.directoryPath = "/" + displayName.substring(0, lastSlash);
            } else {
                this.fileName = displayName;
                this.directoryPath = "/";
            }
        }
    }
    public static void showContentHitsDialog(FileSearchController host, List<ContentHit> hits,
            String query, boolean regex, boolean matchCase) {
        MainActivity activity = host.activity;
        LinkedHashMap<String, XmlFileGroup> groupsMap = new LinkedHashMap<>();
        for (ContentHit hit : hits) {
            String path = (hit.displayPath() != null && !hit.displayPath().isEmpty()) ? hit.displayPath() : hit.file().getName();
            XmlFileGroup group = groupsMap.get(path);
            if (group == null) {
                group = new XmlFileGroup(path);
                groupsMap.put(path, group);
            }
            group.hits.add(hit);
        }
        List<XmlFileGroup> allGroups = new ArrayList<>(groupsMap.values());
        List<XmlFileGroup> filteredGroups = new ArrayList<>(allGroups);

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        header.setPadding(pad, pad, pad, UiButtons.dp(dialogContext, 8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredGroups.size()));
        titleText.setTextSize(18);
        AppFont.bold(titleText);
        AppFont.applyTo(titleText);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, dialogContext.getString(R.string.filter));
        header.addView(filterBtn);
        root.addView(header);

        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        if (searchInput != null) {
            searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
            AppFont.applyTo(searchInput);
        }
        filterField.setVisibility(View.GONE);
        root.addView(filterField);

        filterBtn.setOnClickListener(v -> {
            if (filterField.getVisibility() == View.VISIBLE) {
                filterField.setVisibility(View.GONE);
                if (searchInput != null) searchInput.setText("");
            } else {
                filterField.setVisibility(View.VISIBLE);
                if (searchInput != null) searchInput.requestFocus();
            }
        });

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        list.setLayoutParams(listParams);
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, true);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        clearBtn.setOnClickListener(v -> {
            host.shouldRestoreSearchDialogOnResume = false;
            host.lastXmlHits = null;
            host.lastXmlQuery = null;
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            host.shouldRestoreSearchDialogOnResume = false;
            dialog.dismiss();
        });

        host.activeSearchDialog = dialog;
        host.shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (host.activeSearchDialog == dialog) {
                host.activeSearchDialog = null;
            }
        });
        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int pad = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                row.setPadding(pad, UiButtons.dp(dialogContext, 8), pad, UiButtons.dp(dialogContext, 8));

                ImageView icon = new ImageView(dialogContext);
                int iconSize = (int) (24 * activity.getResources().getDisplayMetrics().density + 0.5f);
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(iconSize, iconSize);
                iconParams.rightMargin = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                icon.setLayoutParams(iconParams);
                icon.setImageResource(R.drawable.code_24px);
                icon.setColorFilter(0xFF3860AF);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textCol.setLayoutParams(colParams);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                AppFont.bold(title);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.START);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);

                textCol.addView(title);
                textCol.addView(sub);
                row.addView(textCol);

                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                XmlFileGroup group = filteredGroups.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                String countSuffix = group.hits.size() > 1 ? " (" + group.hits.size() + ")" : "";
                title.setText(group.fileName + countSuffix);
                sub.setText(group.directoryPath);

                row.setOnClickListener(v -> {
                    if (!group.hits.isEmpty()) {
                        openContentHit(activity, group.hits.get(0), query, regex, matchCase);
                    }
                });
            }

            @Override
            public int getItemCount() {
                return filteredGroups.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredGroups.clear();
                for (XmlFileGroup g : allGroups) {
                    if (q.isEmpty() || g.fileName.toLowerCase(Locale.ROOT).contains(q)
                            || g.directoryPath.toLowerCase(Locale.ROOT).contains(q)) {
                        filteredGroups.add(g);
                    }
                }
                titleText.setText(activity.getString(R.string.search_results_count, filteredGroups.size()));
                adapter.notifyDataSetChanged();
            }
        });

        activity.dialogUtil.styleAlertDialog(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
    public static void openContentHit(MainActivity activity, ContentHit hit, String query, boolean regex, boolean matchCase) {
        AppExecutors.io().execute(() -> {
            try {
                File target = hit.file();
                File readableTarget = PrivilegeManager.Staging.ensureReadable(activity, target);
                String entryPath = hit.displayPath();
                Intent intent = new Intent(activity, TextEditorActivity.class);
                String searchQuery = query;
                boolean isRegex = regex;
                if (!isRegex && (query.contains("*") || query.contains("?"))) {
                    Pattern p = FileSearch.compilePattern(query, matchCase, false);
                    if (p != null) {
                        searchQuery = p.pattern();
                        isRegex = true;
                    }
                }
                intent.putExtra("search", searchQuery);
                intent.putExtra("searchRegex", isRegex);
                intent.putExtra("searchMatchCase", matchCase);

                io.github.abdu.domain.files.FileGlobRules rules =
                        FileGlobRules.defaultInstance;
                boolean isArchive = readableTarget.isFile() && rules.isArchiveFileName(target.getName())
                        && rules.isDistinctEntryPath(entryPath, target.getName());

                if (isArchive) {
                    // ZipCompat resolves the entry by the browsed name with the
                    // archive's legacy charset applied; java.util.zip's decode
                    // would miss legacy Chinese entries entirely.
                    try {
                        File cacheDir = new File(activity.getCacheDir(), "xml_search_" + System.currentTimeMillis());
                        cacheDir.mkdirs();
                        String entryFileName = new File(entryPath).getName();
                        File tempFile = new File(cacheDir, entryFileName);
                        try (InputStream is = ZipCompat.openEntry(readableTarget, entryPath);
                             FileOutputStream fos = new FileOutputStream(tempFile)) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                        }

                        intent.putExtra("path", tempFile.getAbsolutePath());
                        intent.putExtra("zf", target.getAbsolutePath());
                        intent.putExtra("zipEntryPath", entryPath);
                        boolean isAxml = false;
                        try (InputStream is = new FileInputStream(tempFile)) {
                            isAxml = FileUtils.isAxml(is);
                        }
                        if (isAxml) {
                            intent.putExtra("axml", true);
                            try {
                                File tmpRss = new File(cacheDir, "resources.arsc");
                                try (InputStream ris = ZipCompat.openEntry(readableTarget, "resources.arsc");
                                     FileOutputStream rfos = new FileOutputStream(tmpRss)) {
                                    byte[] buf = new byte[8192];
                                    int n;
                                    while ((n = ris.read(buf)) != -1) rfos.write(buf, 0, n);
                                }
                                // rssPath alone is enough: the editor parses the
                                // resource table and decodes the entry itself.
                                intent.putExtra("rssPath", tmpRss.getAbsolutePath());
                            } catch (IOException ignored) {
                                // archives without resources.arsc still open
                            }
                        }
                    } catch (IOException e) {
                        return;
                    }
                } else {
                    File file = readableTarget;
                    intent.putExtra("path", file.getAbsolutePath());
                    if (!file.getAbsolutePath().equals(target.getAbsolutePath())) {
                        intent.putExtra("rootOriginalPath", target.getAbsolutePath());
                    }
                    boolean isAxml = false;
                    boolean isAbx = false;
                    try (InputStream is = FileUtils.getInputStream(file)) {
                        isAbx = FileUtils.isAbx(is);
                    } catch (Exception ignored) {}
                    if (!isAbx) {
                        try (InputStream is = FileUtils.getInputStream(file)) {
                            isAxml = FileUtils.isAxml(is);
                        } catch (Exception ignored) {}
                    }
                    // Flags only: the editor decodes ABX/AXML itself from the
                    // file; pre-decoded text can exceed the intent/binder size
                    // limit on big files (see FileOpener.handleFileClick).
                    if (isAbx) {
                        intent.putExtra("abx", true);
                    } else if (isAxml) {
                        intent.putExtra("axml", true);
                    }
                }
                AppExecutors.runOnUiIfAlive(activity, () -> activity.startActivityForResult(intent, 757));
            } catch (Exception e) {
                new ErrorUtil(activity).showError(e);
            }
        });
    }
}
