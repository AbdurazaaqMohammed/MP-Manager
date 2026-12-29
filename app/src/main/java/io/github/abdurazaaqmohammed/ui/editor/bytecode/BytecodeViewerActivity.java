package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.annotation.Nullable;
import com.google.android.material.appbar.MaterialToolbar;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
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

        setContentView(R.layout.activity_class_file_viewer);
        MaterialToolbar toolbar = findViewById(R.id.classFileToolbar);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_bytecode_viewer);
        toolbar.setOnMenuItemClickListener(this::onToolbarAction);
        content = findViewById(R.id.classFileContent);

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
            ClassTextActions.copy(this, getString(R.string.bytecode_viewer), displayText);
            return true;
        }
        if (id == R.id.action_share_bytecode) {
            ClassTextActions.share(this, getString(R.string.bytecode_viewer), displayText);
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
                text = ServiceLocator.get().viewerReBytecodePort().disassembleBytecode(new File(path));
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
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
