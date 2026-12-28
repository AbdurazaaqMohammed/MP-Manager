package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Read-only viewer for a single JVM {@code .class} file: package and access
 * information plus the field and method tables, rendered as plain text. This
 * is the browsing half of Jasm; the method and annotation editors open from
 * the same toolbar.
 *
 * <p>When the file was staged out of an archive, the viewer keeps the archive
 * path and entry name, starts the editors for result, and on finish returns
 * the staged file to the opener so it can offer to replace the entry. A plain
 * file (no archive context) is saved in place and returns no write-back
 * request.</p>
 */
public class ClassFileViewerActivity extends BaseActivity {

    public static final String EXTRA_PATH = "class_file_path";
    public static final String EXTRA_LABEL = "class_file_label";
    /** Archive that owns the staged entry, empty for a plain file open. */
    public static final String EXTRA_ZIP_FILE = "zipFilePath";
    /** Entry name inside {@link #EXTRA_ZIP_FILE}. */
    public static final String EXTRA_ZIP_ENTRY = "zipEntryPath";

    private static final int REQUEST_EDIT_METHOD = 401;
    private static final int REQUEST_EDIT_ANNOTATIONS = 402;
    private static final int REQUEST_EDIT_ACCESS = 403;
    private static final String STATE_MODIFIED = "class_viewer_modified";

    /** Bounds selectable layout; clipboard has a smaller independent IPC cap. */
    static final int MAX_DISPLAY_CHARS = 512_000;

    private TextView content;
    private String displayText = "";
    private String filePath;
    private String fileLabel;
    private BytecodeInspectPort.ArchiveSession session;
    private long loadedModified = -1L;
    private long loadedLength = -1L;

    public static Intent intent(Context context, File file, @Nullable String label) {
        return intent(context, file, label, null, null);
    }

    /** Viewer intent that remembers the archive a staged entry came from. */
    public static Intent intent(Context context, File file, @Nullable String label,
                                @Nullable File archive, @Nullable String entryPath) {
        Intent intent = new Intent(context, ClassFileViewerActivity.class);
        intent.putExtra(EXTRA_PATH, file == null ? null : file.getAbsolutePath());
        intent.putExtra(EXTRA_LABEL, label);
        if (archive != null) intent.putExtra(EXTRA_ZIP_FILE, archive.getAbsolutePath());
        if (entryPath != null) intent.putExtra(EXTRA_ZIP_ENTRY, entryPath);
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
        toolbar.inflateMenu(R.menu.menu_class_viewer);
        toolbar.setOnMenuItemClickListener(this::onToolbarAction);

        content = findViewById(R.id.classFileContent);

        Intent intent = getIntent();
        String path = intent == null ? null : intent.getStringExtra(EXTRA_PATH);
        String label = intent == null ? null : intent.getStringExtra(EXTRA_LABEL);
        if (label == null || label.isEmpty()) {
            label = path == null ? getString(R.string.class_viewer) : new File(path).getName();
        }
        session = ServiceLocator.get().viewerReBytecodePort().openArchiveSession(
                intent == null ? null : intent.getStringExtra(EXTRA_ZIP_FILE),
                intent == null ? null : intent.getStringExtra(EXTRA_ZIP_ENTRY));
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_MODIFIED, false)) {
            session.markModified();
        }
        filePath = path;
        fileLabel = label;
        toolbar.setTitle(label);
        content.setText(R.string.class_file_loading);
        parseAsync(path);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (filePath != null && loadedModified >= 0) {
            File target = new File(filePath);
            if (target.isFile() && (target.lastModified() != loadedModified || target.length() != loadedLength)) {
                loadedModified = -1L;
                parseAsync(filePath);
            }
        }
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
        if (id == R.id.action_edit_class) {
            if (filePath == null) return false;
            Intent edit = ClassMethodEditActivity.intent(this, new File(filePath), fileLabel);
            attachArchiveContext(edit);
            startActivityForResult(edit, REQUEST_EDIT_METHOD);
            return true;
        }
        if (id == R.id.action_edit_flags_class) {
            if (filePath == null) return false;
            Intent edit = ClassAccessEditActivity.intent(this, new File(filePath), fileLabel);
            attachArchiveContext(edit);
            startActivityForResult(edit, REQUEST_EDIT_ACCESS);
            return true;
        }
        if (id == R.id.action_edit_annotations_class) {
            if (filePath == null) return false;
            Intent edit = ClassAnnotationEditActivity.intent(this, new File(filePath), fileLabel);
            attachArchiveContext(edit);
            startActivityForResult(edit, REQUEST_EDIT_ANNOTATIONS);
            return true;
        }
        if (id == R.id.action_copy_class) {
            ClassTextActions.copy(this, getString(R.string.class_viewer), displayText);
            return true;
        }
        if (id == R.id.action_share_class) {
            ClassTextActions.share(this, getString(R.string.class_viewer), displayText);
            return true;
        }
        return false;
    }

    /** Editors save the staged copy; the viewer forwards the archive halves. */
    private void attachArchiveContext(Intent intent) {
        if (session == null || !session.hasArchive()) return;
        intent.putExtra(EXTRA_ZIP_FILE, session.zipPath());
        intent.putExtra(EXTRA_ZIP_ENTRY, session.entryPath());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_EDIT_METHOD && requestCode != REQUEST_EDIT_ANNOTATIONS
                && requestCode != REQUEST_EDIT_ACCESS) {
            return;
        }
        if (resultCode == RESULT_OK && data != null) {
            session.markModified();
            loadedModified = -1L;
            parseAsync(filePath);
        }
    }

    @Override
    public void finish() {
        if (!isFinishing() && session != null && session.shouldReturnWriteBack()) {
            Intent result = new Intent();
            if (filePath != null) result.setData(Uri.fromFile(new File(filePath)));
            result.putExtra(EXTRA_ZIP_FILE, session.zipPath());
            result.putExtra(EXTRA_ZIP_ENTRY, session.entryPath());
            setResult(RESULT_OK, result);
        }
        super.finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_MODIFIED, session != null && session.isModified());
    }

    /** True when finishing would hand the staged file back to the archive. */
    boolean isArchiveWriteBackPending() {
        return session != null && session.shouldReturnWriteBack();
    }

    /** Bounds the single selectable TextView and clipboard/share payloads. */
    String capForDisplay(String text) {
        if (text == null || text.length() <= MAX_DISPLAY_CHARS) return text == null ? "" : text;
        return text.substring(0, MAX_DISPLAY_CHARS) + "\n"
                + getString(R.string.class_file_text_truncated);
    }

    private void parseAsync(@Nullable String path) {
        if (path == null) {
            content.setText(getString(R.string.class_file_unreadable,
                    getString(R.string.cannot_open_item)));
            return;
        }
        File target = new File(path);
        AppExecutors.io().execute(() -> {
            long mod = target.lastModified();
            long len = target.length();
            String text;
            try {
                BytecodeInspectPort.ClassSummary info =
                        ServiceLocator.get().viewerReBytecodePort().parseClass(target);
                text = info.toDisplayText();
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                text = getString(R.string.class_file_unreadable, message);
            }
            String finalText = text;
            AppExecutors.runOnUiIfAlive(this, () -> {
                loadedModified = mod;
                loadedLength = len;
                displayText = capForDisplay(finalText);
                content.setText(displayText);
            });
        });
    }
}
