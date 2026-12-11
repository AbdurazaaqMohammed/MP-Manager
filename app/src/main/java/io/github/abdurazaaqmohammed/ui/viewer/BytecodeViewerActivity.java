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
import io.github.abdurazaaqmohammed.feature.jasm.BytecodeDisassembler;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Read-only javap-style bytecode listing for one JVM {@code .class} file.
 * Opened from the class viewer's toolbar. ASM decodes the {@code Code}
 * attributes; output is capped and never written back to disk.
 */
public class BytecodeViewerActivity extends BaseActivity {

    public static final String EXTRA_PATH = "bytecode_file_path";
    public static final String EXTRA_LABEL = "bytecode_file_label";

    private TextView content;
    private String displayText = "";

    public static Intent intent(Context context, File file, @Nullable String label) {
        Intent intent = new Intent(context, BytecodeViewerActivity.class);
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
        toolbar.inflateMenu(R.menu.menu_bytecode_viewer);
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
            label = path == null ? getString(R.string.bytecode_viewer) : new File(path).getName();
        }
        toolbar.setTitle(getString(R.string.bytecode_title, label));
        content.setText(R.string.bytecode_loading);
        disassembleAsync(path);
    }

    private boolean onToolbarAction(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_copy_bytecode) {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(
                        getString(R.string.bytecode_viewer), displayText));
            }
            return true;
        }
        if (id == R.id.action_share_bytecode) {
            Intent share = new Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, displayText);
            startActivity(Intent.createChooser(share, getString(R.string.bytecode_viewer)));
            return true;
        }
        return false;
    }

    private void disassembleAsync(@Nullable String path) {
        if (path == null) {
            content.setText(getString(R.string.bytecode_unreadable,
                    getString(R.string.cannot_open_item)));
            return;
        }
        AppExecutors.io().execute(() -> {
            String text;
            try {
                text = BytecodeDisassembler.disassemble(new File(path));
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                text = getString(R.string.bytecode_unreadable, message);
            }
            String finalText = text;
            AppExecutors.runOnUiIfAlive(this, () -> {
                displayText = finalText;
                content.setText(finalText);
            });
        });
    }
}
