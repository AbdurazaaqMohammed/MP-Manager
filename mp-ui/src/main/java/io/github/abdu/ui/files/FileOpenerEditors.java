package io.github.abdu.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.nativelib.ElfParser;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.plugins.ipc.HookRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdu.re.api.ReContract;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.re.api.ReHost;
import io.github.abdu.domain.files.PreviewOptionsRules;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.editor.hex.HexEditorActivity;
import io.github.abdu.ui.editor.text.PagedTextEditorActivity;
import io.github.abdu.ui.editor.text.TextEditorActivity;
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.ArrayAdapter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Editor and ELF/native launch flows extracted from FileOpener: text and hex editors, ELF dialogs, plugin hooks. */
public final class FileOpenerEditors {
    private FileOpenerEditors() {}

    /** ELF {@code e_machine} half-word of {@code file}, or -1 when not a parseable ELF. */
    public static int elfMachineOf(File file) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             ElfParser elf = new ElfParser(raf)) {
            return elf.machine;
        } catch (Exception ignored) {
            return -1;
        }
    }

    private static int detectElfMachine(File file) {
        return elfMachineOf(file);
    }

    static boolean isValidElfFile(FileOpener opener, File file) {
        return detectElfMachine(file) >= 0;
    }

    public static void openElfFileDefault(FileOpener opener, File file, String fileName, File originalFile) {
        if (!isValidElfFile(opener, file)) {
            openHexEditorWithOriginal(opener, file, originalFile);
            return;
        }
        CharSequence[] tools = {
                opener.host.hostContext().getString(R.string.so_editor_open),
                "Native",
                opener.host.hostContext().getString(R.string.hex_editor)
        };
        var dialog = opener.dialogUtil.getDialogBuilder()
                .setTitle(fileName != null && !fileName.isEmpty()
                        ? opener.host.hostContext().getString(R.string.elf_file_title, fileName)
                        : "Open SO File")
                .setItems(tools, (d, which) -> {
                    switch (which) {
                        case 0:
                            openSoEditor(opener, file, originalFile, null, null);
                            break;
                        case 1:
                            openNativeRe(opener, file, originalFile);
                            break;
                        case 2:
                            openHexEditorWithOriginal(opener, file, originalFile);
                            break;
                        default:
                            break;
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        opener.dialogUtil.styleAlertDialog(dialog);
        dialog.show();
    }

    /** Upper bound of dialog.elf.extra options appended to the dialog. */
    private static final int MAX_ELF_HOOK_OPTIONS = 16;

    private static void appendBuiltinElfOptions(FileOpener opener, List<String> labels, List<Runnable> actions,
                                                File file, String fileName, File originalFile,
                                                File zipFile, String zipEntryPath) {
        labels.add(opener.host.hostContext().getString(R.string.hex_editor));
        actions.add(() -> {
            if (zipFile != null) openHexEditorRootAware(opener, file, zipFile, zipEntryPath);
            else openHexEditorWithOriginal(opener, file, originalFile);
        });
        labels.add(opener.host.hostContext().getString(R.string.text_editor));
        actions.add(() -> {
            if (zipFile != null) openTextEditor(opener, file, zipFile, zipEntryPath);
            else openTextEditorWithOriginal(opener, file, originalFile);
        });
        labels.add(opener.host.hostContext().getString(R.string.open_with));
        actions.add(() -> opener.showOpenWithDialog(file, fileName, zipFile, zipEntryPath, originalFile));
    }

    static void showElfOptionsDialog(FileOpener opener, File file, String fileName, File originalFile) {
        showElfOptionsDialog(opener, file, fileName, originalFile, null, null);
    }

    static void showElfOptionsDialog(FileOpener opener, File file, String fileName, File originalFile,
                                             File zipFile, String zipEntryPath) {
        final List<String> optionsList = new ArrayList<>();
        final List<Runnable> optionActions = new ArrayList<>();
        appendBuiltinElfOptions(opener, optionsList, optionActions, file, fileName, originalFile,
                zipFile, zipEntryPath);

        ArrayAdapter<String> listAdapter = new ArrayAdapter<>(
                opener.host.hostContext(), android.R.layout.simple_list_item_1, optionsList);

        var dialog = opener.dialogUtil.getDialogBuilder()
                .setTitle(opener.host.hostContext().getString(R.string.elf_file_title, fileName))
                .setAdapter(listAdapter, (d, which) -> {
                    if (PreviewOptionsRules.defaultInstance.isValidOptionIndex(which, optionActions.size())) {
                        optionActions.get(which).run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        opener.dialogUtil.styleAlertDialog(dialog);

        final Context appCtx = opener.host.hostContext().getApplicationContext();
        AppExecutors.io().execute(() -> {
            int machine = detectElfMachine(file);
            boolean elf = machine >= 0;
            List<ExternalActions.Entry> freshHooks = new ArrayList<>();
            try {
                Set<String> seenHookIds = new HashSet<>();
                for (ExternalActions.Entry e : HookRegistry.visibleEntries(appCtx,
                        PluginContracts.HOOK_ELF_DIALOG_EXTRA)) {
                    if (e == null || e.id == null || e.plugin == null) continue;
                    if (!seenHookIds.add(e.id)) continue;
                    if (freshHooks.size() >= MAX_ELF_HOOK_OPTIONS) break;
                    freshHooks.add(e);
                }
            } catch (Exception ignored) {
            }
            AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> {
                if (!dialog.isShowing()) return;
                optionsList.clear();
                optionActions.clear();
                if (elf) {
                    optionsList.add("Native Reverse Engineering");
                    optionActions.add(() -> openNativeRe(opener, file, originalFile, zipFile, zipEntryPath));
                    optionsList.add(opener.host.hostContext().getString(R.string.so_editor_open));
                    optionActions.add(() -> openSoEditor(opener, file, originalFile, zipFile, zipEntryPath));
                }
                appendBuiltinElfOptions(opener, optionsList, optionActions, file, fileName, originalFile,
                        zipFile, zipEntryPath);
                for (ExternalActions.Entry e : freshHooks) {
                    optionsList.add(e.title == null || e.title.isEmpty() ? e.id : e.title);
                    optionActions.add(() -> runElfHookAction(opener, e, file));
                }
                listAdapter.notifyDataSetChanged();
            });
        });
    }

    /**
     * Runs one dialog.elf.extra hook entry against the ELF. The file is
     * resolved to a host-readable source, then shared strictly as a read-only
     * content URI through the shared file-action runner (same code path as
     * the file menu). When the source sits outside the FileProvider roots, a
     * sanitized private cache copy is staged instead and deleted on the
     * result, cancel included. Grants are intent-flag-only (one-shot,
     * Android-managed); no raw path and no persistent grant crosses over.
     */
    private static void runElfHookAction(FileOpener opener, ExternalActions.Entry entry, File file) {
        if (entry == null || entry.plugin == null || file == null) return;
        opener.withReadableCopy(file, readable -> {
            File fallbackCopy = null;
            boolean handedOff = false;
            try {
                if (readable == null || !readable.isFile()) {
                    opener.feedback(R.string.cannot_open_item);
                    return;
                }
                List<File> files = new ArrayList<>();
                files.add(readable);
                List<Uri> uris = ExternalActions.stageUris(opener.host.hostContext(), files);
                if (uris == null || uris.size() != 1) {
                    fallbackCopy = stagePrivateReadableCopy(opener, readable);
                    if (fallbackCopy == null || opener.fileProviderUri(fallbackCopy) == null) {
                        if (fallbackCopy != null) {
                            try { fallbackCopy.delete(); } catch (Exception ignored) {}
                        }
                        opener.feedback(R.string.cannot_open_item);
                        return;
                    }
                    List<Uri> single = new ArrayList<>();
                    single.add(opener.fileProviderUri(fallbackCopy));
                    uris = single;
                }
                final File cleanupCopy = fallbackCopy;
                handedOff = true;
                MainFilesArrayAdapter.runExternalFileAction(((io.github.abdu.ui.main.MainActivity) opener.host.hostContext()), entry, files, uris,
                        cleanupCopy == null ? null : () -> {
                            try { cleanupCopy.delete(); } catch (Exception ignored) {}
                        });
            } catch (Exception e) {
                new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
            } finally {
                if (!handedOff && fallbackCopy != null) {
                    try { fallbackCopy.delete(); } catch (Exception ignored) {}
                }
            }
        });
    }

    /**
     * Private cache staging fallback for sources the FileProvider cannot
     * describe: collision-safe sanitized name, plain stream copy. The copy
     * stays host-private until the shared runner shares it as a read-only
     * content URI scoped to the clicked plugin, and the caller deletes it on
     * result.
     */
    private static File stagePrivateReadableCopy(FileOpener opener, File source) {
        try {
            if (source == null || !source.isFile()) return null;
            String name = source.getName() == null ? "file" : source.getName();
            name = name.replace('/', '_').replace('\\', '_');
            String base = name;
            String ext = "";
            int dot = name.lastIndexOf('.');
            if (dot >= 0) {
                base = name.substring(0, dot);
                ext = name.substring(dot);
            }
            if (base.length() > 48) base = base.substring(0, 48);
            if (base.isEmpty()) base = "file";
            File stageDir = new File(opener.host.hostContext().getCacheDir(), "elf_hook_stage");
            if (!stageDir.exists() && !stageDir.mkdirs()) return null;
            File out = new File(stageDir, "elf_stage_"
                    + UUID.randomUUID().toString().substring(0, 8) + "_" + base + ext);
            try (InputStream in = new FileInputStream(source);
                 FileOutputStream fout = new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) fout.write(buf, 0, n);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    static void openNativeRe(FileOpener opener, File file, File originalFile) {
        openNativeRe(opener, file, originalFile, null, null);
    }

    static void openNativeRe(FileOpener opener, File file, File originalFile, File archive, String entry) {
        Intent intent = ReGatewayHolder.gateway()
                .nativeReIntent(opener.host.hostContext(), file, originalFile, archive, entry);
        if (intent == null) return;
        ((android.app.Activity) opener.host.hostContext()).startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
        opener.notifyFileOpened(file);
    }

    static void openSoEditor(FileOpener opener, File file, File originalFile, File archive, String entry) {
        Intent intent = ReGatewayHolder.gateway()
                .soEditorIntent(opener.host.hostContext(), file, originalFile, archive, entry);
        if (intent == null) return;
        if (opener.host.hostContext() instanceof ReHost) {
            ((ReHost) opener.host.hostContext()).startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
        } else {
            opener.host.hostContext().startActivity(intent);
        }
        opener.notifyFileOpened(file);
    }

    /** True when staging this file routes through Shizuku rather than root. */
    private static boolean stagedViaShizuku(FileOpener opener, File original) {
        try {
            return PrivilegeManager.active(opener.host.hostContext()) == PrivilegeManager.Backend.SHIZUKU
                    && PrivilegeManager.Files.needsElevated(opener.host.hostContext(), original.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    private static int stagedOpenedMessage(FileOpener opener, File original) {
        if (SafFs.isSaf(original)) return R.string.opened_from_provider;
        return stagedViaShizuku(opener, original) ? R.string.opened_with_shizuku : R.string.opened_with_root;
    }

    public static Intent rootAwareEditorIntent(FileOpener opener, File readable, File original) {
        return rootAwareEditorIntent(opener, readable, original, true);
    }

    private static Intent rootAwareEditorIntent(FileOpener opener, File readable, File original, boolean announce) {
        Intent i = new Intent(opener.host.hostContext(), TextEditorActivity.class);
        if (readable != null && original != null
                && !readable.getAbsolutePath().equals(original.getAbsolutePath())) {
            i.putExtra("rootOriginalPath", original.getAbsolutePath());
            // The editor saves through PrivilegeManager.Staging.writeBack, which streams a
            // provider path back into its document; say so instead of "root".
            if (announce) opener.feedback(stagedOpenedMessage(opener, original));
        }
        return i;
    }

    /**
     * Opens several files as tabs in the built-in text editor (singleTop
     * routes each launch into the already-open editor). The first file is
     * relaunched last so it ends up selected; the editor dedups by path /
     * rootOriginalPath, so the relaunch never creates a duplicate tab.
     */
    public static void openTextEditors(FileOpener opener, List<File> files) {
        if (files == null || files.isEmpty()) return;
        int count = Math.min(files.size(), MAX_TEXT_EDITORS_AT_ONCE);
        for (int i = 0; i < count; i++) {
            File f = files.get(i);
            if (f == null) continue;
            opener.withReadableCopy(f, readable -> {
                opener.host.hostContext().startActivity(rootAwareEditorIntent(opener, readable, f, false)
                        .putExtra("path", readable.getAbsolutePath()));
                opener.notifyFileOpened(readable);
            });
        }
        if (count > 1 && files.get(0) != null) {
            File first = files.get(0);
            opener.withReadableCopy(first, readable -> {
                opener.host.hostContext().startActivity(rootAwareEditorIntent(opener, readable, first, false)
                        .putExtra("path", readable.getAbsolutePath()));
                opener.notifyFileOpened(readable);
            });
        }
    }

    private static final int MAX_TEXT_EDITORS_AT_ONCE = 50;

    public static void openTextEditorRootAware(FileOpener opener, File file) {
        opener.withReadableCopy(file, readable -> {
            opener.host.hostContext().startActivity(rootAwareEditorIntent(opener, readable, file)
                    .putExtra("path", readable.getAbsolutePath()));
            opener.notifyFileOpened(readable);
        });
    }

    static void openTextEditorWithOriginal(FileOpener opener, File readable, File original) {
        if (readable == null || !readable.isFile()) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        File orig = original != null ? original : readable;
        opener.host.hostContext().startActivity(rootAwareEditorIntent(opener, readable, orig)
                .putExtra("path", readable.getAbsolutePath()));
        opener.notifyFileOpened(readable);
    }

    static void openPagedTextEditor(FileOpener opener, File readable, File original) {
        if (readable == null || !readable.isFile()) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        File orig = original != null ? original : readable;
        Intent intent = new Intent(opener.host.hostContext(), PagedTextEditorActivity.class)
                .putExtra("path", readable.getAbsolutePath());
        if (!readable.getAbsolutePath().equals(orig.getAbsolutePath())) {
            intent.putExtra("rootOriginalPath", orig.getAbsolutePath());
            opener.feedback(stagedOpenedMessage(opener, orig));
        }
        opener.host.hostContext().startActivity(intent);
    }

    static void openHexEditorWithOriginal(FileOpener opener, File readable, File original) {
        openHexEditorWithOriginal(opener, readable, original, -1);
    }

    static void openHexEditorWithOriginal(FileOpener opener, File readable, File original, long offset) {
        if (readable == null || !readable.isFile()) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        File orig = original != null ? original : readable;
        Intent i = new Intent(opener.host.hostContext(), HexEditorActivity.class)
                .putExtra("path", readable.getAbsolutePath());
        if (offset >= 0) {
            i.putExtra("offset", offset);
        }
        if (!readable.getAbsolutePath().equals(orig.getAbsolutePath())) {
            i.putExtra("rootOriginalPath", orig.getAbsolutePath());
            opener.feedback(stagedOpenedMessage(opener, orig));
        }
        opener.host.hostContext().startActivity(i);
        opener.notifyFileOpened(readable);
    }

    /**
     * Opens {@code file} in the built-in text editor. When the file was staged out of an
     * archive, the archive and entry path are forwarded (with request code 757) so the
     * editor returns through {@code handleModifiedFileResult} and the host activity can offer to
     * add the edit back to the archive.
     */
    static void openTextEditor(FileOpener opener, File file, File zipFile, String zipEntryPath) {
        if (zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty()) {
            ((android.app.Activity) opener.host.hostContext()).startActivityForResult(new Intent(opener.host.hostContext(), TextEditorActivity.class)
                    .putExtra("zf", zipFile.getPath())
                    .putExtra("zipEntryPath", zipEntryPath)
                    .putExtra("path", file.getAbsolutePath()),
                    ReContract.REQUEST_CODE_MODIFIED_FILE);
            return;
        }
        openTextEditorRootAware(opener, file);
    }

    static void openHexEditorRootAware(FileOpener opener, File file) {
        openHexEditorRootAware(opener, file, null, null);
    }

    static void openHexEditorRootAware(FileOpener opener, File file, File zipFile, String zipEntryPath) {
        opener.withReadableCopy(file, readable -> {
            Intent i = new Intent(opener.host.hostContext(), HexEditorActivity.class)
                    .putExtra("path", readable.getAbsolutePath());
            if (zipFile != null) {
                i.putExtra("zf", zipFile.getAbsolutePath());
                i.putExtra("zipFilePath", zipFile.getAbsolutePath());
            }
            if (zipEntryPath != null) {
                i.putExtra("zipEntryPath", zipEntryPath);
            }
            if (!readable.getAbsolutePath().equals(file.getAbsolutePath())) {
                i.putExtra("rootOriginalPath", file.getAbsolutePath());
                opener.feedback(stagedOpenedMessage(opener, file));
            }
            if (zipFile != null || zipEntryPath != null) ((android.app.Activity) opener.host.hostContext()).startActivityForResult(i, ReContract.REQUEST_CODE_MODIFIED_FILE);
            else opener.host.hostContext().startActivity(i);
            opener.notifyFileOpened(readable);
        });
    }
}