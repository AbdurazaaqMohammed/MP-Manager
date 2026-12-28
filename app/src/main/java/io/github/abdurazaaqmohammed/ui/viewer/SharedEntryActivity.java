package io.github.abdurazaaqmohammed.ui.viewer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.internal.InstallerConfig;
import io.github.abdurazaaqmohammed.feature.files.BookmarkShortcuts;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.SharedWebPreviewHelper;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewActionHandler;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.RootManager;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.MimeUtil;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.concurrent.Future;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerActivity;

/**
 * Single share/view entry point replacing the old Locate / Save / Image-edit /
 * Text-editor intent-filters.
 *
 * <p>Why one activity: four catch-all entries flooded the system share sheet
 * and each showed even when it could do nothing (e.g. "Locate" on a cloud
 * file with no local path). This activity appears once, figures out what the
 * shared content actually supports from its mime type, disables what cannot
 * work, and resolves the real on-disk path in the background so the UI opens
 * instantly.
 */
public class SharedEntryActivity extends BaseActivity {

    private static final Set<String> IMAGE_EXTS = new HashSet<>(Arrays.asList(
            "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "svgz", "heic", "heif",
            "avif", "ico", "tif", "tiff", "dng", "psd"));

    private static final Set<String> TEXT_EXTS = new HashSet<>(Arrays.asList(
            "txt", "md", "markdown", "json", "xml", "html", "htm", "css", "csv",
            "log", "ini", "cfg", "conf", "prop", "properties", "yml", "yaml",
            "toml", "js", "ts", "jsx", "tsx", "java", "kt", "kts", "py", "c",
            "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php", "sh", "smali",
            "gradle", "srt", "vtt", "lrc", "tex", "axml"));

    /** Matches the media extensions the player itself queues as siblings. */
    private static final Set<String> MEDIA_EXTS = new HashSet<>(Arrays.asList(
            "mp3", "wav", "flac", "ogg", "oga", "m4a", "aac", "wma", "opus",
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "3g2", "ts", "flv",
            "wmv", "m4v"));

    private static final Set<String> ARCHIVE_EXTS = new HashSet<>(Arrays.asList(
            "zip", "jar", "apk", "apks", "xapk", "apkm", "epub", "cbz",
            "tar", "tgz", "gz", "bz2", "xz", "zst", "lz4", "7z", "rar"));

    private static final Set<String> ARCHIVE_MIMES = new HashSet<>(Arrays.asList(
            "application/zip", "application/x-zip-compressed",
            "application/java-archive", "application/vnd.android.package-archive",
            "application/x-7z-compressed", "application/vnd.rar",
            "application/x-rar-compressed", "application/x-tar",
            "application/gzip", "application/x-gzip", "application/x-bzip2",
            "application/x-xz", "application/zstd", "application/epub+zip"));

    private final List<Uri> uris = new ArrayList<>();
    private String sharedText;
    private String intentMime;
    /** Package of the app that shared the content, when it can be determined. */
    private String sourcePackage;

    private final List<ItemState> items = new ArrayList<>();
    private int selected = 0;

    private ExecutorService executor;
    private ExecutorService webPreviewExecutor;
    private Future<?> resolveJob;
    private volatile boolean cancelled;
    /** Increments for each loaded intent. Old resolver work must stop when it changes. */
    private int loadGeneration;
    private boolean autoRouted;
    private boolean waitingForStoragePerm;

    private ImageView iconView;
    private TextView nameView;
    private TextView metaView;
    private TextView pathView;
    private TextView pathHintView;
    private LinearProgressIndicator progress;
    private LinearLayout fileList;
    private MaterialButton locateBtn;
    private MaterialButton textBtn;
    private MaterialButton webPreviewBtn;
    private MaterialButton imageBtn;
    private MaterialButton mediaBtn;
    private MaterialButton hexBtn;
    private MaterialButton compareDexBtn;
    private MaterialButton archiveBtn;
    private MaterialButton saveBtn;
    private TextView locateHint;
    private TextView textHint;
    private TextView webPreviewHint;
    private TextView imageHint;
    private TextView mediaHint;
    private TextView hexHint;
    private TextView archiveHint;
    private TextView saveHint;

    private static final class ItemState {
        Uri uri;
        String name;
        String mime;
        long size = -1;
        SharedPathResolver.Result resolved;
        boolean resolving = true;
        boolean isDirectory;
        boolean webPreviewChecked;
        boolean webPreviewInspecting;
        boolean webPreviewEligible;
        boolean webPreviewCorrupt;
        String webPreviewWarning;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shared_entry);

        MaterialToolbar toolbar = findViewById(R.id.sharedEntryToolbar);
        toolbar.setNavigationContentDescription(getString(R.string.close));
        toolbar.setNavigationOnClickListener(v -> finish());
        iconView = findViewById(R.id.sharedEntryIcon);
        nameView = findViewById(R.id.sharedEntryName);
        metaView = findViewById(R.id.sharedEntryMeta);
        pathView = findViewById(R.id.sharedEntryPath);
        pathHintView = findViewById(R.id.sharedEntryPathHint);
        progress = findViewById(R.id.sharedEntryProgress);
        fileList = findViewById(R.id.sharedEntryFileList);
        locateBtn = findViewById(R.id.sharedEntryLocate);
        textBtn = findViewById(R.id.sharedEntryText);
        webPreviewBtn = findViewById(R.id.sharedEntryWebPreview);
        imageBtn = findViewById(R.id.sharedEntryImage);
        mediaBtn = findViewById(R.id.sharedEntryMedia);
        hexBtn = findViewById(R.id.sharedEntryHex);
        compareDexBtn = findViewById(R.id.sharedEntryCompareDex);
        archiveBtn = findViewById(R.id.sharedEntryArchive);
        saveBtn = findViewById(R.id.sharedEntrySave);
        locateHint = findViewById(R.id.sharedEntryLocateHint);
        textHint = findViewById(R.id.sharedEntryTextHint);
        webPreviewHint = findViewById(R.id.sharedEntryWebPreviewHint);
        imageHint = findViewById(R.id.sharedEntryImageHint);
        mediaHint = findViewById(R.id.sharedEntryMediaHint);
        hexHint = findViewById(R.id.sharedEntryHexHint);
        archiveHint = findViewById(R.id.sharedEntryArchiveHint);
        saveHint = findViewById(R.id.sharedEntrySaveHint);

        locateBtn.setOnClickListener(v -> openLocate());
        textBtn.setOnClickListener(v -> openTextEditor());
        webPreviewBtn.setOnClickListener(v -> openWebPreview());
        imageBtn.setOnClickListener(v -> openImageEditor());
        mediaBtn.setOnClickListener(v -> openMediaPlayer());
        hexBtn.setOnClickListener(v -> openHexEditor());
        compareDexBtn.setOnClickListener(v -> openCompareDex());
        archiveBtn.setOnClickListener(v -> openArchiveViewer());
        saveBtn.setOnClickListener(v -> pickSaveFolder());

        loadSharedIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        // singleTask routes a new share to the existing instance.
        setIntent(intent);
        loadSharedIntent(intent);
    }

    /**
     * Stops the work for the old intent and loads the new intent into this
     * instance. The activity stays alive when a third-party app sends a new
     * share to the singleTask instance.
     */
    private void loadSharedIntent(Intent intent) {
        loadGeneration++;
        autoRouted = false;
        waitingForStoragePerm = false;
        try {
            if (resolveJob != null) resolveJob.cancel(true);
        } catch (Exception ignored) {
        }
        items.clear();
        selected = 0;
        sourcePackage = null;
        intentMime = null;
        progress.setVisibility(View.GONE);
        progress.setIndeterminate(false);
        fileList.removeAllViews();

        parseIntent(intent);
        if (uris.isEmpty() && (sharedText == null || sharedText.isEmpty())) {
            finish();
            return;
        }
        sourcePackage = detectSourcePackage(intent);
        // Remember who handed us the file so the "app that shared this file"
        // installer-package mode can attribute an install back to them.
        InstallerConfig.setInitiatorPackage(this, sourcePackage);

        for (Uri uri : uris) {
            ItemState item = new ItemState();
            item.uri = uri;
            item.name = guessName(uri);
            if (SharedPathResolver.isFromOtherUser(uri)) {
                // Shared from the work profile (or another user): there is no
                // path to find here, so show the final state right away instead
                // of a spinner that can only end in "Could not locate".
                item.resolved = new SharedPathResolver.Result();
                item.resolved.otherProfile = true;
                item.resolving = false;
            }
            items.add(item);
        }

        webPreviewExecutor = AppExecutors.io();
        updateCapabilities();
        renderSelection();

        final int generation = loadGeneration;
        final List<ItemState> snapshot = new ArrayList<>(items);
        final String source = sourcePackage;
        executor = AppExecutors.io();
        resolveJob = executor.submit(() -> resolveAll(generation, snapshot, source));
    }

    private boolean isCurrentLoad(int generation) {
        return generation == loadGeneration && !cancelled;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingForStoragePerm) {
            waitingForStoragePerm = false;
            if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
                loadSharedIntent(getIntent());
            }
        }
    }

    @Override
    protected void onDestroy() {
        cancelled = true;
        loadGeneration++;
        try {
            if (resolveJob != null) resolveJob.cancel(true);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------ intent in

    /**
     * Figures out which app shared the content so path resolution can look in
     * that app's private data dir first instead of guessing by file name.
     * Tries the share-sheet referrer ({@code android-app://<package>}), then
     * maps the content authority back to an installed package.
     */
    private String detectSourcePackage(Intent intent) {
        // 1. Referrer set by the system chooser, e.g. android-app://com.whatsapp
        try {
            if (Build.VERSION.SDK_INT >= 22) {
                Uri referrer = getReferrer();
                if (referrer != null && "android-app".equals(referrer.getScheme())) {
                    String host = referrer.getHost();
                    if (isInstalledPackage(host)) return host;
                }
            }
        } catch (Exception ignored) {
        }
        // 2. Content authority, e.g. com.whatsapp.provider.media -> com.whatsapp
        try {
            for (Uri uri : uris) {
                String pkg = packageFromAuthority(uri.getAuthority());
                if (pkg != null) return pkg;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private boolean isInstalledPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            //noinspection deprecation
            return getPackageManager().getPackageInfo(pkg, 0) != null;
        } catch (Exception e) {
            return false;
        }
    }

    private String packageFromAuthority(String authority) {
        if (authority == null || authority.isEmpty()) return null;
        int at = authority.indexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        if (authority.isEmpty()) return null;
        // System providers carry no app identity.
        if (authority.startsWith("com.android.")
                || authority.startsWith("android.")
                || authority.startsWith("com.google.android.providers.")) return null;
        String candidate = authority;
        while (candidate != null && !candidate.isEmpty()) {
            if (isInstalledPackage(candidate)) return candidate;
            int dot = candidate.lastIndexOf('.');
            if (dot <= 0) break;
            candidate = candidate.substring(0, dot);
        }
        return null;
    }

    private void parseIntent(Intent intent) {
        uris.clear();
        sharedText = null;
        intentMime = intent == null ? null : intent.getType();
        if (intent == null) return;
        String action = intent.getAction();
        try {
            if (Intent.ACTION_SEND.equals(action)) {
                Uri uri = null;
                try {
                    uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                } catch (Exception ignored) {
                }
                if (uri == null) uri = intent.getData();
                if (uri != null) uris.add(uri);
                sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
                try {
                    ArrayList<Uri> multi = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                    if (multi != null) uris.addAll(multi);
                } catch (Exception ignored) {
                }
                if (uris.isEmpty() && intent.getData() != null) uris.add(intent.getData());
                sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            } else {
                if (intent.getData() != null) uris.add(intent.getData());
                else {
                    try {
                        Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                        if (stream != null) uris.add(stream);
                    } catch (Exception ignored) {
                    }
                }
                try {
                    sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        // Take one stream permission so forwarded intents can read the content.
        for (Uri uri : uris) {
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
        }
    }

    // ------------------------------------------------------------ capabilities

    private void updateCapabilities() {
        boolean hasUris = !uris.isEmpty();
        boolean hasText = sharedText != null && !sharedText.isEmpty();
        boolean singleDir = items.size() == 1 && isDirectoryItem(items.get(0));
        int fileOnlyVisibility = singleDir ? View.GONE : View.VISIBLE;
        textBtn.setVisibility(fileOnlyVisibility);
        imageBtn.setVisibility(fileOnlyVisibility);
        mediaBtn.setVisibility(fileOnlyVisibility);
        hexBtn.setVisibility(fileOnlyVisibility);
        archiveBtn.setVisibility(fileOnlyVisibility);
        saveBtn.setVisibility(fileOnlyVisibility);
        if (singleDir) {
            textHint.setVisibility(View.GONE);
            imageHint.setVisibility(View.GONE);
            mediaHint.setVisibility(View.GONE);
            hexHint.setVisibility(View.GONE);
            archiveHint.setVisibility(View.GONE);
            saveHint.setVisibility(View.GONE);
            compareDexBtn.setVisibility(View.GONE);
            compareDexBtn.setEnabled(false);
            updateWebPreviewCapability();
            return;
        }

        boolean anyImage = false;
        boolean anyTextLike = hasText;
        boolean allImages = hasUris;
        boolean anyMedia = false;
        boolean allMedia = hasUris;
        boolean anyArchive = false;
        boolean allArchive = hasUris;
        boolean allDexCompare = hasUris;
        for (ItemState item : items) {
            String mime = effectiveMime(item);
            String ext = extensionOf(item.name);
            boolean image = isImage(mime, ext);
            boolean textLike = isTextLike(mime, ext);
            boolean media = isMedia(mime, ext);
            boolean archive = isArchive(mime, ext);
            boolean dexCompare = isDexCompareFile(mime, ext);
            anyImage |= image;
            anyTextLike |= textLike;
            allImages &= image;
            anyMedia |= media;
            allMedia &= media;
            anyArchive |= archive;
            allArchive &= archive;
            allDexCompare &= dexCompare;
        }

        // Save works for any stream, plus shared text saved as a .txt file.
        setAction(saveBtn, saveHint, hasUris || hasText,
                hasUris || hasText ? null : getString(R.string.shared_entry_nothing_to_save));

        // Text editor: enabled when there is text or anything text-like. Pure
        // media shares disable it instead of opening binary in the editor.
        boolean textOk = anyTextLike;
        setAction(textBtn, textHint, textOk,
                textOk ? null : getString(R.string.shared_entry_no_text));

        // Image editor needs exactly one image.
        boolean imageOk = items.size() == 1 && anyImage && allImages;
        String imageReason = null;
        if (!imageOk) {
            if (items.size() != 1) imageReason = getString(R.string.shared_entry_single_image);
            else imageReason = getString(R.string.shared_entry_not_image);
        }
        setAction(imageBtn, imageHint, imageOk, imageReason);

        // Media player needs exactly one video/audio file.
        boolean mediaOk = items.size() == 1 && anyMedia && allMedia;
        String mediaReason = null;
        if (!mediaOk) {
            if (items.size() != 1) mediaReason = getString(R.string.shared_entry_single_media);
            else mediaReason = getString(R.string.shared_entry_no_media);
        }
        setAction(mediaBtn, mediaHint, mediaOk, mediaReason);

        // Hex editor: any single file works. Without a directly readable path a
        // temporary copy is staged from the shared stream, so nothing to check here.
        boolean hexOk = hasUris && items.size() == 1;
        setAction(hexBtn, hexHint, hexOk,
                hexOk ? null : getString(R.string.shared_entry_single_file));

        // Compare DEX: shown when opening a single .mtcr / .dexdiff comparison file.
        boolean dexCompareOk = items.size() == 1 && allDexCompare;
        compareDexBtn.setVisibility(dexCompareOk ? View.VISIBLE : View.GONE);
        compareDexBtn.setEnabled(dexCompareOk);

        // Archive viewer needs exactly one archive.
        boolean archiveOk = items.size() == 1 && anyArchive && allArchive;
        String archiveReason = null;
        if (!archiveOk) {
            if (items.size() != 1) archiveReason = getString(R.string.shared_entry_single_archive);
            else archiveReason = getString(R.string.shared_entry_not_archive);
        }
        setAction(archiveBtn, archiveHint, archiveOk, archiveReason);

        // Locate starts disabled; the resolver enables it per file below.
        // With no streams at all (shared text only) there is nothing to locate.
        if (items.isEmpty()) {
            setAction(locateBtn, locateHint, false,
                    getString(R.string.shared_entry_no_path_hint));
        } else {
            ItemState cur = (selected >= 0 && selected < items.size()) ? items.get(selected) : items.get(0);
            int locateReason = (cur.resolved != null && cur.resolved.otherProfile)
                    ? R.string.shared_entry_other_profile_hint
                    : R.string.locate_resolving;
            setAction(locateBtn, locateHint, false, getString(locateReason));
        }

        updateWebPreviewCapability();
    }

    private String effectiveMime(ItemState item) {
        if (item.mime != null) return item.mime;
        if (items.size() == 1 && intentMime != null) return intentMime;
        return null;
    }

    // ------------------------------------------------------------ resolving

    private void resolveAll(int generation, List<ItemState> snapshot, String source) {
        // A rooted device that never enabled root mode still resolves content
        // uris as non-root. Arming here (only when the user opted in via the
        // startup toggle and never touched the mode prefs) keeps private
        // data-dir lookups from silently running without the backend.
        try {
            RootManager.getInstance(this).autoEnableRootIfAvailable();
        } catch (Exception ignored) {
        }
        // Fast meta first (one indexed query per uri), then the path lookup.
        for (int i = 0; i < snapshot.size() && isCurrentLoad(generation); i++) {
            ItemState item = snapshot.get(i);
            queryMeta(item);
            final int index = i;
            AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
                if (!isCurrentLoad(generation)) return;
                if (index == selected) renderSelection();
                renderFileList();
            });
        }
        AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
            if (isCurrentLoad(generation)) updateCapabilities();
        });
        for (int i = 0; i < snapshot.size() && isCurrentLoad(generation); i++) {
            ItemState item = snapshot.get(i);
            if (item.resolved != null && item.resolved.otherProfile) {
                continue;
            }
            SharedPathResolver.Result r;
            try {
                r = SharedPathResolver.resolve(this, item.uri, source,
                        () -> !isCurrentLoad(generation));
            } catch (Exception e) {
                r = new SharedPathResolver.Result();
            }
            if (!isCurrentLoad(generation)) return;
            item.resolved = r;
            item.resolving = false;
            if (item.name == null || item.name.isEmpty()) item.name = r.displayName;
            if (!r.inaccessible && r.path != null) {
                File resolvedFile = new File(r.path);
                if (isDirectoryMime(effectiveMime(item))) {
                    item.isDirectory = true;
                } else {
                    try {
                        item.isDirectory = resolvedFile.isDirectory()
                                || (r.needsElevated && PrivilegeManager.Files.isDirectory(this, r.path));
                    } catch (Exception ignored) {
                    }
                }
                if (!item.isDirectory
                        && (item.mime == null || "application/zip".equalsIgnoreCase(item.mime)
                        || "application/octet-stream".equalsIgnoreCase(item.mime))
                        && isDirectlyReadableFile(resolvedFile)) {
                    String sniffed = MimeUtil.getRealMimeType(resolvedFile);
                    if (MimeUtil.MIME_DEX_COMPARE.equalsIgnoreCase(sniffed)) {
                        item.mime = MimeUtil.MIME_DEX_COMPARE;
                    }
                }
            } else if (isDirectoryMime(effectiveMime(item))) {
                item.isDirectory = true;
            }
            // Re-inspect once on-disk path resolves (important for folders and local dependency warnings)
            item.webPreviewChecked = false;
            final int index = i;
            AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
                if (!isCurrentLoad(generation)) return;
                if (index == selected) renderSelection();
                renderFileList();
            });
        }
        AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
            if (!isCurrentLoad(generation)) return;
            progress.setVisibility(View.GONE);
            progress.setIndeterminate(false);
            updateCapabilities();
            updateWebPreviewCapability();
            renderSelection();
            renderFileList();
            String action = getIntent() != null ? getIntent().getAction() : null;
            if (Intent.ACTION_VIEW.equals(action) && items.size() == 1) {
                ItemState only = items.get(0);
                if (isDexCompareFile(effectiveMime(only), extensionOf(only.name))) {
                    autoRouted = true;
                    openCompareDex();
                    return;
                }
            }
            maybeAutoRouteSingleItem();
        });
    }

    private void maybeAutoRouteSingleItem() {
        if (autoRouted || cancelled || isFinishing() || isDestroyed()) return;
        if (uris.size() != 1 || items.size() != 1) return;
        ItemState item = items.get(0);
        if (item == null || item.uri == null) return;

        // If MP Manager can access the real path (normal storage or enabled root/Shizuku),
        // jump straight to the folder (for directories) or locate and highlight the file.
        if (item.resolved != null && item.resolved.path != null
                && !item.resolved.inaccessible && !item.resolved.potential) {
            autoRouted = true;
            openLocate();
            return;
        }

        // Without direct path access (e.g. missing root/Shizuku, fuzzy match, or cloud URI),
        // keep the chooser open so the user picks how to handle the content:// stream.
        // Inaccessible folders stay on the cleaned-up screen with the permission prompt.
    }

    private void queryMeta(ItemState item) {
        try {
            String type = getContentResolver().getType(item.uri);
            if (type != null && !type.isEmpty()) item.mime = type;
        } catch (Exception ignored) {
        }
        String[] projection = {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        try (Cursor c = getContentResolver().query(item.uri, projection, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIdx >= 0) {
                    String name = c.getString(nameIdx);
                    if (name != null && !name.isEmpty()) item.name = name;
                }
                int sizeIdx = c.getColumnIndex(OpenableColumns.SIZE);
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                    long s = c.getLong(sizeIdx);
                    if (s > 0) item.size = s;
                }
            }
        } catch (Exception ignored) {
        }
        if (item.name == null || item.name.isEmpty()) item.name = guessName(item.uri);
        if (item.mime == null) item.mime = guessMimeFromName(item.name);
    }

    // ------------------------------------------------------------ rendering

    private ItemState current() {
        if (items.isEmpty()) return null;
        if (selected < 0 || selected >= items.size()) selected = 0;
        return items.get(selected);
    }

    private void renderSelection() {
        ItemState item = current();
        if (item == null) {
            nameView.setText(sharedText != null ? sharedText : "");
            metaView.setText(intentMime != null ? intentMime : "");
            pathView.setText("");
            pathHintView.setText(R.string.locate_failed);
            setAction(locateBtn, locateHint, false,
                    getString(R.string.shared_entry_no_path_hint));
            updateWebPreviewCapability();
            return;
        }
        nameView.setText(item.name != null ? item.name : getString(R.string.shared_entry_unknown));
        StringBuilder meta = new StringBuilder();
        if (item.mime != null && !item.mime.isEmpty()) meta.append(item.mime);
        if (item.size > 0) {
            if (meta.length() > 0) meta.append(" · ");
            try {
                meta.append(Formatter.formatShortFileSize(this, item.size));
            } catch (Exception e) {
                meta.append(item.size).append(" B");
            }
        }
        if (uris.size() > 1) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(getString(R.string.shared_entry_file_count, selected + 1, items.size()));
        }
        if (sourcePackage != null && !sourcePackage.isEmpty()) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(sourcePackage);
        }
        metaView.setText(meta.toString());
        iconView.setColorFilter(null);
        iconView.setImageDrawable(specFor(item.mime, item.name).drawable(this));

        if (item.resolving) {
            progress.setVisibility(View.VISIBLE);
            progress.setIndeterminate(true);
            pathView.setText(R.string.locate_resolving);
            pathHintView.setText("");
            locateBtn.setText(R.string.shared_entry_locate);
            setAction(locateBtn, locateHint, false, getString(R.string.locate_resolving));
        } else if (item.resolved != null && item.resolved.path != null && !item.resolved.inaccessible) {
            progress.setVisibility(View.GONE);
            pathView.setText(item.resolved.path);
            if (item.resolved.potential) {
                pathHintView.setText(R.string.shared_entry_potential_match);
            } else if (item.resolved.needsElevated) {
                pathHintView.setText(R.string.shared_entry_elevated_path);
            } else {
                pathHintView.setText(R.string.shared_entry_path_ok);
            }
            locateBtn.setText(R.string.shared_entry_locate);
            setAction(locateBtn, locateHint, true, null);
        } else if (item.resolved != null && item.resolved.inaccessible) {
            progress.setVisibility(View.GONE);
            pathView.setText(item.resolved.path != null ? item.resolved.path : "");
            if (isDirectoryItem(item) && needsAllFilesAccess()) {
                pathHintView.setText(R.string.storage_grant_access_hint);
                locateBtn.setText(R.string.storage_grant_access_hint);
                setAction(locateBtn, locateHint, true, null);
            } else {
                pathHintView.setText(R.string.shared_entry_needs_root);
                locateBtn.setText(R.string.shared_entry_locate);
                setAction(locateBtn, locateHint, false,
                        getString(R.string.shared_entry_needs_root));
            }
        } else {
            if (allDone()) progress.setVisibility(View.GONE);
            boolean otherProfile = item.resolved != null && item.resolved.otherProfile;
            if (isDirectoryItem(item) && !otherProfile && needsAllFilesAccess()) {
                pathView.setText(R.string.locate_failed);
                pathHintView.setText(R.string.storage_grant_access_hint);
                locateBtn.setText(R.string.storage_grant_access_hint);
                setAction(locateBtn, locateHint, true, null);
            } else {
                int hint = otherProfile
                        ? R.string.shared_entry_other_profile_hint
                        : R.string.shared_entry_no_path_hint;
                pathView.setText(otherProfile
                        ? R.string.shared_entry_other_profile
                        : R.string.locate_failed);
                pathHintView.setText(hint);
                locateBtn.setText(R.string.shared_entry_locate);
                setAction(locateBtn, locateHint, false, getString(hint));
            }
        }
        renderFileList();
        updateWebPreviewCapability();
    }

    private boolean allDone() {
        for (ItemState item : items) if (item.resolving) return false;
        return true;
    }

    private void renderFileList() {
        fileList.removeAllViews();
        if (items.size() <= 1) {
            fileList.setVisibility(View.GONE);
            return;
        }
        fileList.setVisibility(View.VISIBLE);
        for (int i = 0; i < items.size(); i++) {
            ItemState item = items.get(i);
            TextView row = new TextView(this);
            row.setTextSize(13);
            int pad = dpPx(10);
            row.setPadding(pad, pad / 2, pad, pad / 2);
            String status;
            if (item.resolving) status = "…";
            else if (item.resolved != null && item.resolved.path != null && !item.resolved.inaccessible) {
                status = item.resolved.potential ? "~" : "✓";
            } else status = "✕";
            row.setText((i == selected ? "▶ " : "    ") + status + "  "
                    + (item.name != null ? item.name : "?"));
            row.setAlpha(i == selected ? 1f : 0.75f);
            final int index = i;
            row.setOnClickListener(v -> {
                selected = index;
                renderSelection();
            });
            fileList.addView(row);
        }
    }

    private void setAction(MaterialButton btn, TextView hint, boolean enabled, String reason) {
        btn.setEnabled(enabled);
        btn.setAlpha(enabled ? 1f : 0.55f);
        if (reason == null || reason.isEmpty() || enabled) {
            hint.setVisibility(View.GONE);
        } else {
            hint.setVisibility(View.VISIBLE);
            hint.setText(reason);
        }
    }

    // ------------------------------------------------------------ actions

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void openLocate() {
        ItemState item = current();
        if (item == null) return;
        if (item.resolved == null || item.resolved.path == null || item.resolved.inaccessible) {
            boolean otherProfile = item.resolved != null && item.resolved.otherProfile;
            if (isDirectoryItem(item) && !otherProfile && needsAllFilesAccess()) {
                requestAllFilesAccess();
            }
            return;
        }
        try {
            // Keep the real path as-is for MainActivity; it routes root/Shizuku paths
            // internally, whereas remapping /storage/emulated to /data/media forces a
            // slow root listing and displays the raw path for normal storage folders.
            String path = item.resolved.path;
            Intent open;
            if (isDirectoryItem(item)) {
                open = BookmarkShortcuts.intent(this, new File(path), true);
            } else {
                open = new Intent(this, MainActivity.class);
                open.putExtra("locatePath", path);
                open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            }
            if (!getPackageName().equals(sourcePackage)) {
                open.putExtra(MainActivity.EXTRA_BACK_EXITS_SHARE, true);
            }
            startActivity(open);
            finish();
        } catch (Exception e) {
            feedback(getString(R.string.locate_failed));
        }
    }

    private boolean needsAllFilesAccess() {
        return Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager();
    }

    private void requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < 30) return;
        waitingForStoragePerm = true;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Exception ex) {
                waitingForStoragePerm = false;
                feedback(getString(R.string.locate_failed));
            }
        }
    }

    private boolean isDirectoryItem(ItemState item) {
        return item != null && (item.isDirectory || isDirectoryMime(effectiveMime(item)));
    }

    private static boolean isDirectoryMime(String mime) {
        if (mime == null) return false;
        return "vnd.android.document/directory".equalsIgnoreCase(mime)
                || "resource/folder".equalsIgnoreCase(mime);
    }

    private void openTextEditor() {
        try {
            if (!uris.isEmpty()) {
                for (Uri uri : uris) {
                    Intent open = new Intent(this, TextEditorActivity.class);
                    open.setAction(Intent.ACTION_VIEW);
                    String mime = intentMime;
                    if (mime == null || mime.isEmpty()) {
                        try {
                            mime = getContentResolver().getType(uri);
                        } catch (Exception ignored) {
                        }
                    }
                    if (mime == null || mime.isEmpty()) mime = "text/plain";
                    open.setDataAndType(uri, mime);
                    open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    ItemState match = findItem(uri);
                    File directMatch = usableResolvedPath(match);
                    if (directMatch != null) {
                        open.putExtra("path", directMatch.getAbsolutePath());
                    }
                    if (sharedText != null && !sharedText.isEmpty()) {
                        open.putExtra(Intent.EXTRA_TEXT, sharedText);
                    }
                    // SingleTop routes follow-up intents to onNewIntent as extra tabs.
                    startActivity(open);
                }
                finish();
            } else if (sharedText != null) {
                Intent open = new Intent(this, TextEditorActivity.class);
                open.setAction(Intent.ACTION_SEND);
                open.setType("text/plain");
                open.putExtra(Intent.EXTRA_TEXT, sharedText);
                startActivity(open);
                finish();
            }
        } catch (Exception e) {
            feedback(Exceptions.briefMessage(e));
        }
    }

    private void openImageEditor() {
        ItemState item = current();
        if (item == null || items.size() != 1) return;
        try {
            String path = null;
            File direct = usableResolvedPath(item);
            if (direct != null) {
                path = direct.getAbsolutePath();
            } else if (item.resolved != null && item.resolved.path != null && !item.resolved.inaccessible) {
                String candidate = rootRemapForElevated(item.resolved.path);
                if (isRootFilePath(candidate)) {
                    path = candidate;
                }
            }
            if (path != null) {
                ImageEditActivity.sessionPath = path;
                startActivity(new Intent(this, ImageEditActivity.class));
            } else {
                Intent open = new Intent(this, ImageEditActivity.class);
                open.setAction(Intent.ACTION_SEND);
                open.putExtra(Intent.EXTRA_STREAM, item.uri);
                open.setType(item.mime != null ? item.mime : "image/*");
                open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(open);
            }
            finish();
        } catch (Exception e) {
            feedback(Exceptions.briefMessage(e));
        }
    }

    private boolean isRootFilePath(String path) {
        if (path == null) return false;
        try {
            if (PrivilegeManager.Root.isRootFileOpsEnabled(this) && PrivilegeManager.Root.isRootAvailable(this)) {
                ShellSession.ShellResult r = PrivilegeManager.Root.execute(this, "test -f " + ShellQuote.escapeShellArg(path), 5);
                return r.isSuccess();
            }
        } catch (Exception ignored) {}
        return false;
    }

    /**
     * When elevated file ops are on, editors that browse through the elevated
     * backend see the raw {@code /data/media} tree rather than the FUSE
     * {@code /storage/emulated} view, so hand them the raw path.
     */
    private String rootRemapForElevated(String path) {
        try {
            if (PrivilegeManager.Root.isRootFileOpsEnabled(this) && PrivilegeManager.Root.isRootAvailable(this)) {
                if (path.startsWith("/storage/emulated/0")) {
                    return "/data/media/0" + path.substring("/storage/emulated/0".length());
                } else if (path.startsWith("/storage/emulated/")) {
                    return "/data/media/" + path.substring("/storage/emulated/".length());
                }
            }
        } catch (Exception ignored) {
        }
        return path;
    }

    // ------------------------------------------------------------ media / hex / archive

    private void openMediaPlayer() {
        ItemState item = current();
        if (item == null || items.size() != 1) return;
        File direct = usableResolvedPath(item);
        if (direct != null) {
            if (launchPlayer(direct.getAbsolutePath())) finish();
        } else {
            // No on-disk path (cloud or app-private content): stage a copy in a
            // folder of its own so the player's sibling scan sees just this file.
            stageTempCopy(item, staged -> {
                if (!launchPlayer(staged.getAbsolutePath())) return;
                finish();
            });
        }
    }

    private boolean launchPlayer(String path) {
        try {
            Intent open = new Intent(this, MediaPlayerActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("play_path", path);
            startActivity(open);
            return true;
        } catch (Exception e) {
            feedback(Exceptions.briefMessage(e));
            return false;
        }
    }

    private void openHexEditor() {
        ItemState item = current();
        if (item == null || items.size() != 1) return;
        File direct = usableResolvedPath(item);
        if (direct != null) {
            if (launchHexEditor(direct.getAbsolutePath(), null)) finish();
        } else if (item.resolved != null && item.resolved.path != null
                && !item.resolved.inaccessible && PrivilegeManager.Files.fileOpsOn(this)) {
            // The file exists through root/Shizuku. Stage a readable copy from
            // the shared stream (or elevated fallback) and let the hex editor
            // write changes back to the original through its root-original flow.
            String original = item.resolved.path;
            stageTempCopy(item, staged -> {
                String rootOriginal = original.equals(staged.getAbsolutePath())
                        ? null : original;
                if (!launchHexEditor(staged.getAbsolutePath(), rootOriginal)) return;
                finish();
            });
        } else {
            stageTempCopy(item, staged -> {
                if (!launchHexEditor(staged.getAbsolutePath(), null)) return;
                finish();
            });
        }
    }

    private boolean launchHexEditor(String path, String rootOriginalPath) {
        try {
            Intent open = new Intent(this, HexEditorActivity.class);
            open.putExtra("path", path);
            if (rootOriginalPath != null && !rootOriginalPath.equals(path)) {
                open.putExtra("rootOriginalPath", rootOriginalPath);
            }
            startActivity(open);
            return true;
        } catch (Exception e) {
            feedback(Exceptions.briefMessage(e));
            return false;
        }
    }

    private void openCompareDex() {
        ItemState item = current();
        if (item == null || items.size() != 1) return;
        File direct = usableResolvedPath(item);
        if (direct != null) {
            startActivity(CompareDexActivity.intentForDiffFile(this, direct));
            finish();
        } else {
            stageTempCopy(item, staged -> {
                if (cancelled || isFinishing() || isDestroyed()) return;
                startActivity(CompareDexActivity.intentForDiffFile(this, staged));
                finish();
            });
        }
    }

    private void openArchiveViewer() {
        ItemState item = current();
        if (item == null || items.size() != 1) return;
        File direct = usableResolvedPath(item);
        if (direct != null) {
            if (launchArchiveViewer(direct.getAbsolutePath())) finish();
        } else {
            stageTempCopy(item, staged -> {
                if (!launchArchiveViewer(staged.getAbsolutePath())) return;
                finish();
            });
        }
    }

    private boolean launchArchiveViewer(String path) {
        try {
            Intent open = new Intent(this, MainActivity.class);
            // locatePath puts MainActivity into locate mode (pane 1 is left for
            // onResume); openArchivePath tells it to browse the archive itself
            // instead of opening the parent folder.
            open.putExtra("locatePath", path);
            open.putExtra("openArchivePath", path);
            if (!getPackageName().equals(sourcePackage)) {
                open.putExtra(MainActivity.EXTRA_BACK_EXITS_SHARE, true);
            }
            open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(open);
            return true;
        } catch (Exception e) {
            feedback(Exceptions.briefMessage(e));
            return false;
        }
    }

    private File usableResolvedEntry(ItemState item) {
        if (item == null || item.resolved == null || item.resolved.path == null || item.resolved.inaccessible) {
            return null;
        }
        try {
            return new File(item.resolved.path);
        } catch (Exception ignored) {
            return null;
        }
    }

    private File usableReadableFile(ItemState item) {
        File f = usableResolvedEntry(item);
        return isDirectlyReadableFile(f) ? f : null;
    }

    private File usableReadableDirectory(ItemState item) {
        File f = usableResolvedEntry(item);
        try {
            if (f != null && f.isDirectory() && f.list() != null) return f;
        } catch (Exception ignored) {
        }
        return null;
    }

    private void updateWebPreviewCapability() {
        if (webPreviewBtn == null || webPreviewHint == null) return;
        ItemState item = current();
        if (item == null) {
            webPreviewBtn.setVisibility(View.GONE);
            webPreviewHint.setVisibility(View.GONE);
            return;
        }
        File resolvedEntry = usableResolvedEntry(item);
        SharedWebPreviewHelper.CandidateKind kind = SharedWebPreviewHelper.classifyCandidate(
                item.name, effectiveMime(item), resolvedEntry);

        if (kind == SharedWebPreviewHelper.CandidateKind.UNSUPPORTED) {
            webPreviewBtn.setVisibility(View.GONE);
            webPreviewHint.setVisibility(View.GONE);
            return;
        }

        if (kind == SharedWebPreviewHelper.CandidateKind.HTML_FILE) {
            webPreviewBtn.setVisibility(View.VISIBLE);
            setAction(webPreviewBtn, webPreviewHint, true, null);
            if (item.webPreviewWarning != null && !item.webPreviewWarning.isEmpty()) {
                webPreviewHint.setText(item.webPreviewWarning);
                webPreviewHint.setVisibility(View.VISIBLE);
            }
            if (!item.resolving && !item.webPreviewChecked && !item.webPreviewInspecting
                    && usableReadableFile(item) != null) {
                inspectItemForWebPreview(item, kind);
            }
            return;
        }

        if (kind == SharedWebPreviewHelper.CandidateKind.FOLDER) {
            File readableDir = usableReadableDirectory(item);
            if (readableDir == null) {
                webPreviewBtn.setVisibility(View.GONE);
                webPreviewHint.setVisibility(View.GONE);
                return;
            }
            if (!item.webPreviewChecked) {
                webPreviewBtn.setVisibility(View.GONE);
                webPreviewHint.setVisibility(View.GONE);
                if (!item.webPreviewInspecting) {
                    inspectItemForWebPreview(item, kind);
                }
                return;
            }
            if (item.webPreviewEligible) {
                webPreviewBtn.setVisibility(View.VISIBLE);
                setAction(webPreviewBtn, webPreviewHint, true, null);
                if (item.webPreviewWarning != null && !item.webPreviewWarning.isEmpty()) {
                    webPreviewHint.setText(item.webPreviewWarning);
                    webPreviewHint.setVisibility(View.VISIBLE);
                }
            } else {
                webPreviewBtn.setVisibility(View.GONE);
                webPreviewHint.setVisibility(View.GONE);
            }
            return;
        }

        // ZIP_ARCHIVE
        if (!item.webPreviewChecked) {
            webPreviewBtn.setVisibility(View.GONE);
            webPreviewHint.setVisibility(View.GONE);
            if (!item.webPreviewInspecting) {
                inspectItemForWebPreview(item, kind);
            }
            return;
        }
        if (item.webPreviewEligible) {
            webPreviewBtn.setVisibility(View.VISIBLE);
            setAction(webPreviewBtn, webPreviewHint, true, null);
            if (item.webPreviewWarning != null && !item.webPreviewWarning.isEmpty()) {
                webPreviewHint.setText(item.webPreviewWarning);
                webPreviewHint.setVisibility(View.VISIBLE);
            }
        } else {
            webPreviewBtn.setVisibility(View.GONE);
            webPreviewHint.setVisibility(View.GONE);
        }
    }

    private void inspectItemForWebPreview(ItemState item, SharedWebPreviewHelper.CandidateKind kind) {
        ExecutorService worker = webPreviewExecutor;
        if (worker == null || cancelled) return;
        final int generation = loadGeneration;
        item.webPreviewInspecting = true;
        worker.execute(() -> {
            boolean eligible = false;
            boolean corrupt = false;
            String warning = null;
            try {
                if (!isCurrentLoad(generation)) return;
                if (kind == SharedWebPreviewHelper.CandidateKind.HTML_FILE) {
                    File readable = usableReadableFile(item);
                    if (readable != null) {
                        WebPreviewEligibilityChecker.EligibilityResult res =
                                WebPreviewEligibilityChecker.evaluate(readable);
                        eligible = res.eligible;
                        if (res.incompleteProject && res.report != null) {
                            warning = WebPreviewEligibilityChecker.buildWarningMessage(this, res.report);
                        }
                    } else {
                        eligible = true;
                    }
                } else if (kind == SharedWebPreviewHelper.CandidateKind.FOLDER) {
                    File dir = usableReadableDirectory(item);
                    if (dir != null && !WebPreviewEligibilityChecker.isProtectedStorageRoot(dir)) {
                        io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport report =
                                io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector.detectSync(dir);
                        eligible = report != null && report.isPreviewable();
                        if (eligible && report.status == DetectionStatus.PARTIALLY_SUPPORTED) {
                            warning = WebPreviewEligibilityChecker.buildWarningMessage(this, report);
                        }
                    }
                } else if (kind == SharedWebPreviewHelper.CandidateKind.ZIP_ARCHIVE) {
                    File readableZip = usableReadableFile(item);
                    if (readableZip != null) {
                        ArchiveProjectAnalyzer.ArchiveInspectionResult inspection =
                                ArchiveProjectAnalyzer.inspect(readableZip);
                        if (inspection.errorMessage != null && !inspection.overallReport.isPreviewable()) {
                            corrupt = true;
                            eligible = false;
                        } else if (inspection.overallReport.isPreviewable()
                                || (inspection.subProjects != null && !inspection.subProjects.isEmpty())) {
                            eligible = true;
                            if (inspection.overallReport.status == DetectionStatus.PARTIALLY_SUPPORTED) {
                                warning = WebPreviewEligibilityChecker.buildWarningMessage(
                                        this, inspection.overallReport);
                            }
                        }
                    } else if (item.uri != null) {
                        try (InputStream in = getContentResolver().openInputStream(item.uri)) {
                            ArchiveProjectAnalyzer.StreamCheckResult streamRes =
                                    SharedWebPreviewHelper.inspectZipStream(in);
                            eligible = streamRes == ArchiveProjectAnalyzer.StreamCheckResult.VALID_WEB_PROJECT;
                            corrupt = streamRes == ArchiveProjectAnalyzer.StreamCheckResult.CORRUPT_OR_UNREADABLE;
                        } catch (Exception e) {
                            corrupt = true;
                            eligible = false;
                        }
                    }
                }
            } catch (Exception e) {
                corrupt = (kind == SharedWebPreviewHelper.CandidateKind.ZIP_ARCHIVE);
            }

            final boolean finalEligible = eligible;
            final boolean finalCorrupt = corrupt;
            final String finalWarning = warning;
            AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
                if (!isCurrentLoad(generation)) return;
                item.webPreviewInspecting = false;
                item.webPreviewChecked = true;
                item.webPreviewEligible = finalEligible;
                item.webPreviewCorrupt = finalCorrupt;
                item.webPreviewWarning = finalWarning;
                if (item == current()) {
                    updateWebPreviewCapability();
                }
            });
        });
    }

    private void openWebPreview() {
        ItemState item = current();
        if (item == null) return;
        File resolvedEntry = usableResolvedEntry(item);
        SharedWebPreviewHelper.CandidateKind kind = SharedWebPreviewHelper.classifyCandidate(
                item.name, effectiveMime(item), resolvedEntry);

        if (kind == SharedWebPreviewHelper.CandidateKind.FOLDER) {
            File dir = usableReadableDirectory(item);
            if (dir != null) {
                WebPreviewActionHandler.openWithWebPreview(
                        this, dir, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, null);
            } else {
                feedback(getString(R.string.shared_entry_web_preview_permission_error));
            }
            return;
        }

        if (kind == SharedWebPreviewHelper.CandidateKind.ZIP_ARCHIVE && item.webPreviewCorrupt) {
            feedback(getString(R.string.wp_corrupt_archive));
            return;
        }

        if (kind != SharedWebPreviewHelper.CandidateKind.HTML_FILE
                && kind != SharedWebPreviewHelper.CandidateKind.ZIP_ARCHIVE) {
            feedback(getString(R.string.wp_unsupported_project_error));
            return;
        }

        File readableFile = usableReadableFile(item);
        if (readableFile != null) {
            WebPreviewActionHandler.openWithWebPreview(
                    this, readableFile, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, null);
        } else {
            String fallbackExt = kind == SharedWebPreviewHelper.CandidateKind.HTML_FILE ? ".html" : ".zip";
            stageTempCopy(item, fallbackExt, staged -> {
                if (cancelled || isFinishing() || isDestroyed()) return;
                WebPreviewActionHandler.openWithWebPreview(
                        this, staged, WebPreviewManager.ToolTarget.PROJECT_PREVIEW, null);
            });
        }
    }

    /**
     * Verifies this process can actually open {@code f} for reading. On Android 11+
     * FUSE (notably MIUI/HyperOS), {@code File.isFile()} and {@code File.canRead()}
     * may return true for another app's Android/data path even though opening fails
     * with EACCES.
     */
    private static boolean isDirectlyReadableFile(File f) {
        if (f == null) return false;
        try {
            if (!f.isFile()) return false;
            try (InputStream in = new FileInputStream(f)) {
                return true;
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    /** The resolved path, when it is a plain file this process can actually open. */
    private File usableResolvedPath(ItemState item) {
        if (item == null || item.resolved == null
                || item.resolved.path == null || item.resolved.inaccessible) {
            return null;
        }
        File f = new File(item.resolved.path);
        return isDirectlyReadableFile(f) ? f : null;
    }

    private interface StageConsumer {
        void accept(File staged);
    }

    /**
     * Copies the shared stream into a unique temp folder (so later operations
     * never pick up unrelated leftovers) and hands the file to {@code consumer}
     * on the UI thread.
     */
    private void stageTempCopy(ItemState item, StageConsumer consumer) {
        stageTempCopy(item, null, consumer);
    }

    private static boolean copyStreamToFile(InputStream in, File dst) throws IOException {
        if (in == null) return false;
        try (OutputStream os = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int read;
            while ((read = in.read(buf)) != -1) os.write(buf, 0, read);
        }
        return dst.isFile() && dst.length() > 0;
    }

    private void stageTempCopy(ItemState item, String requiredExtIfMissing, StageConsumer consumer) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Uri uri = item.uri;
        Future<?> future = AppExecutors.io().submit(() -> {
            File staged = null;
            try {
                File base = getExternalCacheDir() != null ? getExternalCacheDir() : getCacheDir();
                File dir = new File(base, "shared_entry_" + System.currentTimeMillis());
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("mkdirs failed");
                String name = (item.name != null && !item.name.isEmpty() ? item.name : "shared_file")
                        .replaceAll("[\\\\/:*?\"<>|]", "_");
                if (requiredExtIfMissing != null && SharedWebPreviewHelper.extensionOf(name) == null) {
                    name = name + requiredExtIfMissing;
                }
                staged = new File(dir, name);
                boolean copied = false;
                if (uri != null && !pm.isCancelling() && !cancelled) {
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        copied = copyStreamToFile(in, staged);
                    } catch (Exception ignored) {
                        copied = false;
                    }
                }
                if (!copied && !pm.isCancelling() && !cancelled && item.resolved != null && item.resolved.path != null
                        && !item.resolved.inaccessible && PrivilegeManager.Files.fileOpsOn(this)) {
                    File elevatedStaged = PrivilegeManager.Files.stageForRead(this, item.resolved.path);
                    if (elevatedStaged != null && elevatedStaged.isFile()) {
                        try (InputStream in = new FileInputStream(elevatedStaged)) {
                            copied = copyStreamToFile(in, staged);
                        }
                    }
                }
                if (!copied || pm.isCancelling() || cancelled) {
                    if (staged.exists()) staged.delete();
                    throw new IOException("empty copy");
                }
            } catch (Exception e) {
                if (staged != null && staged.exists()) staged.delete();
                staged = null;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            final File result = staged;
            AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
                if (cancelled || pm.isCancelling() || isFinishing() || isDestroyed()) {
                    if (result != null && result.exists()) result.delete();
                    return;
                }
                if (result != null && result.isFile()) {
                    consumer.accept(result);
                } else {
                    feedback(getString(R.string.shared_entry_stage_failed));
                }
            });
        });
        pm.bindFuture(future);
    }

    private void pickSaveFolder() {
        if (uris.isEmpty() && (sharedText == null || sharedText.isEmpty())) return;
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.DIR_SELECT;
            // Own last-path slot: reopen where the previous shared save went
            // (e.g. Download for work-profile transfers), not wherever some
            // unrelated picker in the app was last used.
            props.preferenceKey = "shared_entry_save";
            FilePickerDialog picker = new FilePickerDialog(this, props);
            picker.setTitle(getString(R.string.save_to_folder));
            picker.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                saveToFolder(new File(files[0]));
            });
            picker.show();
        } catch (Exception e) {
            feedback(Exceptions.briefMessage(e));
        }
    }

    private void saveToFolder(File dir) {
        List<Uri> copy = new ArrayList<>(uris);
        String text = sharedText;
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int done = 0;
            int total = copy.size() + ((text != null && !text.isEmpty() && copy.isEmpty()) ? 1 : 0);
            try {
                pm.setProgress(0, Math.max(total, 1));
                pm.setItems(0, Math.max(total, 1));
                int n = 0;
                for (Uri uri : copy) {
                    if (cancelled || pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    n++;
                    File dest = null;
                    boolean aborted = false;
                    try {
                        String name = displayName(uri, n).replaceAll("[\\\\/:*?\"<>|]", "_");
                        dest = uniqueDest(dir, name);
                        try (InputStream in = getContentResolver().openInputStream(uri);
                             OutputStream os = new FileOutputStream(dest)) {
                            if (in == null) continue;
                            byte[] buf = new byte[65536];
                            int read;
                            while ((read = in.read(buf)) != -1) {
                                if (cancelled || pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                                    aborted = true;
                                    break;
                                }
                                os.write(buf, 0, read);
                            }
                        }
                        if (aborted) {
                            if (dest.exists()) dest.delete();
                            break;
                        }
                        done++;
                    } catch (Exception ignored) {
                        if (dest != null && dest.exists() && (aborted || pm.isCancelling() || Thread.currentThread().isInterrupted())) {
                            dest.delete();
                        }
                    }
                    pm.setProgress(n, Math.max(total, 1));
                    pm.setItems(n, Math.max(total, 1));
                }
                if (!cancelled && !pm.isCancelling() && !Thread.currentThread().isInterrupted()
                        && copy.isEmpty() && text != null && !text.isEmpty()) {
                    try {
                        File dest = uniqueDest(dir, "shared_text.txt");
                        try (OutputStream os = new FileOutputStream(dest)) {
                            os.write(text.getBytes(StandardCharsets.UTF_8));
                        }
                        done++;
                        pm.setProgress(1, 1);
                        pm.setItems(1, 1);
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            int doneCount = done;
            int totalCount = Math.max(total, 1);
            AppExecutors.runOnUiIfAlive(SharedEntryActivity.this, () -> {
                if (cancelled) return;
                if (pm.isCancelling()) {
                    feedback(getString(R.string.op_cancelled));
                    return;
                }
                feedback(getString(R.string.saved_i_of_i_to_x, doneCount, totalCount, dir.getName()));
                finish();
            });
        });
        pm.bindFuture(future);
    }

    private File uniqueDest(File dir, String name) {
        File dest = new File(dir, name);
        int copy = 1;
        while (dest.exists()) {
            int dot = name.lastIndexOf('.');
            String base = dot > 0 ? name.substring(0, dot) : name;
            String ext = dot > 0 ? name.substring(dot) : "";
            dest = new File(dir, base + " (" + (++copy) + ")" + ext);
        }
        return dest;
    }

    // ------------------------------------------------------------ type helpers

    private ItemState findItem(Uri uri) {
        for (ItemState item : items) {
            if (uri.equals(item.uri)) return item;
        }
        return null;
    }

    private static boolean isImage(String mime, String ext) {
        if (mime != null && mime.toLowerCase(Locale.US).startsWith("image/")) return true;
        return ext != null && IMAGE_EXTS.contains(ext);
    }

    private static boolean isMedia(String mime, String ext) {
        if (mime != null) {
            String m = mime.toLowerCase(Locale.US);
            if (m.startsWith("video/") || m.startsWith("audio/")) return true;
            if (m.equals("application/ogg")) return true;
        }
        return ext != null && MEDIA_EXTS.contains(ext);
    }

    private static boolean isDexCompareFile(String mime, String ext) {
        if (mime != null && MimeUtil.MIME_DEX_COMPARE.equalsIgnoreCase(mime)) return true;
        return "mtcr".equals(ext) || "dexdiff".equals(ext);
    }

    private static boolean isArchive(String mime, String ext) {
        if (isDexCompareFile(mime, ext)) return false;
        if (mime != null && ARCHIVE_MIMES.contains(mime.toLowerCase(Locale.US))) return true;
        return ext != null && ARCHIVE_EXTS.contains(ext);
    }

    private static boolean isTextLike(String mime, String ext) {
        if (mime != null) {
            String m = mime.toLowerCase(Locale.US);
            if (m.startsWith("text/")) return true;
            if (m.equals("application/json") || m.equals("application/xml")
                    || m.equals("application/javascript") || m.equals("application/x-sh")
                    || m.equals("application/yaml") || m.endsWith("+xml")
                    || m.endsWith("+json")) return true;
            if (m.startsWith("image/") || m.startsWith("video/") || m.startsWith("audio/")) {
                return false;
            }
            // Unknown application/*: fall through to the extension check.
        }
        if (ext != null && !ext.isEmpty()) {
            if (TEXT_EXTS.contains(ext)) return true;
            if (IMAGE_EXTS.contains(ext)) return false;
            return true;
        }
        return true;
    }

    private static String extensionOf(String name) {
        if (name == null) return null;
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return null;
        String ext = name.substring(dot + 1).toLowerCase(Locale.US);
        int q = ext.indexOf('?');
        if (q >= 0) ext = ext.substring(0, q);
        return ext.isEmpty() ? null : ext;
    }

    private String guessName(Uri uri) {
        try {
            String last = uri.getLastPathSegment();
            if (last != null && !last.isEmpty()) {
                int slash = last.lastIndexOf('/');
                return slash >= 0 ? last.substring(slash + 1) : last;
            }
        } catch (Exception ignored) {
        }
        return getString(R.string.shared_entry_unknown);
    }

    private String displayName(Uri uri, int fallback) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String display = cursor.getString(idx);
                    if (display != null && !display.isEmpty()) return display;
                }
            }
        } catch (Exception ignored) {
        }
        ItemState match = findItem(uri);
        if (match != null && match.name != null && !match.name.isEmpty()) return match.name;
        String last = uri.getLastPathSegment();
        if (last != null && !last.isEmpty()) return last;
        return "shared_file_" + fallback;
    }

    private String guessMimeFromName(String name) {
        try {
            String ext = extensionOf(name);
            if (ext != null) {
                String mime = MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(ext);
                if (mime != null) return mime;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private FileIconSpec specFor(String mime, String name) {
        try {
            if (name != null && !name.isEmpty()) {
                FileIconSpec byExt = FileIconSpec.forPath(name, false);
                if (byExt != FileIconSpec.FILE) return byExt;
            }
            if (mime != null) {
                String m = mime.toLowerCase(Locale.US);
                if (m.startsWith("image/")) return FileIconSpec.IMAGE;
                if (m.startsWith("video/")) return FileIconSpec.VIDEO;
                if (m.startsWith("audio/")) return FileIconSpec.AUDIO;
                if ("application/pdf".equals(m)) return FileIconSpec.PDF;
                if ("application/vnd.android.package-archive".equals(m)) return FileIconSpec.APK;
                if (m.contains("zip") || m.contains("rar") || m.contains("7z") || m.contains("archive")) {
                    return FileIconSpec.ARCHIVE;
                }
                if (m.startsWith("text/")) return FileIconSpec.TEXT;
            }
        } catch (Exception ignored) {
        }
        return FileIconSpec.FILE;
    }
}
