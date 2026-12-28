package io.github.abdurazaaqmohammed.ui.files.crypto;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoExtractResult;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoFilePort;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoResult;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.PackageMetaCache;

/** Content-first decryption and file analysis workspace. */
public class FileCryptoActivity extends BaseActivity {

    public static final String EXTRA_PATH = "file_crypto_path";
    private static final int REQ_FILE = 7601;
    private static final int REQ_DIR = 7602;

    private static final String KEY_PASSWORD = "file_crypto_password";
    private static final String KEY_KEY = "file_crypto_key";
    private static final String KEY_IV = "file_crypto_iv";
    private static final String KEY_OUTPUT = "file_crypto_output";
    private static final String KEY_SOURCE_PATH = "file_crypto_source_path";
    private static final String KEY_SOURCE_LABEL = "file_crypto_source_label";
    private static final String KEY_FINDINGS = "file_crypto_findings";
    private static final String KEY_SELECTED_INDEX = "file_crypto_selected_index";
    private static final String KEY_STATUS = "file_crypto_status";
    private static final String KEY_DETAIL = "file_crypto_detail";
    private static final String KEY_LIST_POS = "file_crypto_list_pos";
    private static final String KEY_LIST_TOP = "file_crypto_list_top";
    private static final String KEY_PAGE_SCROLL_Y = "file_crypto_page_scroll_y";

    private TextView sourceInfo;
    private TextView statusText;
    private TextView detailText;
    private TextView keyStatus;
    private EditText passwordInput;
    private EditText keyInput;
    private EditText ivInput;
    private EditText outputInput;
    private CheckBox allBox;
    private ProgressBar progress;
    private ListView list;
    private ArrayAdapter<String> adapter;

    private final List<CryptoFinding> findings = new ArrayList<>();
    private File source;
    private String sourceLabel = "";
    private CryptoFinding selected;
    private CryptoResult lastResult;
    private File lastOutput;
    private UiStorePort.Store prefs;
    private MaterialToolbar toolbar;
    private ScrollView pageScroll;

