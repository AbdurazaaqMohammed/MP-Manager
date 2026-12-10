package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.jasm.ClassFileInfo;
import io.github.abdurazaaqmohammed.feature.jasm.ClassFileParser;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Read-only viewer for a single JVM {@code .class} file: package and access
 * information plus the field and method tables, rendered as plain text. This
 * is the browsing half of Jasm; the ASM-backed editor will open from the same
 * entry point.
 */
public class ClassFileViewerActivity extends BaseActivity {

    public static final String EXTRA_PATH = "class_file_path";
    public static final String EXTRA_LABEL = "class_file_label";

    private TextView content;
    private String displayText = "";
    private String filePath;
    private String fileLabel;

    public static Intent intent(Context context, File file, @Nullable String label) {
        Intent intent = new Intent(context, ClassFileViewerActivity.class);
        intent.putExtra(EXTRA_PATH, file == null ? null : file.getAbsolutePath());
        intent.putExtra(EXTRA_LABEL, label);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Toolbar toolbar = new Toolbar(this);
        toolbar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpPx(56)));
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_class_viewer);
        toolbar.setOnMenuItemClickListener(this::onToolbarAction);
        root.addView(toolbar);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setFillViewport(true);

        content = new TextView(this);
        content.setLayoutParams(new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.setPadding(dpPx(16), dpPx(12), dpPx(16), dpPx(24));
        content.setTextIsSelectable(true);
        content.setTypeface(Typeface.MONOSPACE);
        content.setTextSize(12);
        scroll.addView(content);
        root.addView(scroll);
        setContentView(root);

        String path = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PATH);
        String label = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_LABEL);
        if (label == null || label.isEmpty()) {
            label = path == null ? getString(R.string.class_viewer) : new File(path).getName();
        }
        filePath = path;
        fileLabel = label;
        toolbar.setTitle(label);
        content.setText(R.string.class_file_loading);
        parseAsync(path);
    }

    private boolean onToolbarAction(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_bytecode_class) {
            if (filePath != null) {
                startActivity(BytecodeViewerActivity.intent(
                        this, new File(filePath), fileLabel));
            }
            return true;
        }
        if (id == R.id.action_copy_class) {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(
                        getString(R.string.class_viewer), displayText));
            }
            return true;
        }
        if (id == R.id.action_share_class) {
            Intent share = new Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, displayText);
            startActivity(Intent.createChooser(share, getString(R.string.class_viewer)));
            return true;
        }
        return false;
    }

    private void parseAsync(@Nullable String path) {
        if (path == null) {
            content.setText(getString(R.string.class_file_unreadable,
                    getString(R.string.cannot_open_item)));
            return;
        }
        AppExecutors.io().execute(() -> {
            String text;
            try {
                ClassFileInfo info = ClassFileParser.parse(new File(path));
                text = info.toDisplayText();
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                text = getString(R.string.class_file_unreadable, message);
            }
            String finalText = text;
            AppExecutors.runOnUiIfAlive(this, () -> {
                displayText = finalText;
                content.setText(finalText);
            });
        });
    }
}