    private String pendingPassword;
    private String pendingKey;
    private String pendingIv;
    private String pendingOutput;
    private String pendingSourcePath;
    private String pendingSourceLabel;
    private String pendingStatus;
    private String pendingDetail;
    private ArrayList<CryptoFinding> pendingFindings;
    private int pendingSelectedIndex = -1;
    private int pendingListPos = -1;
    private int pendingListTop;
    private int pendingPageScrollY = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            // Everything in this programmatic UI lacks view ids, so plain
            // recreation would otherwise reset the typed inputs to their
            // prefs seeds and drop the scanned workspace; the
            // minimize-parked path below stays the parked-state route.
            pendingPassword = savedInstanceState.getString(KEY_PASSWORD);
            pendingKey = savedInstanceState.getString(KEY_KEY);
            pendingIv = savedInstanceState.getString(KEY_IV);
            pendingOutput = savedInstanceState.getString(KEY_OUTPUT);
            pendingSourcePath = savedInstanceState.getString(KEY_SOURCE_PATH);
            pendingSourceLabel = savedInstanceState.getString(KEY_SOURCE_LABEL);
            pendingStatus = savedInstanceState.getString(KEY_STATUS);
            pendingDetail = savedInstanceState.getString(KEY_DETAIL);
            pendingSelectedIndex = savedInstanceState.getInt(KEY_SELECTED_INDEX, -1);
            pendingListPos = savedInstanceState.getInt(KEY_LIST_POS, -1);
            pendingListTop = savedInstanceState.getInt(KEY_LIST_TOP, 0);
            pendingPageScrollY = savedInstanceState.getInt(KEY_PAGE_SCROLL_Y, -1);
            ArrayList<Bundle> savedFindings =
                    savedInstanceState.getParcelableArrayList(KEY_FINDINGS);
            if (savedFindings != null) {
                pendingFindings = new ArrayList<>(savedFindings.size());
                for (Bundle item : savedFindings) {
                    if (item != null) pendingFindings.add(new SavedFinding(item));
                }
            }
        }
        prefs = ServiceLocator.get().uiStore().open("file_crypto_ui");
        buildUi();
        EditorLongPressHints.showMinimizeOnlyHint(this, "file_crypto", R.string.file_crypto_title);
        ParkedCryptoState parked = takeParkedState(ParkedCryptoState.class);
        if (parked != null && parked.source != null) {
            applyRestoredWorkspace(parked.source, parked.sourceLabel, parked.findings,
                    parked.selected, parked.statusText, parked.detailText);
            return;
        }
        if (pendingPassword != null) passwordInput.setText(pendingPassword);
        if (pendingKey != null) keyInput.setText(pendingKey);
        if (pendingIv != null) ivInput.setText(pendingIv);
        if (pendingOutput != null) outputInput.setText(pendingOutput);
        if (pendingFindings != null || pendingSourcePath != null) {
            File restoredSource = pendingSourcePath != null ? new File(pendingSourcePath) : null;
            List<CryptoFinding> restoredFindings = pendingFindings != null
                    ? pendingFindings : new ArrayList<>();
            CryptoFinding restoredSelected = pendingSelectedIndex >= 0
                    && pendingSelectedIndex < restoredFindings.size()
                    ? restoredFindings.get(pendingSelectedIndex) : null;
            applyRestoredWorkspace(restoredSource, pendingSourceLabel, restoredFindings,
                    restoredSelected, pendingStatus, pendingDetail);
            if (pendingListPos >= 0 && list != null && adapter.getCount() > 0) {
                int pos = Math.min(pendingListPos, adapter.getCount() - 1);
                int top = pendingListTop;
                list.post(() -> list.setSelectionFromTop(pos, top));
            }
            if (pendingPageScrollY > 0 && pageScroll != null) {
                int restoreY = pendingPageScrollY;
                // Content height is only known after the first layout.
                pageScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                        new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                            @Override
                            public void onGlobalLayout() {
                                pageScroll.getViewTreeObserver()
                                        .removeOnGlobalLayoutListener(this);
                                pageScroll.scrollTo(0, restoreY);
                            }
                        });
            }
            return;
        }
        String requested = getIntent().getStringExtra(EXTRA_PATH);
        if (requested != null && !requested.isEmpty()) {
            File requestedFile = new File(requested);
            if (requestedFile.exists()) setSource(requestedFile, "");
        }
    }

    // Shared by the minimize-parked restore and the plain-recreation
    // bundle restore: repopulates the workspace without rescanning.
    private void applyRestoredWorkspace(File restoredSource, String restoredLabel,
                                        List<CryptoFinding> restoredFindings,
                                        CryptoFinding restoredSelected,
                                        CharSequence restoredStatus, CharSequence restoredDetail) {
        source = restoredSource;
        sourceLabel = restoredLabel != null ? restoredLabel : "";
        findings.clear();
        if (restoredFindings != null) findings.addAll(restoredFindings);
        selected = restoredSelected;
        adapter.clear();
        for (CryptoFinding f : findings) {
            adapter.add(f.shortLabel() + "\n" + port().formatSize(f.size())
                    + "  ·  " + f.path());
        }
        adapter.notifyDataSetChanged();
        if (source != null) {
            sourceInfo.setText(getString(R.string.crypto_source) + ": " + source.getName() + "\n"
                    + source.getAbsolutePath() + (sourceLabel.isEmpty() ? "" : "\n" + sourceLabel));
        }
        if (restoredStatus != null) statusText.setText(restoredStatus);
        if (restoredDetail != null) detailText.setText(restoredDetail);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (passwordInput != null && passwordInput.getText() != null) {
            outState.putString(KEY_PASSWORD, passwordInput.getText().toString());
        }
        if (keyInput != null && keyInput.getText() != null) {
            outState.putString(KEY_KEY, keyInput.getText().toString());
        }
        if (ivInput != null && ivInput.getText() != null) {
            outState.putString(KEY_IV, ivInput.getText().toString());
        }
        if (outputInput != null && outputInput.getText() != null) {
            outState.putString(KEY_OUTPUT, outputInput.getText().toString());
        }
        if (source != null) {
            outState.putString(KEY_SOURCE_PATH, source.getAbsolutePath());
            outState.putString(KEY_SOURCE_LABEL, sourceLabel);
        }
        ArrayList<Bundle> savedFindings = new ArrayList<>(findings.size());
        for (CryptoFinding f : findings) {
            if (f != null) savedFindings.add(SavedFinding.toBundle(f));
        }
        outState.putParcelableArrayList(KEY_FINDINGS, savedFindings);
        outState.putInt(KEY_SELECTED_INDEX, selected != null ? findings.indexOf(selected) : -1);
        if (statusText != null && statusText.getText() != null) {
            outState.putString(KEY_STATUS, statusText.getText().toString());
        }
        if (detailText != null && detailText.getText() != null) {
            outState.putString(KEY_DETAIL, detailText.getText().toString());
        }
        if (list != null) {
            outState.putInt(KEY_LIST_POS, list.getFirstVisiblePosition());
            View first = list.getChildAt(0);
            outState.putInt(KEY_LIST_TOP, first == null ? 0 : first.getTop());
        }
        if (pageScroll != null) {
            outState.putInt(KEY_PAGE_SCROLL_Y, pageScroll.getScrollY());
        }
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.file_crypto_title,
                source != null ? source.getName() : null);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedCryptoState(
                source,
                sourceLabel,
                new ArrayList<>(findings),
                selected,
                statusText != null ? statusText.getText() : null,
                detailText != null ? detailText.getText() : null);
    }

    private static final class ParkedCryptoState implements MinimizedEditors.ParkedState {
        final File source;
        final String sourceLabel;
        final List<CryptoFinding> findings;
        final CryptoFinding selected;
        final CharSequence statusText;
        final CharSequence detailText;

        ParkedCryptoState(File source, String sourceLabel, List<CryptoFinding> findings,
                          CryptoFinding selected, CharSequence statusText,
                          CharSequence detailText) {
            this.source = source;
            this.sourceLabel = sourceLabel;
            this.findings = findings;
            this.selected = selected;
            this.statusText = statusText;
            this.detailText = detailText;
        }

        @Override
        public void discard() {
            findings.clear();
        }
    }

    /** Parcel-free snapshot so findings survive Bundle recreation behind the domain interface. */
    private static final class SavedFinding implements CryptoFinding {
        private final String path;
        private final String name;
        private final String container;
        private final String type;
        private final String encoding;
        private final String cipher;
        private final String status;
        private final String detail;
        private final String archivePath;
        private final String entryName;
        private final String textPreview;
        private final String kind;
        private final long size;
        private final double entropy;
        private final int confidence;
        private final boolean encoded;
        private final boolean compressed;
        private final boolean encrypted;
        private final boolean needsKey;
        private final boolean zipEncrypted;
        private final boolean tooLarge;

        SavedFinding(Bundle b) {
            path = text(b, "path");
            name = text(b, "name");
            container = text(b, "container");
            type = text(b, "type");
            encoding = text(b, "encoding");
            cipher = text(b, "cipher");
            status = text(b, "status");
            detail = text(b, "detail");
            archivePath = text(b, "archivePath");
            entryName = text(b, "entryName");
            textPreview = text(b, "textPreview");
            kind = text(b, "kind");
            size = b.getLong("size");
            entropy = b.getDouble("entropy");
            confidence = b.getInt("confidence");
            encoded = b.getBoolean("encoded");
            compressed = b.getBoolean("compressed");
            encrypted = b.getBoolean("encrypted");
            needsKey = b.getBoolean("needsKey");
            zipEncrypted = b.getBoolean("zipEncrypted");
            tooLarge = b.getBoolean("tooLarge");
        }

        static Bundle toBundle(CryptoFinding f) {
            Bundle b = new Bundle();
            b.putString("path", f.path());
            b.putString("name", f.name());
            b.putString("container", f.container());
            b.putString("type", f.type());
            b.putString("encoding", f.encoding());
            b.putString("cipher", f.cipher());
            b.putString("status", f.status());
            b.putString("detail", f.detail());
            b.putString("archivePath", f.archivePath());
            b.putString("entryName", f.entryName());
            b.putString("textPreview", f.textPreview());
            b.putString("kind", f.kind());
            b.putLong("size", f.size());
            b.putDouble("entropy", f.entropy());
            b.putInt("confidence", f.confidence());
            b.putBoolean("encoded", f.encoded());
            b.putBoolean("compressed", f.compressed());
            b.putBoolean("encrypted", f.encrypted());
            b.putBoolean("needsKey", f.needsKey());
            b.putBoolean("zipEncrypted", f.zipEncrypted());
            b.putBoolean("tooLarge", f.tooLarge());
            return b;
        }

        private static String text(Bundle b, String key) {
            String value = b.getString(key);
            return value != null ? value : "";
        }

        @Override public String path() { return path; }
        @Override public String name() { return name; }
        @Override public String container() { return container; }
        @Override public String type() { return type; }
        @Override public String encoding() { return encoding; }
        @Override public String cipher() { return cipher; }
        @Override public String status() { return status; }
        @Override public String detail() { return detail; }
        @Override public String archivePath() { return archivePath; }
        @Override public String entryName() { return entryName; }
        @Override public String textPreview() { return textPreview; }
        @Override public String kind() { return kind; }
        @Override public long size() { return size; }
        @Override public double entropy() { return entropy; }
        @Override public int confidence() { return confidence; }
        @Override public boolean encoded() { return encoded; }
        @Override public boolean compressed() { return compressed; }
        @Override public boolean encrypted() { return encrypted; }
        @Override public boolean needsKey() { return needsKey; }
        @Override public boolean zipEncrypted() { return zipEncrypted; }
        @Override public boolean tooLarge() { return tooLarge; }

        @Override
        public boolean interesting() {
            return encoded || compressed || encrypted || needsKey || zipEncrypted
                    || "ENCRYPTION".equals(kind) || "ENCODING".equals(kind)
                    || "COMPRESSION".equals(kind) || "ARCHIVE".equals(kind);
        }

        @Override
        public String shortLabel() {
            return name + "  ·  " + type + "  ·  " + status;
        }
    }

    private CryptoFilePort port() {
        return ServiceLocator.get().cryptoFilePort();
    }

    private int color(int attr) {
        View v = findViewById(android.R.id.content);
        if (v == null) v = getWindow().getDecorView();
        return MaterialColors.getColor(v, attr, 0xFF121212);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(color(com.google.android.material.R.attr.colorSurface));
        setContentView(root);

        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.file_crypto_title);
        toolbar.setSubtitle(R.string.file_crypto_subtitle);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.getMenu().add(0, 1, 0, R.string.crypto_copy_report);
        toolbar.getMenu().add(0, 2, 1, R.string.crypto_smart_analysis);
        toolbar.getMenu().add(0, 3, 2, R.string.minimize);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                copyReport();
                return true;
            }
            if (item.getItemId() == 2) {
                askAi();
                return true;
            }
            if (item.getItemId() == 3) {
                MinimizedEditors.minimize(this, getMinimizeTitle());
                return true;
            }
            return false;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar,
                () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        root.addView(toolbar);

        ScrollView scroll = new ScrollView(this);
        pageScroll = scroll;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(8), dp(14), dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        MaterialCardView sourceCard = card(body);
        LinearLayout sourceBox = column(sourceCard);
        sourceBox.addView(title(getString(R.string.crypto_source)));
        sourceInfo = text(getString(R.string.crypto_no_source));
        sourceInfo.setTextIsSelectable(true);
        sourceBox.addView(sourceInfo);
        LinearLayout sourceRow = row();
        MaterialButton file = button(getString(R.string.crypto_btn_file));
        file.setOnClickListener(v -> pickFile());
        MaterialButton dir = button(getString(R.string.crypto_btn_dir));
        dir.setOnClickListener(v -> pickDir());
        MaterialButton app = button(getString(R.string.crypto_btn_app));
        app.setOnClickListener(v -> pickInstalledApp());
        sourceRow.addView(file);
        sourceRow.addView(dir);
        sourceRow.addView(app);
        sourceBox.addView(sourceRow);

        MaterialCardView actionCard = card(body);
        LinearLayout actions = column(actionCard);
        actions.addView(title(getString(R.string.crypto_actions)));
        allBox = new CheckBox(this);
        allBox.setText(R.string.crypto_show_all);
        allBox.setChecked(prefs.getBoolean("show_all", false));
        allBox.setOnCheckedChangeListener((b, checked) ->
                prefs.edit().putBoolean("show_all", checked).apply());
        actions.addView(allBox);
        LinearLayout actionRow = row();
        MaterialButton scan = button(getString(R.string.crypto_btn_scan));
        scan.setOnClickListener(v -> scanSource());
        MaterialButton decrypt = button(getString(R.string.crypto_btn_decrypt));
        decrypt.setOnClickListener(v -> decryptSelected());
        MaterialButton batch = button(getString(R.string.crypto_btn_batch));
        batch.setOnClickListener(v -> decryptAll());
        actionRow.addView(scan);
        actionRow.addView(decrypt);
        actionRow.addView(batch);
        actions.addView(actionRow);
        LinearLayout actionRow2 = row();
        MaterialButton preview = button(getString(R.string.crypto_btn_preview));
        preview.setOnClickListener(v -> previewSelected());
        MaterialButton save = button(getString(R.string.crypto_btn_save));
        save.setOnClickListener(v -> saveLastResult());
        MaterialButton extract = button(getString(R.string.crypto_btn_extract));
        extract.setOnClickListener(v -> extractSelectedArchive());
        actionRow2.addView(preview);
        actionRow2.addView(save);
        actionRow2.addView(extract);
        actions.addView(actionRow2);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        actions.addView(progress);
        statusText = text(getString(R.string.crypto_pick_source_hint));
        statusText.setTextIsSelectable(true);
        actions.addView(statusText);

        MaterialCardView listCard = card(body);
        LinearLayout listBox = column(listCard);
        listBox.addView(title(getString(R.string.crypto_results)));
        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(dp(1));
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1,
                new ArrayList<>());
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < findings.size()) {
                selected = findings.get(position);
                showDetails(selected);
            }
        });
        listBox.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));
        listBox.addView(text(getString(R.string.crypto_tap_result_hint)));

        MaterialCardView keyCard = card(body);
        LinearLayout keys = column(keyCard);
        keys.addView(title(getString(R.string.crypto_keys_section)));
        passwordInput = field(keys, getString(R.string.crypto_pwd_hint), prefs.getString("password", ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput = field(keys, getString(R.string.crypto_key_hint), prefs.getString("key", ""),
                InputType.TYPE_CLASS_TEXT);
        ivInput = field(keys, getString(R.string.crypto_iv_hint), prefs.getString("iv", ""),
                InputType.TYPE_CLASS_TEXT);
        keyStatus = text(getString(R.string.crypto_key_status_hint));
        keys.addView(keyStatus);
        LinearLayout keyRow = row();
        MaterialButton useKey = button(getString(R.string.crypto_btn_use_key));
        useKey.setOnClickListener(v -> decryptSelected());
        MaterialButton clearKey = button(getString(R.string.crypto_btn_clear_key));
        clearKey.setOnClickListener(v -> {
            passwordInput.setText("");
            keyInput.setText("");
            ivInput.setText("");
            keyStatus.setText(R.string.crypto_keys_cleared);
        });
        keyRow.addView(useKey);
        keyRow.addView(clearKey);
        keys.addView(keyRow);

        MaterialCardView detailCard = card(body);
        LinearLayout detailBox = column(detailCard);
        detailBox.addView(title(getString(R.string.crypto_details_section)));
        detailText = text(getString(R.string.crypto_no_selection));
        detailText.setTextIsSelectable(true);
        detailBox.addView(detailText);

        MaterialCardView outputCard = card(body);
        LinearLayout outputBox = column(outputCard);
        outputBox.addView(title(getString(R.string.crypto_output_dir_section)));
        outputInput = field(outputBox, getString(R.string.crypto_output_path_hint), prefs.getString("output_dir",
                new File(getExternalFilesDir(null), "decrypted").getAbsolutePath()),
                InputType.TYPE_CLASS_TEXT);
        outputInput.setOnFocusChangeListener((v, focused) -> {
            if (!focused) prefs.edit()
                    .putString("output_dir", outputInput.getText().toString().trim()).apply();
        });
        outputBox.addView(text(getString(R.string.crypto_output_disclaimer)));
    }

    private MaterialCardView card(LinearLayout parent) {
        MaterialCardView c = new MaterialCardView(this);
        c.setRadius(dp(20));
        c.setCardElevation(dp(1));
        c.setStrokeWidth(dp(1));
        c.setStrokeColor(color(com.google.android.material.R.attr.colorOutline));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        parent.addView(c, lp);
        return c;
    }

    private LinearLayout column(MaterialCardView card) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(box);
        return box;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));
        return r;
    }

    private TextView title(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16f);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setTextColor(color(com.google.android.material.R.attr.colorOnSurface));
        t.setPadding(0, 0, 0, dp(6));
        return t;
    }

    private TextView text(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(13f);
        t.setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant));
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    private MaterialButton button(String text) {
        MaterialButton b = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.create(
                this, text, io.github.abdurazaaqmohammed.ui.common.util.UiButtons.Variant.TONAL);
        io.github.abdurazaaqmohammed.ui.common.util.UiButtons.configureCompactPill(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private EditText field(LinearLayout parent, String hint, String value, int inputType) {
        TextView label = text(hint);
        label.setTextSize(12f);
        parent.addView(label);
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setSingleLine(true);
        e.setInputType(inputType);
        parent.addView(e);
        return e;
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_FILE);
    }

    private void pickDir() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(i, REQ_DIR);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_FILE) {
            try {
                setSource(copyUriToCache(uri), "");
            } catch (Exception e) {
                toast(getString(R.string.crypto_open_file_failed, e.getMessage()));
            }
        } else if (requestCode == REQ_DIR) {
            File dir = treeUriToFile(uri);
            if (dir != null && dir.isDirectory()) {
                setSource(dir, "");
            } else {
                toast(getString(R.string.crypto_folder_path_failed));
            }
        }
    }

    private File copyUriToCache(Uri uri) throws Exception {
        String name = displayName(uri);
        if (name != null) name = new File(name.replace('\\', '/')).getName();
        if (name == null || name.isEmpty() || ".".equals(name) || "..".equals(name)) {
            name = "selected_" + System.currentTimeMillis() + ".bin";
        }
        File dir = new File(getCacheDir(), "crypto_source");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception(getString(R.string.crypto_temp_dir_failed));
        File out = new File(dir, name);
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(out)) {
            if (in == null) throw new Exception(getString(R.string.crypto_source_unreadable));
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
        }
        return out;
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception ignored) {
        }
        return uri.getLastPathSegment();
    }

    private File treeUriToFile(Uri uri) {
        try {
            String docId = DocumentsContract.getTreeDocumentId(uri);
            String[] parts = docId.split(":", 2);
            if (parts.length == 2) {
                if ("primary".equalsIgnoreCase(parts[0])) {
                    return new File(Environment.getExternalStorageDirectory(), parts[1]);
                }
                return new File("/storage/" + parts[0], parts[1]);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void pickInstalledApp() {
        final List<ApplicationInfo> usable = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        final AtomicBoolean cancelled = new AtomicBoolean(false);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        ProgressBar spinner = new ProgressBar(dialogContext);
        int pad = dp(16);
        spinner.setPadding(0, pad, 0, pad);
        container.addView(spinner);

        ListView appListView = new ListView(dialogContext);
        appListView.setVisibility(View.GONE);
        ArrayAdapter<String> appAdapter = new ArrayAdapter<>(
                dialogContext, android.R.layout.simple_list_item_1, labels);
        appListView.setAdapter(appAdapter);
        container.addView(appListView);

        AlertDialog dialog = builder
                .setTitle(R.string.crypto_pick_app_title)
                .setView(container)
                .setNegativeButton(R.string.cancel, (d, w) -> cancelled.set(true))
                .create();
        dialog.setOnCancelListener(d -> cancelled.set(true));
        dialog.setOnDismissListener(d -> cancelled.set(true));
        appListView.setOnItemClickListener((parent, view, which, id) -> {
            if (which >= 0 && which < usable.size()) {
                ApplicationInfo info = usable.get(which);
                setSource(new File(info.sourceDir), info.packageName);
            }
            dialog.dismiss();
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);

        final android.content.Context appCtx = getApplicationContext();
        AppExecutors.io().execute(() -> {
            if (cancelled.get()) return;
            PackageManager pm = appCtx.getPackageManager();
            List<ApplicationInfo> apps = PackageMetaCache.getInstalledApplications(appCtx);
            List<ApplicationInfo> freshUsable = new ArrayList<>();
            for (ApplicationInfo info : apps) {
                if (cancelled.get()) return;
                if (info.sourceDir != null && new File(info.sourceDir).isFile()) {
                    PackageMetaCache.getOrLoadLabel(pm, info);
                    freshUsable.add(info);
                }
            }
            if (cancelled.get()) return;
            Collections.sort(freshUsable, (a, b) -> PackageMetaCache.getOrLoadLabel(pm, a)
                    .compareToIgnoreCase(PackageMetaCache.getOrLoadLabel(pm, b)));
            List<String> freshLabels = new ArrayList<>(freshUsable.size());
            for (ApplicationInfo info : freshUsable) {
                if (cancelled.get()) return;
                freshLabels.add(PackageMetaCache.getOrLoadLabel(pm, info) + "\n" + info.packageName);
            }
            AppExecutors.runOnUiIfAlive(FileCryptoActivity.this, () -> {
                if (cancelled.get() || !dialog.isShowing()) return;
                spinner.setVisibility(View.GONE);
                appListView.setVisibility(View.VISIBLE);
                usable.clear();
                usable.addAll(freshUsable);
                labels.clear();
                labels.addAll(freshLabels);
                appAdapter.notifyDataSetChanged();
            });
        });
    }

    private void setSource(File file, String label) {
        source = file;
        sourceLabel = label != null ? label : "";
        selected = null;
        lastResult = null;
        findings.clear();
        adapter.clear();
        adapter.notifyDataSetChanged();
        detailText.setText(getString(R.string.crypto_no_selection));
        sourceInfo.setText(getString(R.string.crypto_source) + ": " + file.getName() + "\n" + file.getAbsolutePath()
                + (label == null || label.isEmpty() ? "" : "\n" + label));
        statusText.setText(R.string.crypto_ready_scan);
        scanSource();
    }

    private void scanSource() {
        if (source == null || !source.exists()) {
            toast(getString(R.string.crypto_select_source_first));
            return;
        }
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        statusText.setText(R.string.crypto_scanning);
        File target = source;
        boolean includeAll = allBox.isChecked();
        AppExecutors.io().execute(() -> {
            List<CryptoFinding> result = port().scan(target, includeAll,
                    (message, done, total) -> AppExecutors.runOnUiIfAlive(this,
                            () -> statusText.setText(message)));
            AppExecutors.runOnUiIfAlive(this, () -> {
                progress.setVisibility(View.GONE);
                findings.clear();
                findings.addAll(result);
                adapter.clear();
                for (CryptoFinding f : findings) {
                    adapter.add(f.shortLabel() + "\n" + port().formatSize(f.size())
                            + "  ·  " + f.path());
                }
                adapter.notifyDataSetChanged();
                statusText.setText(getString(R.string.crypto_scan_found, findings.size()));
                if (!findings.isEmpty()) {
                    selected = findings.get(0);
                    showDetails(selected);
                } else {
                    selected = null;
                    detailText.setText(R.string.crypto_scan_empty);
                }
            });
        });
    }

    private void showDetails(CryptoFinding f) {
        if (f == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.crypto_field_name)).append(": ").append(f.name()).append('\n');
        sb.append(getString(R.string.crypto_field_path)).append(": ").append(f.path()).append('\n');
        if (!f.container().isEmpty()) sb.append(getString(R.string.crypto_field_container)).append(": ").append(f.container()).append('\n');
        sb.append(getString(R.string.crypto_field_size)).append(": ").append(port().formatSize(f.size())).append('\n');
        sb.append(getString(R.string.crypto_field_type)).append(": ").append(f.type()).append('\n');
        sb.append(getString(R.string.crypto_field_classification)).append(": ").append(kindLabel(f.kind())).append('\n');
        sb.append(getString(R.string.crypto_field_status)).append(": ").append(f.status()).append('\n');
        if (!f.encoding().isEmpty()) sb.append(getString(R.string.crypto_field_encoding)).append(": ").append(f.encoding()).append('\n');
        if (!f.cipher().isEmpty()) sb.append(getString(R.string.crypto_field_cipher)).append(": ").append(f.cipher()).append('\n');
        sb.append(getString(R.string.crypto_field_entropy)).append(": ").append(String.format(java.util.Locale.US, "%.2f", f.entropy()))
                .append("/8.0  ·  ").append(getString(R.string.crypto_field_confidence)).append(": ").append(f.confidence()).append("%\n");
        if (!f.detail().isEmpty()) sb.append('\n').append(f.detail());
        if (f.needsKey() || f.encrypted()) {
            sb.append("\n\n").append(getString(R.string.crypto_details_key_note));
        }
        detailText.setText(sb.toString());
        keyStatus.setText(f.zipEncrypted() ? R.string.crypto_status_zip_encrypted
                : f.needsKey() ? R.string.crypto_status_needs_key
                : R.string.crypto_status_ready_decode);
    }

    private String kindLabel(String kind) {
        if ("TEXT".equals(kind)) return getString(R.string.crypto_kind_text);
        if ("ENCODING".equals(kind)) return getString(R.string.crypto_kind_encoding);
        if ("COMPRESSION".equals(kind)) return getString(R.string.crypto_kind_compression);
        if ("ENCRYPTION".equals(kind)) return getString(R.string.crypto_kind_encryption);
        if ("ARCHIVE".equals(kind)) return getString(R.string.crypto_kind_archive);
        if ("BINARY".equals(kind)) return getString(R.string.crypto_kind_binary);
        return getString(R.string.crypto_kind_unknown);
    }

    private void previewSelected() {
        if (selected == null) {
            toast(getString(R.string.crypto_select_first));
            return;
        }
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        CryptoFinding f = selected;
        AppExecutors.io().execute(() -> {
            try {
                byte[] data = readFinding(f);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progress.setVisibility(View.GONE);
                    showPreview(getString(R.string.crypto_preview_before, f.name()), data);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progress.setVisibility(View.GONE);
                    toast(getString(R.string.crypto_read_failed, e.getMessage()));
                });
            }
        });
    }

    private byte[] readFinding(CryptoFinding f) throws Exception {
        return port().readFindingData(f);
    }

    private void decryptSelected() {
        if (selected == null) {
            toast(getString(R.string.crypto_select_first));
            return;
        }
        CryptoFinding f = selected;
        String password = passwordInput.getText().toString();
        String key = keyInput.getText().toString();
        String iv = ivInput.getText().toString();
        prefs.edit().putString("password", password).putString("key", key)
                .putString("iv", iv).apply();
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        statusText.setText(getString(R.string.crypto_decoding_item, f.name()));
        AppExecutors.io().execute(() -> {
            try {
                byte[] data = f.zipEncrypted() ? null : readFinding(f);
                CryptoResult r = port().decrypt(f, data, password, key, iv);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progress.setVisibility(View.GONE);
                    if (r.success()) {
                        lastResult = r;
                        statusText.setText(getString(r.uncertain()
                                ? R.string.crypto_method_applied_heuristic
                                : R.string.crypto_method_applied, r.method()));
                        showPreview(getString(R.string.crypto_preview_after, f.name()), r.data());
                    } else {
                        statusText.setText(r.needsKey() ? R.string.crypto_decode_requires_key
                                : R.string.crypto_decode_no_valid);
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.crypto_decode_result_title)
                                .setMessage(getString(R.string.crypto_decode_failed_note, r.message()))
                                .setPositiveButton(android.R.string.ok, null)));
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progress.setVisibility(View.GONE);
                    statusText.setText(getString(R.string.crypto_decode_failed, e.getMessage()));
                });
            }
        });
    }

    private void decryptAll() {
        if (findings.isEmpty()) {
            toast(getString(R.string.crypto_no_results_scan));
            return;
        }
        String password = passwordInput.getText().toString();
        String key = keyInput.getText().toString();
        String iv = ivInput.getText().toString();
        File outDir = new File(outputInput.getText().toString().trim());
        if (!outDir.exists() && !outDir.mkdirs()) {
            toast(getString(R.string.crypto_output_dir_failed));
            return;
        }
        List<CryptoFinding> targets = new ArrayList<>(findings);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(false);
        progress.setMax(targets.size());
        progress.setProgress(0);
        AppExecutors.io().execute(() -> {
            int ok = 0;
            int failed = 0;
            int needKey = 0;
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < targets.size(); i++) {
                CryptoFinding f = targets.get(i);
                try {
                    byte[] data = f.zipEncrypted() ? null : readFinding(f);
                    CryptoResult r = port().decrypt(f, data, password, key, iv);
                    if (r.success() && r.data() != null) {
                        File saved = writeResult(f, r, outDir);
                        if (saved != null) {
                            ok++;
                            lines.add("✔ " + f.name() + " → " + r.method() + " → " + saved.getName());
                        } else {
                            failed++;
                            lines.add("✘ " + f.name() + " -> " + getString(R.string.crypto_failed_to_save_short));
                        }
                    } else {
                        failed++;
                        if (r.needsKey()) needKey++;
                        lines.add("✘ " + f.name() + " → " + r.message());
                    }
                } catch (Exception e) {
                    failed++;
                    lines.add("✘ " + f.name() + " → " + e.getMessage());
                }
                final int done = i + 1;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progress.setProgress(done);
                    statusText.setText(getString(R.string.crypto_batch_progress, done, targets.size()));
                });
            }
            final int fOk = ok;
            final int fFail = failed;
            final int fKey = needKey;
            AppExecutors.runOnUiIfAlive(this, () -> {
                progress.setVisibility(View.GONE);
                statusText.setText(getString(R.string.crypto_batch_summary,
                        fOk, fFail, fKey, outDir.getAbsolutePath()));
                StringBuilder sb = new StringBuilder();
                for (String line : lines) sb.append(line).append('\n');
                applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.crypto_batch_results_title)
                        .setMessage(sb.length() == 0 ? getString(R.string.crypto_no_results) : sb.toString())
                        .setPositiveButton(android.R.string.ok, null)));
            });
        });
    }

    private File writeResult(CryptoFinding f, CryptoResult r, File outDir) {
        File out = port().writeDecryptedResult(f, r, outDir);
        if (out != null) lastOutput = out;
        return out;
    }

    private void showPreview(String title, byte[] data) {
        if (data == null) {
            toast(getString(R.string.crypto_no_preview_data));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (bmp != null) {
            ImageView image = new ImageView(dialogContext);
            image.setAdjustViewBounds(true);
            image.setImageBitmap(bmp);
            box.addView(image, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(280)));
        }
        TextView info = new TextView(dialogContext);
        info.setText(getString(R.string.crypto_preview_meta,
                port().detectType(data, ""),
                port().formatSize(data.length),
                port().sha256(data)));
        info.setTextSize(13f);
        info.setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant));
        info.setPadding(0, dp(3), 0, dp(3));
        AppFont.applyTo(info);
        info.setTextIsSelectable(true);
        box.addView(info);
        TextView body = new TextView(dialogContext);
        body.setText(port().previewText(data, 20000));
        body.setTextSize(13f);
        body.setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant));
        body.setPadding(0, dp(3), 0, dp(3));
        body.setTextIsSelectable(true);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        body.setTextSize(11f);
        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(body);
        box.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));
        AlertDialog dialog = builder
                .setTitle(title)
                .setView(box)
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.crypto_copy_text, (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("crypto-preview",
                            port().previewText(data, 20000)));
                    toast(getString(R.string.crypto_content_copied));
                })
                .create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private void saveLastResult() {
        if (lastResult == null || lastResult.data() == null) {
            toast(getString(R.string.crypto_no_result_to_save));
            return;
        }
        File dir = new File(outputInput.getText().toString().trim());
        if (!dir.exists() && !dir.mkdirs()) {
            toast(getString(R.string.crypto_output_dir_failed));
            return;
        }
        File saved = writeResult(selected, lastResult, dir);
        if (saved == null) {
            toast(getString(R.string.crypto_save_fail_generic));
            return;
        }
        statusText.setText(getString(R.string.crypto_save_success, saved.getAbsolutePath()));
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", saved);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("application/octet-stream");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, getString(R.string.share)));
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
        }
    }

    private void extractSelectedArchive() {
        if (selected == null) {
            toast(getString(R.string.crypto_select_first));
            return;
        }
        File archive = selected.archivePath() != null && !selected.archivePath().isEmpty()
                ? new File(selected.archivePath()) : new File(selected.path());
        if (!archive.isFile() || !port().isZip(archive)) {
            toast(getString(R.string.crypto_not_archive));
            return;
        }
        File outDir = new File(outputInput.getText().toString().trim(),
                port().baseName(archive.getName()) + "_extracted");
        if (!outDir.exists() && !outDir.mkdirs()) {
            toast(getString(R.string.crypto_extract_dir_failed));
            return;
        }
        String password = passwordInput.getText().toString();
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        AppExecutors.io().execute(() -> {
            CryptoExtractResult result = port().extractArchive(archive, outDir, password, null);
            int extracted = result.extractedCount();
            String err = result.errorMessage() == null ? "" : result.errorMessage();
            AppExecutors.runOnUiIfAlive(this, () -> {
                progress.setVisibility(View.GONE);
                String successMsg = getString(R.string.crypto_extract_success, extracted, outDir.getAbsolutePath());
                statusText.setText(err.isEmpty() ? successMsg : getString(R.string.crypto_extract_failed, err));
                applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.crypto_extract_title)
                        .setMessage(err.isEmpty() ? successMsg : err)
                        .setPositiveButton(android.R.string.ok, null)));
            });
        });
    }

    private void askAi() {
        if (selected == null) {
            toast(getString(R.string.crypto_select_first));
            return;
        }
        StringBuilder prompt = new StringBuilder();
        prompt.append(getString(R.string.crypto_analysis_header)).append("\n\n");
        prompt.append(getString(R.string.crypto_field_name)).append(": ").append(selected.name()).append('\n');
        prompt.append(getString(R.string.crypto_field_path)).append(": ").append(selected.path()).append('\n');
        prompt.append(getString(R.string.crypto_field_type)).append(": ").append(selected.type()).append('\n');
        prompt.append(getString(R.string.crypto_field_status)).append(": ").append(selected.status()).append('\n');
        if (!selected.encoding().isEmpty()) prompt.append(getString(R.string.crypto_field_encoding)).append(": ").append(selected.encoding()).append('\n');
        if (!selected.cipher().isEmpty()) prompt.append(getString(R.string.crypto_field_cipher)).append(": ").append(selected.cipher()).append('\n');
        prompt.append(getString(R.string.crypto_field_entropy)).append(": ").append(String.format(java.util.Locale.US, "%.2f", selected.entropy())).append('\n');
        if (!selected.detail().isEmpty()) prompt.append(getString(R.string.crypto_field_detail)).append(": ").append(selected.detail()).append('\n');

        final String reportText = prompt.toString();
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("crypto-analysis", reportText));
        toast(getString(R.string.crypto_analysis_copied));

        AlertDialog reportDialog = BaseDialog.builder(this)
                .setTitle(R.string.crypto_analysis_dialog_title)
                .setMessage(reportText)
                .setPositiveButton(android.R.string.copy, (d, w) -> {
                    cm.setPrimaryClip(ClipData.newPlainText("crypto-analysis", reportText));
                    toast(getString(R.string.crypto_analysis_copied));
                })
                .setNegativeButton(android.R.string.ok, null)
                .create();
        reportDialog.show();
        DialogUtil.keepButtonsHorizontal(reportDialog);
        applyDialogChrome(reportDialog);
    }

    private void copyReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("File Decryption & Cryptographic Analysis Report\n");
        if (source != null) sb.append("Source: ").append(source.getAbsolutePath()).append('\n');
        sb.append("Total findings: ").append(findings.size()).append("\n\n");
        for (CryptoFinding f : findings) {
            sb.append(f.shortLabel()).append('\n');
            sb.append("  ").append(f.path()).append('\n');
            if (!f.cipher().isEmpty()) sb.append("  Cipher: ").append(f.cipher()).append('\n');
            if (!f.encoding().isEmpty()) sb.append("  Encoding: ").append(f.encoding()).append('\n');
            sb.append("  Entropy: ").append(String.format(java.util.Locale.US, "%.2f", f.entropy()))
                    .append(" · Confidence: ").append(f.confidence()).append("%\n");
            if (!f.detail().isEmpty()) sb.append("  ").append(f.detail().replace("\n", "\n  ")).append('\n');
            sb.append('\n');
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("crypto-report", sb.toString()));
        toast(getString(R.string.crypto_report_copied));
    }

    // This programmatic layout has no bottom bar, so feedback is unanchored.
    private void toast(String text) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, text, null);
    }
}
