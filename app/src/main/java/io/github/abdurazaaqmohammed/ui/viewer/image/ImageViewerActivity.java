package io.github.abdurazaaqmohammed.ui.viewer.image;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.exifinterface.media.ExifInterface;

import android.graphics.Matrix;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.format.DateFormat;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.files.EntryDialogs;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.svg.SvgVectorConverter;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.viewer.image.NinePatchEditorDialog;
import io.github.abdurazaaqmohammed.util.image.LivePhotoDetector;
import io.github.abdurazaaqmohammed.util.ninepatch.NinePatchPng;
import io.github.abdurazaaqmohammed.ui.viewer.ZoomableImageView;
import io.github.abdurazaaqmohammed.ui.viewer.ImageEditActivity;
import io.github.abdurazaaqmohammed.ui.viewer.ComicLayoutPlanner;
import io.github.abdurazaaqmohammed.ui.viewer.SvgRenderer;

public class ImageViewerActivity extends BaseActivity {

    private static final String PREFS_NAME = "image_viewer";
    private static final String PREF_COMIC_MODE = "comic_mode";
    private static final String PREF_COMIC_FIT_HEIGHT = "comic_fit_height";
    private static final String PREF_COMIC_SPACING_DP = "comic_spacing_dp";
    private static final int MAX_COMIC_SPACING_DP = 32;
    private static final String STATE_CURRENT_INDEX = "comic_current_index";
    private static final String STATE_ZOOM_STATE = "image_zoom_state";

    private RecyclerView pager;
    private TextView titleText, subtitleText, counterText;
    private CheckBox batchCheck;
    private ImagePagerAdapter pagerAdapter;
    private PagerSnapHelper snapHelper;
    private boolean comicMode;
    private boolean comicFitHeight;
    private int comicSpacingDp;
    private View btnComicOptions;
    private View btnLivePhoto;
    private VideoView liveVideoView;
    private boolean livePhotoPlaying;
    private boolean livePhotoPreparing;
    private File extractedLiveVideo;
    private static final LivePhotoDetector.Info NOT_LIVE_PHOTO = new LivePhotoDetector.Info(-1L, null, null);
    private final Map<String, LivePhotoDetector.Info> livePhotoCache = new ConcurrentHashMap<>();

    private static final int MAX_ZIP_CACHE_FILES = 24;
    private static final long MAX_ZIP_CACHE_BYTES = 48L * 1024L * 1024L;
    private static final long STALE_ZIP_DIR_MS = 24L * 60L * 60L * 1000L;

    private List<String> imagePaths;
    private List<String> zipEntryPaths;
    private List<String> zipEntryNames;
    private File archiveZipFile;
    private String archiveStartPath;
    private String archiveStartEntry;
    private String archiveOuterPath;
    private String archiveOuterEntry;
    private boolean archiveCanDeferDelete;
    private volatile File zipSessionDir;
    private final Object zipCacheLock = new Object();
    private final Object zipExtractLock = new Object();
    private final Map<String, String> zipPathToEntry = new ConcurrentHashMap<>();
    private final LinkedHashMap<String, Long> zipDiskLru = new LinkedHashMap<>(32, 0.75f, true);
    private long zipDiskBytes;
    private String stagedImagePath;
    private int currentIndex;
    private int pagerPage;
    // Page to restore after recreation, consumed by the async sibling scan.
    private int restoredIndex = -1;
    private float[] restoredZoom;
    private final Set<Integer> checkedPositions = new HashSet<>();
    private final Map<String, int[]> imageDims = new ConcurrentHashMap<>();
    private final AtomicInteger imageCacheEpoch = new AtomicInteger();

    interface PageProvider {
        int getPage();
    }

    static class ZoomPagerLayoutManager extends LinearLayoutManager {
        private RecyclerView attachedPager;
        private PageProvider pageProvider;

        ZoomPagerLayoutManager(Context context) {
            super(context, LinearLayoutManager.HORIZONTAL, false);
        }

        void bind(RecyclerView pager, PageProvider provider) {
            attachedPager = pager;
            pageProvider = provider;
        }

        @Override
        public boolean canScrollHorizontally() {
            try {
                if (attachedPager != null && pageProvider != null) {
                    RecyclerView.ViewHolder holder =
                            attachedPager.findViewHolderForAdapterPosition(pageProvider.getPage());
                    if (holder instanceof ImagePagerAdapter.ViewHolder) {
                        ZoomableImageView image = ((ImagePagerAdapter.ViewHolder) holder).imageView;
                        if (image != null && image.getCurrentScale() > 1.01f) return false;
                    }
                }
            } catch (Exception ignored) {
            }
            return super.canScrollHorizontally();
        }
    }

    public static void open(Activity activity, String filePath) {
        Intent intent = new Intent(activity, ImageViewerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("image_path", filePath);
        activity.startActivity(intent);
    }

    public static void open(Activity activity, String filePath, File zipFile, String zipEntryPath) {
        open(activity, filePath, zipFile, zipEntryPath, null, null);
    }

    public static void open(Activity activity, String filePath, File zipFile, String zipEntryPath,
                            @Nullable String outerZipPath, @Nullable String outerEntryPath) {
        Intent intent = new Intent(activity, ImageViewerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("image_path", filePath);
        if (zipFile != null) intent.putExtra("zip_path", zipFile.getAbsolutePath());
        if (zipEntryPath != null) intent.putExtra("zip_entry", zipEntryPath);
        if (outerZipPath != null) intent.putExtra("outer_zip_path", outerZipPath);
        if (outerEntryPath != null) intent.putExtra("outer_zip_entry", outerEntryPath);
        activity.startActivity(intent);
    }
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_image_viewer);

        pager = findViewById(R.id.pager);
        titleText = findViewById(R.id.titleText);
        subtitleText = findViewById(R.id.subtitleText);
        counterText = findViewById(R.id.counterText);
        batchCheck = findViewById(R.id.batchCheck);
        View btnShare = findViewById(R.id.btnShare);
        View btnOpenWith = findViewById(R.id.btnOpenWith);
        View btnBack = findViewById(R.id.btnBack);
        View btnInfo = findViewById(R.id.btnInfo);

        findViewById(R.id.btnDelete).setOnClickListener(v -> {
            if (archiveZipFile != null) {
                if (archiveCanDeferDelete) {
                    confirmDeferredArchiveDelete();
                }
                return;
            }
            boolean multi = batchCheck.isChecked() && !checkedPositions.isEmpty();
            List<File> targets = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            if (multi) {
                for (int p : checkedPositions) {
                    if (p < 0 || p >= imagePaths.size()) continue;
                    String s = imagePaths.get(p);
                    targets.add(new File(s));
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(s.substring(s.lastIndexOf(File.separatorChar) + 1));
                }
            } else if (currentIndex >= 0 && currentIndex < imagePaths.size()) {
                String currPath = imagePaths.get(currentIndex);
                targets.add(new File(currPath));
                sb.append(currPath.substring(currPath.lastIndexOf(File.separatorChar) + 1));
            }
            if (targets.isEmpty()) return;
            EntryDialogs.confirmDeletePlainFiles(this, targets, sb.toString(),
                    this::onImagesDeleted);
        });

        String startPath = getIntent().getStringExtra("image_path");
        if (startPath == null || !new File(startPath).exists()) {
            finish();
            return;
        }
        String zipPath = getIntent().getStringExtra("zip_path");
        String zipEntry = getIntent().getStringExtra("zip_entry");
        if (zipPath != null && zipEntry != null) {
            archiveZipFile = new File(zipPath);
            archiveStartPath = startPath;
            archiveStartEntry = zipEntry;
            archiveOuterPath = getIntent().getStringExtra("outer_zip_path");
            archiveOuterEntry = getIntent().getStringExtra("outer_zip_entry");
            archiveCanDeferDelete = ArchiveStagingStore.shouldStage(this, archiveZipFile);
            File session = new File(getCacheDir(),
                    "viewer_zip_" + System.currentTimeMillis() + "_" + System.identityHashCode(this));
            //noinspection ResultOfMethodCallIgnored
            session.mkdirs();
            zipSessionDir = session;
            pruneOldZipSessionsAsync(getCacheDir(), session);
            zipPathToEntry.put(startPath, zipEntry);
        }
        if (PrivilegeManager.Staging.isStagingPath(this, startPath)) {
            stagedImagePath = startPath;
            if (!archiveCanDeferDelete) {
                View btnDelete = findViewById(R.id.btnDelete);
                if (btnDelete != null) btnDelete.setVisibility(View.GONE);
            }
        }
        if (archiveZipFile != null && !archiveCanDeferDelete) {
            // Non-staged archives stay read-only in the viewer.
            View btnDelete = findViewById(R.id.btnDelete);
            if (btnDelete != null) btnDelete.setVisibility(View.GONE);
        }

        imagePaths = new ArrayList<>();
        imagePaths.add(startPath);
        if (archiveZipFile != null) {
            zipEntryPaths = new ArrayList<>();
            zipEntryPaths.add(archiveStartEntry);
            zipEntryNames = new ArrayList<>();
            zipEntryNames.add(entryBaseName(archiveStartEntry));
        }
        currentIndex = 0;
        if (savedInstanceState != null) {
            restoredIndex = savedInstanceState.getInt(STATE_CURRENT_INDEX, -1);
            if (restoredIndex >= 0) currentIndex = restoredIndex;
            restoredZoom = savedInstanceState.getFloatArray(STATE_ZOOM_STATE);
        }

        btnBack.setOnClickListener(v -> finish());
        btnInfo.setOnClickListener(v -> showProperties(currentIndex));
        titleText.setOnClickListener(v -> showProperties(currentIndex));
        subtitleText.setOnClickListener(v -> showProperties(currentIndex));

        btnShare.setOnClickListener(v -> {
            if (batchCheck.isChecked() && !checkedPositions.isEmpty()) {
                shareImages(new ArrayList<>(checkedPositions));
            } else {
                shareImage(currentIndex);
            }
        });

        btnOpenWith.setOnClickListener(v -> {
            if (batchCheck.isChecked() && !checkedPositions.isEmpty()) {
                openWithImages(new ArrayList<>(checkedPositions));
            } else {
                openWithImage(currentIndex);
            }
        });

        batchCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!isChecked) checkedPositions.clear();
        });

        pager.setItemAnimator(null);
        snapHelper = new PagerSnapHelper();
        snapHelper.attachToRecyclerView(pager);

        ZoomPagerLayoutManager pagerLayout = new ZoomPagerLayoutManager(this);
        pager.setLayoutManager(pagerLayout);
        pagerAdapter = new ImagePagerAdapter(imagePaths, imageDims, imageCacheEpoch,
                this::ensureZipPageReady,
                pos -> {
                    if (currentIndex == pos) updateForPosition(pos);
                });
        pagerAdapter.restoredIndex = restoredIndex;
        pagerAdapter.restoredZoom = restoredZoom;
        pager.setAdapter(pagerAdapter);
        pager.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                                       @NonNull RecyclerView parent,
                                       @NonNull RecyclerView.State state) {
                if (comicMode && comicSpacingDp > 0) {
                    outRect.bottom = Math.round(comicSpacingDp * getResources()
                            .getDisplayMetrics().density);
                }
            }
        });
        pagerLayout.bind(pager, () -> pagerPage);
        pager.scrollToPosition(currentIndex);
        pagerPage = currentIndex;
        findViewById(R.id.btnEdit).setOnClickListener(v -> showEditMenu(currentIndex));

        findViewById(R.id.btnReadingMode).setOnClickListener(v -> {
            applyReadingMode(!comicMode);
            showError(getString(comicMode
                    ? R.string.reading_mode_comic
                    : R.string.reading_mode_switched_paged));
        });
        btnComicOptions = findViewById(R.id.btnComicOptions);
        btnComicOptions.setOnClickListener(v -> showComicOptions());
        btnLivePhoto = findViewById(R.id.btnLivePhoto);
        liveVideoView = findViewById(R.id.liveVideoView);
        if (btnLivePhoto != null) {
            btnLivePhoto.setOnClickListener(v -> toggleLivePhotoPlayback());
        }
        if (liveVideoView != null) {
            liveVideoView.setOnClickListener(v -> stopLivePhoto());
            liveVideoView.setOnCompletionListener(mp -> stopLivePhoto());
            liveVideoView.setOnErrorListener((mp, what, extra) -> {
                stopLivePhoto();
                showError(getString(R.string.live_photo_failed));
                return true;
            });
        }

        pager.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                pagerPage = getCurrentPage();
                if (comicMode && pagerPage >= 0 && pagerPage != currentIndex) {
                    updateForPosition(pagerPage);
                }
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    int page = getCurrentPage();
                    if (page >= 0) updateForPosition(page);
                }
            }
        });

        updateForPosition(currentIndex);
        SharedPreferences viewerPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        comicFitHeight = viewerPrefs.getBoolean(PREF_COMIC_FIT_HEIGHT, false);
        comicSpacingDp = viewerPrefs.getInt(PREF_COMIC_SPACING_DP, 0);
        applyReadingMode(viewerPrefs.getBoolean(PREF_COMIC_MODE, false));
        loadImagePathsAsync(new File(startPath));
    }

    /**
     * Switches between the horizontal pager and continuous vertical scrolling.
     * The current page is kept on screen across the switch.
     */
    private void applyReadingMode(boolean comic) {
        int page = getCurrentPage();
        if (page >= 0) currentIndex = page;
        comicMode = comic;
        if (comic) {
            if (snapHelper != null) snapHelper.attachToRecyclerView(null);
            pager.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        } else {
            ZoomPagerLayoutManager layout = new ZoomPagerLayoutManager(this);
            layout.bind(pager, () -> pagerPage);
            pager.setLayoutManager(layout);
            if (snapHelper != null) snapHelper.attachToRecyclerView(pager);
        }
        pagerAdapter.setComicMode(comic);
        pagerAdapter.setComicFitHeight(comicFitHeight);
        pagerAdapter.notifyDataSetChanged();
        pager.invalidateItemDecorations();
        pager.scrollToPosition(currentIndex);
        pagerPage = currentIndex;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_COMIC_MODE, comic).apply();
        View btn = findViewById(R.id.btnReadingMode);
        if (btn != null) {
            btn.setSelected(comic);
            btn.setAlpha(comic ? 1f : 0.55f);
            btn.setContentDescription(getString(comic
                    ? R.string.reading_mode_comic
                    : R.string.reading_mode_paged));
        }
        if (btnComicOptions != null) {
            btnComicOptions.setVisibility(comic ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * Continuous-mode options: fit width vs fit height and the gap between
     * pages. Changes apply immediately and persist for the next viewer open.
     */
    private void showComicOptions() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context context = builder.getContext();
        int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(pad, pad / 2, pad, 0);

        TextView hint = smallLabel(context);
        hint.setText(R.string.comic_options_hint);
        body.addView(hint);

        MaterialButtonToggleGroup fitGroup = new MaterialButtonToggleGroup(context);
        fitGroup.setId(View.generateViewId());
        hint.setLabelFor(fitGroup.getId());
        fitGroup.setSingleSelection(true);
        fitGroup.setSelectionRequired(true);
        MaterialButton fitWidth = UiButtons.create(context, R.string.comic_fit_width,
                UiButtons.Variant.OUTLINED);
        AppFont.applyTo(fitWidth);
        fitWidth.setId(View.generateViewId());
        MaterialButton fitHeight = UiButtons.create(context, R.string.comic_fit_height,
                UiButtons.Variant.OUTLINED);
        AppFont.applyTo(fitHeight);
        fitHeight.setId(View.generateViewId());
        fitGroup.addView(fitWidth);
        fitGroup.addView(fitHeight);
        fitGroup.check(comicFitHeight ? fitHeight.getId() : fitWidth.getId());
        LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        groupParams.topMargin = pad / 2;
        body.addView(fitGroup, groupParams);

        TextView spacingLabel = smallLabel(context);
        spacingLabel.setPadding(0, pad, 0, 0);
        final Slider[] spacingHolder = new Slider[1];
        Runnable updateSpacingLabel = () -> {
            String label = context.getString(R.string.comic_spacing_value, comicSpacingDp);
            spacingLabel.setText(label);
            if (spacingHolder[0] != null) spacingHolder[0].setContentDescription(label);
        };
        body.addView(spacingLabel);

        Slider spacing = MpFields.integerSlider(context, 0, MAX_COMIC_SPACING_DP,
                comicSpacingDp, value -> {
                    comicSpacingDp = value;
                    updateSpacingLabel.run();
                    applyComicOptions();
                });
        spacing.setId(View.generateViewId());
        spacing.setMinimumHeight(UiButtons.dp(context, 48));
        spacingLabel.setLabelFor(spacing.getId());
        spacingHolder[0] = spacing;
        updateSpacingLabel.run();
        body.addView(spacing, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        fitGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            comicFitHeight = checkedId == fitHeight.getId();
            applyComicOptions();
        });

        NestedScrollView scroll = boundedScroll(context, body);

        int backgroundInset = Extensions.dp2px(context, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = DialogUtil.showHorizontal(builder.setTitle(R.string.comic_options)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null));
        applyChrome(dialog);
    }

    /**
     * Bounded-scroll precedent (48dp minimum viewport, 55% cap): AppCompat
     * replaces custom-view LayoutParams during attachment, so measurement
     * is bounded instead, respecting the space left by title/actions.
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
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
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

    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void applyComicOptions() {
        int page = comicMode ? getCurrentPage() : -1;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_COMIC_FIT_HEIGHT, comicFitHeight)
                .putInt(PREF_COMIC_SPACING_DP, comicSpacingDp)
                .apply();
        if (pagerAdapter == null) return;
        pagerAdapter.setComicFitHeight(comicFitHeight);
        pagerAdapter.notifyDataSetChanged();
        pager.invalidateItemDecorations();
        if (comicMode && page >= 0) {
            pager.post(() -> pager.scrollToPosition(page));
        }
    }

    private static String entryBaseName(String entryPath) {
        if (entryPath == null) return "";
        int s = entryPath.lastIndexOf('/');
        return s >= 0 ? entryPath.substring(s + 1) : entryPath;
    }

    private void pruneOldZipSessionsAsync(File cacheDir, File keep) {
        AppExecutors.io().execute(() -> {
            File[] children = cacheDir.listFiles();
            if (children == null) return;
            long cutoff = System.currentTimeMillis() - STALE_ZIP_DIR_MS;
            for (File child : children) {
                if (!child.isDirectory() || child.equals(keep)) continue;
                if (!child.getName().startsWith("viewer_zip_")) continue;
                if (child.lastModified() >= cutoff) continue;
                FileUtils.deleteTree(child, null);
            }
        });
    }

    private boolean ensureZipPageReady(String path, int position) {
        if (archiveZipFile == null) return true;
        File out = new File(path);
        if (path.equals(archiveStartPath)) {
            return out.isFile() && out.length() > 0;
        }
        String entryPath = zipPathToEntry.get(path);
        if (entryPath == null) {
            return out.isFile() && out.length() > 0;
        }
        synchronized (zipCacheLock) {
            if (out.isFile() && out.length() > 0) {
                // Touch entry in access-ordered LRU map so recent swipes stay cached.
                long len = out.length();
                Long prev = zipDiskLru.put(path, len);
                if (prev == null) zipDiskBytes += len;
                return true;
            }
            zipDiskLru.remove(path);
        }
        File sessionDir = zipSessionDir;
        if (sessionDir == null || (!sessionDir.isDirectory() && !sessionDir.mkdirs())) {
            return false;
        }
        File tmp = new File(sessionDir, out.getName() + ".part");
        boolean extracted = false;
        synchronized (zipExtractLock) {
            if (zipSessionDir == null || isFinishing() || isDestroyed()) {
                return false;
            }
            if (out.isFile() && out.length() > 0) {
                extracted = true;
            } else {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                try {
                    ArchiveBrowseUtil.extractEntry(archiveZipFile, entryPath, tmp,
                            ArchiveBrowseUtil.getCachedPassword(archiveZipFile));
                    if (tmp.isFile() && tmp.length() > 0) {
                        if (out.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            out.delete();
                        }
                        extracted = tmp.renameTo(out);
                    }
                } catch (Exception ignored) {
                    extracted = false;
                } finally {
                    if (!extracted) {
                        //noinspection ResultOfMethodCallIgnored
                        tmp.delete();
                    }
                }
            }
        }
        if (!extracted) return false;
        long len = out.length();
        Set<String> protectedPaths = new HashSet<>();
        int center = currentIndex >= 0 ? currentIndex : position;
        for (int idx = Math.max(0, center - 1); idx <= Math.min(imagePaths.size() - 1, center + 1); idx++) {
            try {
                protectedPaths.add(imagePaths.get(idx));
            } catch (IndexOutOfBoundsException ignored) {
            }
        }
        protectedPaths.add(path);
        synchronized (zipCacheLock) {
            Long prev = zipDiskLru.put(path, len);
            zipDiskBytes += len - (prev != null ? prev : 0L);
            evictZipCacheLocked(protectedPaths);
        }
        return true;
    }

    private void evictZipCacheLocked(Set<String> protectedPaths) {
        if (zipDiskLru.size() <= MAX_ZIP_CACHE_FILES && zipDiskBytes <= MAX_ZIP_CACHE_BYTES) return;
        Iterator<Map.Entry<String, Long>> it = zipDiskLru.entrySet().iterator();
        while (it.hasNext()
                && (zipDiskLru.size() > MAX_ZIP_CACHE_FILES || zipDiskBytes > MAX_ZIP_CACHE_BYTES)) {
            Map.Entry<String, Long> e = it.next();
            String cachedPath = e.getKey();
            if (protectedPaths.contains(cachedPath) || cachedPath.equals(archiveStartPath)) continue;
            long size = e.getValue() != null ? e.getValue() : 0L;
            it.remove();
            zipDiskBytes = Math.max(0L, zipDiskBytes - size);
            //noinspection ResultOfMethodCallIgnored
            new File(cachedPath).delete();
        }
    }

    private void confirmDeferredArchiveDelete() {
        if (archiveZipFile == null || zipEntryPaths == null || zipEntryNames == null) return;
        boolean multi = batchCheck.isChecked() && !checkedPositions.isEmpty();
        List<Integer> selected = new ArrayList<>();
        if (multi) {
            for (int p : checkedPositions) {
                if (p >= 0 && p < imagePaths.size() && p < zipEntryPaths.size()) selected.add(p);
            }
        } else if (currentIndex >= 0 && currentIndex < imagePaths.size() && currentIndex < zipEntryPaths.size()) {
            selected.add(currentIndex);
        }
        if (selected.isEmpty()) return;
        List<String> entryPaths = new ArrayList<>(selected.size());
        List<File> filesToRemove = new ArrayList<>(selected.size());
        StringBuilder sb = new StringBuilder();
        for (int p : selected) {
            entryPaths.add(zipEntryPaths.get(p));
            filesToRemove.add(new File(imagePaths.get(p)));
            if (sb.length() > 0) sb.append(", ");
            sb.append(p < zipEntryNames.size() ? zipEntryNames.get(p) : entryBaseName(zipEntryPaths.get(p)));
        }
        Runnable stageAction = () -> AppExecutors.io().execute(() -> {
            try {
                ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                        getCacheDir(), archiveZipFile, archiveOuterPath, archiveOuterEntry);
                for (String ep : entryPaths) {
                    session.stageDelete(ep, false);
                }
                int pending = session.pendingCount();
                for (File f : filesToRemove) {
                    String path = f.getAbsolutePath();
                    zipPathToEntry.remove(path);
                    synchronized (zipCacheLock) {
                        Long removedBytes = zipDiskLru.remove(path);
                        if (removedBytes != null) {
                            zipDiskBytes = Math.max(0L, zipDiskBytes - removedBytes);
                        }
                    }
                    if (!path.equals(archiveStartPath)) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
                AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                    for (File f : filesToRemove) {
                        if (pagerAdapter != null) pagerAdapter.invalidate(f.getAbsolutePath());
                    }
                    onImagesDeleted(filesToRemove);
                    if (!isFinishing() && pending > 0) {
                        MpFeedback.show(ImageViewerActivity.this,
                                getString(R.string.archive_staged_notice, pending),
                                findViewById(R.id.bottomBar));
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ImageViewerActivity.this,
                        () -> new ErrorUtil(ImageViewerActivity.this).showError(e));
            }
        });
        if (!UiPrefs.confirmDelete(this)) {
            stageAction.run();
            return;
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.warning)
                .setMessage(getString(R.string.confirm_delete_f, sb))
                .setPositiveButton(R.string.yes, (d, w) -> stageAction.run())
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void loadZipSiblingPathsAsync(File zipFile, String entryPath, String startPath) {
        AppExecutors.io().execute(() -> {
            List<ArchiveBrowseUtil.RawEntry> entries;
            try {
                entries = ArchiveBrowseUtil.listEntries(zipFile,
                        ArchiveBrowseUtil.getCachedPassword(zipFile));
                ArchiveStagingSession session = ArchiveStagingStore.getSession(zipFile);
                if (session != null) {
                    entries = ArchiveStagingStore.applyOverlay(session, entries);
                }
            } catch (Exception e) {
                return;
            }
            int slash = entryPath.lastIndexOf('/');
            String parent = slash >= 0 ? entryPath.substring(0, slash) : "";
            File sessionDir = zipSessionDir;
            if (sessionDir == null) return;
            List<String> paths = new ArrayList<>();
            List<String> entryList = new ArrayList<>();
            List<String> names = new ArrayList<>();
            int idx = -1;
            int seq = 0;
            for (ArchiveBrowseUtil.RawEntry re : entries) {
                if (re.isDirectory()) continue;
                String p = re.path();
                int s = p.lastIndexOf('/');
                String entryParent = s >= 0 ? p.substring(0, s) : "";
                if (!entryParent.equals(parent)) continue;
                String base = s >= 0 ? p.substring(s + 1) : p;
                if (!FileUtils.isImageFile(base) && !p.equals(entryPath)) continue;
                if (p.equals(entryPath)) {
                    idx = paths.size();
                    paths.add(startPath);
                    entryList.add(p);
                    names.add(base);
                    zipPathToEntry.put(startPath, p);
                } else {
                    // Reserve deterministic cache paths without extracting upfront;
                    // pages extract lazily on swipe and stay in the bounded LRU cache.
                    String safe = String.format(Locale.ROOT, "%04d_%x_%s", seq++,
                            p.hashCode(), base.replaceAll("[^a-zA-Z0-9._-]", "_"));
                    File out = new File(sessionDir, safe);
                    String outPath = out.getAbsolutePath();
                    paths.add(outPath);
                    entryList.add(p);
                    names.add(base);
                    zipPathToEntry.put(outPath, p);
                }
            }
            if (idx < 0 || paths.size() <= 1) return;
            final int index = idx;
            AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                if (imagePaths == null || imagePaths.size() > 1) return;
                imagePaths.clear();
                imagePaths.addAll(paths);
                zipEntryPaths = new ArrayList<>(entryList);
                zipEntryNames = new ArrayList<>(names);
                currentIndex = index;
                pagerPage = index;
                if (restoredIndex >= 0) {
                    currentIndex = Math.min(restoredIndex, paths.size() - 1);
                    restoredIndex = -1;
                }
                pagerAdapter.notifyDataSetChanged();
                pager.scrollToPosition(currentIndex);
                pagerPage = currentIndex;
                updateForPosition(currentIndex);
            });
        });
    }

    private void loadImagePathsAsync(File startFile) {
        if (archiveZipFile != null && archiveStartEntry != null) {
            loadZipSiblingPathsAsync(archiveZipFile, archiveStartEntry, startFile.getAbsolutePath());
            return;
        }
        if (PrivilegeManager.Staging.isStagingFile(this, startFile)) return;
        AppExecutors.io().execute(() -> {
            List<String> scanned = new ArrayList<>();
            File dir = startFile.getParentFile();
            String startPath = startFile.getAbsolutePath();
            if (dir != null && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile() && (FileUtils.isImageFile(f.getName()) || f.getAbsolutePath().equals(startPath))) {
                            scanned.add(f.getAbsolutePath());
                        }
                    }
                }
            }
            if (!scanned.contains(startPath)) {
                scanned.add(startPath);
            }
            if (scanned.size() <= 1) return;
            AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                if (imagePaths == null || imagePaths.size() > 1) return;
                imagePaths.clear();
                imagePaths.addAll(scanned);
                int idx = imagePaths.indexOf(startPath);
                if (idx < 0) idx = 0;
                if (restoredIndex >= 0) {
                    idx = Math.min(restoredIndex, scanned.size() - 1);
                    restoredIndex = -1;
                }
                currentIndex = idx;
                pagerPage = idx;
                pagerAdapter.notifyDataSetChanged();
                pager.scrollToPosition(idx);
                updateForPosition(idx);
            });
        });
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        int page = comicMode ? getCurrentPage() : -1;
        super.onConfigurationChanged(newConfig);
        if (comicMode && page >= 0 && pagerAdapter != null) {
            // Row heights are derived from the viewport. After the rotation the
            // rows have different heights, so pin the page that was on screen.
            pager.post(() -> pager.scrollToPosition(page));
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Recreation (theme change etc.) must reopen on the page being read;
        // the comic scroll position is not derivable elsewhere (آ§8.101).
        int page = comicMode ? getCurrentPage() : currentIndex;
        outState.putInt(STATE_CURRENT_INDEX, page >= 0 ? page : currentIndex);
        if (!comicMode && pager != null) {
            RecyclerView.ViewHolder holder =
                    pager.findViewHolderForAdapterPosition(currentIndex);
            if (holder instanceof ImagePagerAdapter.ViewHolder imageHolder) {
                outState.putFloatArray(STATE_ZOOM_STATE, imageHolder.imageView.saveZoomState());
            }
        }
    }

    @Override
    protected void onPause() {
        stopLivePhoto();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopLivePhoto();
        if (isFinishing() && extractedLiveVideo != null) {
            try {
                //noinspection ResultOfMethodCallIgnored
                extractedLiveVideo.delete();
            } catch (Exception ignored) {
            }
            extractedLiveVideo = null;
        }
        if (isFinishing() && stagedImagePath != null) {
            final File stagedFile = new File(stagedImagePath);
            final Context appCtx = getApplicationContext();
            AppExecutors.io().execute(() -> {
                try {
                    if (PrivilegeManager.Staging.isStagingFile(appCtx, stagedFile)) {
                        //noinspection ResultOfMethodCallIgnored
                        stagedFile.delete();
                    }
                } catch (Exception ignored) {
                }
            });
        }
        if (isFinishing() && zipSessionDir != null) {
            final File dir = zipSessionDir;
            zipSessionDir = null;
            AppExecutors.io().execute(() -> {
                synchronized (zipExtractLock) {
                    FileUtils.deleteTree(dir, null);
                }
            });
        }
        super.onDestroy();
    }

    private int getCurrentPage() {
        LinearLayoutManager lm = (LinearLayoutManager) pager.getLayoutManager();
        if (lm == null) return currentIndex;
        int first = lm.findFirstVisibleItemPosition();
        int last = lm.findLastVisibleItemPosition();
        if (first == RecyclerView.NO_POSITION) return currentIndex;
        if (first == last) return first;
        if (lm.getOrientation() == LinearLayoutManager.VERTICAL) {
            int mid = pager.getHeight() / 2;
            for (int i = first; i <= last; i++) {
                View view = lm.findViewByPosition(i);
                if (view != null && view.getTop() <= mid && view.getBottom() > mid) return i;
            }
            return first;
        }
        View firstView = lm.findViewByPosition(first);
        View lastView = lm.findViewByPosition(last);
        if (firstView == null || lastView == null) return currentIndex;
        int mid = pager.getWidth() / 2;
        int firstCenter = (int) (firstView.getX() + firstView.getWidth() / 2f);
        int lastCenter = (int) (lastView.getX() + lastView.getWidth() / 2f);
        return Math.abs(firstCenter - mid) < Math.abs(lastCenter - mid) ? first : last;
    }

    private static String logicalPathFor(String path) {
        try {
            String origin = PrivilegeManager.Staging.originOf(path);
            if (origin != null && origin.startsWith("/")) return origin;
        } catch (Exception ignored) {
        }
        return path;
    }

    private void updateForPosition(int pos) {
        if (pos < 0 || pos >= imagePaths.size()) return;
        currentIndex = pos;
        String path = imagePaths.get(pos);
        String displayPath = logicalPathFor(path);
        File file = new File(path);
        File displayFile = new File(displayPath);
        if (zipEntryNames != null && pos >= 0 && pos < zipEntryNames.size()) {
            titleText.setText(zipEntryNames.get(pos));
        } else {
            titleText.setText(displayFile.getName());
        }
        counterText.setText((pos + 1) + "/" + imagePaths.size());

        String modDate = "";
        long modified = file.lastModified();
        if (!displayPath.equals(path)) {
            long elevated = PrivilegeManager.Files.getMtime(this, displayPath);
            if (elevated > 0) modified = elevated;
        }
        if (modified > 0) {
            modDate = DateFormat.getDateFormat(this).format(new Date(modified));
        }

        int[] dims = imageDims.get(path);
        if (dims != null) {
            String resolution = dims[0] > 0 && dims[1] > 0 ? dims[0] + "x" + dims[1] : "";
            subtitleText.setText(modDate + (resolution.isEmpty() ? "" : "  " + resolution));
        } else {
            subtitleText.setText(modDate);
            if (file.isFile()) {
                final String requestedPath = path;
                AppExecutors.io().execute(() -> {
                    int[] loaded = readImageDims(requestedPath);
                    imageDims.put(requestedPath, loaded != null ? loaded : new int[]{0, 0});
                    AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                        if (currentIndex >= 0 && currentIndex < imagePaths.size()
                                && imagePaths.get(currentIndex).equals(requestedPath)) {
                            updateForPosition(currentIndex);
                        }
                    });
                });
            }
        }

        boolean checked = checkedPositions.contains(pos);
        batchCheck.setOnCheckedChangeListener(null);
        batchCheck.setChecked(checked);
        batchCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) checkedPositions.add(pos);
            else checkedPositions.remove(pos);
        });

        updateLivePhotoButton(path);
    }

    private void updateLivePhotoButton(String path) {
        if (btnLivePhoto == null) return;
        stopLivePhoto();
        LivePhotoDetector.Info cached = livePhotoCache.get(path);
        if (cached != null) {
            btnLivePhoto.setVisibility(cached != NOT_LIVE_PHOTO ? View.VISIBLE : View.GONE);
            return;
        }
        if (!new File(path).isFile()) {
            btnLivePhoto.setVisibility(View.GONE);
            return;
        }
        btnLivePhoto.setVisibility(View.GONE);
        final String requestedPath = path;
        AppExecutors.io().execute(() -> {
            LivePhotoDetector.Info detected = LivePhotoDetector.detect(new File(requestedPath));
            livePhotoCache.put(requestedPath, detected != null ? detected : NOT_LIVE_PHOTO);
            AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                if (currentIndex >= 0 && currentIndex < imagePaths.size()
                        && imagePaths.get(currentIndex).equals(requestedPath)) {
                    btnLivePhoto.setVisibility(detected != null ? View.VISIBLE : View.GONE);
                }
            });
        });
    }

    private void toggleLivePhotoPlayback() {
        if (livePhotoPlaying) {
            stopLivePhoto();
            return;
        }
        if (livePhotoPreparing) return;
        if (currentIndex < 0 || currentIndex >= imagePaths.size() || liveVideoView == null) return;
        final String path = imagePaths.get(currentIndex);
        LivePhotoDetector.Info info = livePhotoCache.get(path);
        if (info == null || info == NOT_LIVE_PHOTO) return;
        if (info.isSidecar()) {
            startLiveVideo(info.sidecarFile);
            return;
        }
        final File srcFile = new File(path);
        livePhotoPreparing = true;
        AppExecutors.io().execute(() -> {
            try {
                File cacheDir = new File(getCacheDir(), "live_photo_cache");
                String ext = "video/quicktime".equals(info.mime) ? ".mov" : ".mp4";
                File out = new File(cacheDir, Math.abs(path.hashCode()) + ext);
                LivePhotoDetector.extractEmbeddedVideo(srcFile, info, out);
                AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                    livePhotoPreparing = false;
                    if (currentIndex >= 0 && currentIndex < imagePaths.size()
                            && imagePaths.get(currentIndex).equals(path)) {
                        if (extractedLiveVideo != null && !extractedLiveVideo.equals(out)) {
                            //noinspection ResultOfMethodCallIgnored
                            extractedLiveVideo.delete();
                        }
                        extractedLiveVideo = out;
                        startLiveVideo(out);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ImageViewerActivity.this, () -> {
                    livePhotoPreparing = false;
                    showError(getString(R.string.live_photo_failed));
                });
            }
        });
    }

    private void startLiveVideo(File videoFile) {
        if (liveVideoView == null || videoFile == null || !videoFile.isFile()) return;
        livePhotoPlaying = true;
        if (btnLivePhoto != null) {
            btnLivePhoto.setContentDescription(getString(R.string.live_photo_stop));
        }
        pager.setVisibility(View.INVISIBLE);
        liveVideoView.setVisibility(View.VISIBLE);
        liveVideoView.setVideoPath(videoFile.getAbsolutePath());
        liveVideoView.start();
    }

    private void stopLivePhoto() {
        livePhotoPreparing = false;
        if (liveVideoView != null) {
            try {
                liveVideoView.stopPlayback();
            } catch (Exception ignored) {
            }
            liveVideoView.setVisibility(View.GONE);
        }
        if (pager != null && pager.getVisibility() != View.VISIBLE) {
            pager.setVisibility(View.VISIBLE);
        }
        livePhotoPlaying = false;
        if (btnLivePhoto != null) {
            btnLivePhoto.setContentDescription(getString(R.string.live_photo_play));
        }
    }

    private void showProperties(int pos) {
        if (pos < 0 || pos >= imagePaths.size()) return;
        String path = imagePaths.get(pos);
        String displayPath = logicalPathFor(path);
        File file = new File(path);
        File displayFile = new File(displayPath);
        long size = file.length();
        long modified = file.lastModified();
        if (!displayPath.equals(path)) {
            long elevatedSize = PrivilegeManager.Files.getSize(this, displayPath);
            if (elevatedSize >= 0) size = elevatedSize;
            long elevatedMtime = PrivilegeManager.Files.getMtime(this, displayPath);
            if (elevatedMtime > 0) modified = elevatedMtime;
        }

        StringBuilder sb = new StringBuilder();
        if (archiveZipFile != null && zipEntryNames != null && zipEntryPaths != null
                && pos < zipEntryNames.size() && pos < zipEntryPaths.size()) {
            sb.append("File: ").append(zipEntryNames.get(pos)).append("\n");
            sb.append("Path: ").append(archiveZipFile.getName()).append("!")
                    .append(zipEntryPaths.get(pos)).append("\n");
        } else {
            sb.append("File: ").append(displayFile.getName()).append("\n");
            sb.append("Path: ").append(displayFile.getAbsolutePath()).append("\n");
        }
        sb.append("Size: ").append(formatFileSize(size)).append("\n");

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        sb.append("Modified: ").append(sdf.format(new Date(modified))).append("\n");

        if (SvgRenderer.isSvgName(path)) {
            int[] svgSize = SvgRenderer.measureFile(path);
            if (svgSize != null) {
                sb.append("Resolution: ").append(svgSize[0]).append("x").append(svgSize[1]).append(" (vector)\n");
            }
        } else {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, opts);
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                sb.append("Resolution: ").append(opts.outWidth).append("x").append(opts.outHeight).append(" px\n");
            }

            try {
                ExifInterface exif = new ExifInterface(path);
                sb.append("\n--- EXIF Data ---\n");
                String[] exifTags = {
                    ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_DATETIME, ExifInterface.TAG_EXPOSURE_TIME,
                    ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS,
                    ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH,
                    ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_APERTURE_VALUE,
                    ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_DATESTAMP,
                    ExifInterface.TAG_IMAGE_WIDTH, ExifInterface.TAG_IMAGE_LENGTH,
                    ExifInterface.TAG_ORIENTATION, ExifInterface.TAG_SOFTWARE,
                    ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
                    ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_EXIF_VERSION, ExifInterface.TAG_FLASH_ENERGY,
                    ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT
                };
                for (String tag : exifTags) {
                    String val = exif.getAttribute(tag);
                    if (val != null && !val.isEmpty()) {
                        sb.append(tag).append(": ").append(val).append("\n");
                    }
                }

                float[] latLong = new float[2];
                if (exif.getLatLong(latLong)) {
                    sb.append("GPS Coordinates: ").append(latLong[0]).append(", ").append(latLong[1]).append("\n");
                }
            } catch (IOException e) {
                sb.append("(No EXIF data available)\n");
            }
        }

        AlertDialog propertiesDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.image_properties)
                .setMessage(sb)
                .setPositiveButton(android.R.string.ok, null));
        applyChrome(propertiesDialog);
    }

    private void onImagesDeleted(List<File> deleted) {
        Set<String> removed = new HashSet<>();
        for (File f : deleted) removed.add(f.getAbsolutePath());
        List<String> kept = new ArrayList<>();
        List<String> keptEntryPaths = zipEntryPaths != null ? new ArrayList<>() : null;
        List<String> keptNames = zipEntryNames != null ? new ArrayList<>() : null;
        for (int i = 0; i < imagePaths.size(); i++) {
            String p = imagePaths.get(i);
            if (!removed.contains(p)) {
                kept.add(p);
                if (keptEntryPaths != null && i < zipEntryPaths.size()) keptEntryPaths.add(zipEntryPaths.get(i));
                if (keptNames != null && i < zipEntryNames.size()) keptNames.add(zipEntryNames.get(i));
            }
        }
        if (kept.isEmpty()) {
            finish();
            return;
        }
        Set<Integer> remapped = new HashSet<>();
        for (int p : checkedPositions) {
            if (p >= 0 && p < imagePaths.size()) {
                int idx = kept.indexOf(imagePaths.get(p));
                if (idx >= 0) remapped.add(idx);
            }
        }
        checkedPositions.clear();
        checkedPositions.addAll(remapped);
        imagePaths.clear();
        imagePaths.addAll(kept);
        if (keptEntryPaths != null) zipEntryPaths = keptEntryPaths;
        if (keptNames != null) zipEntryNames = keptNames;
        currentIndex = Math.max(0, Math.min(currentIndex, imagePaths.size() - 1));
        pagerPage = currentIndex;
        if (pagerAdapter != null) pagerAdapter.notifyDataSetChanged();
        if (pager != null) pager.scrollToPosition(currentIndex);
        updateForPosition(currentIndex);
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024f);
        if (bytes < 1024 * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024));
        return String.format(Locale.US, "%.1f GB", bytes / (1024f * 1024 * 1024));
    }

    private Uri getFileUri(String path) {
        return FileProvider.getUriForFile(this,
                "io.github.abdurazaaqmohammed.MPManager.provider", new File(path));
    }

    private void shareOrOpenImages(String action, String title, List<Integer> positions) {
        if (positions.isEmpty()) return;
        List<String> targetPaths = new ArrayList<>(positions.size());
        List<Integer> targetPositions = new ArrayList<>(positions.size());
        boolean needsExtract = false;
        for (int p : positions) {
            if (p >= 0 && p < imagePaths.size()) {
                String path = imagePaths.get(p);
                targetPaths.add(path);
                targetPositions.add(p);
                if (archiveZipFile != null && !new File(path).isFile()) needsExtract = true;
            }
        }
        if (targetPaths.isEmpty()) return;
        if (needsExtract) {
            AppExecutors.io().execute(() -> {
                for (int i = 0; i < targetPaths.size(); i++) {
                    ensureZipPageReady(targetPaths.get(i), targetPositions.get(i));
                }
                AppExecutors.runOnUiIfAlive(ImageViewerActivity.this,
                        () -> launchShareOrOpen(action, title, targetPaths));
            });
            return;
        }
        launchShareOrOpen(action, title, targetPaths);
    }

    private void launchShareOrOpen(String action, String title, List<String> targetPaths) {
        try {
            ArrayList<Uri> uris = new ArrayList<>(targetPaths.size());
            for (String path : targetPaths) {
                if (new File(path).isFile()) uris.add(getFileUri(path));
            }
            if (uris.isEmpty()) return;
            Intent intent;
            if (uris.size() == 1) {
                intent = new Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (Intent.ACTION_VIEW.equals(action)) {
                    intent.setDataAndType(uris.get(0), "image/*");
                } else {
                    intent.setType("image/*").putExtra(Intent.EXTRA_STREAM, uris.get(0));
                }
            } else {
                String multiAction = Intent.ACTION_SEND.equals(action) ? Intent.ACTION_SEND_MULTIPLE : action;
                intent = new Intent(multiAction)
                        .setType("image/*")
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            startActivity(Intent.createChooser(intent, title));
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
        }
    }

    private void shareImage(int pos) {
        shareOrOpenImages(Intent.ACTION_SEND, "Share image", java.util.Collections.singletonList(pos));
    }

    private void shareImages(List<Integer> positions) {
        shareOrOpenImages(Intent.ACTION_SEND, positions.size() == 1 ? "Share image" : "Share images", positions);
    }

    private void openWithImage(int pos) {
        shareOrOpenImages(Intent.ACTION_VIEW, "Open with", java.util.Collections.singletonList(pos));
    }

    private void openWithImages(List<Integer> positions) {
        shareOrOpenImages(Intent.ACTION_VIEW, "Open with", positions);
    }

    private boolean isJpegFile(String path) {
        String lower = path.toLowerCase(Locale.US);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return true;
        try (FileInputStream fis = new FileInputStream(path)) {
            return fis.read() == 0xFF && fis.read() == 0xD8;
        } catch (Exception e) {
            return false;
        }
    }

    private void refreshCurrentImage() {
        if (pagerAdapter != null) {
            if (currentIndex >= 0 && currentIndex < imagePaths.size()) {
                String path = imagePaths.get(currentIndex);
                imageDims.remove(path);
                pagerAdapter.invalidate(path);
            }
            pagerAdapter.notifyItemChanged(currentIndex);
        }
        updateForPosition(currentIndex);
    }

    private boolean isPngFile(String path) {
        return path.toLowerCase(Locale.US).endsWith(".png");
    }

    static final int REQ_EDIT_IMAGE = 1401;

    private void showEditMenu(int pos) {
        if (pos < 0 || pos >= imagePaths.size()) return;
        String path = imagePaths.get(pos);
        if (SvgRenderer.isSvgName(path)) {
            showSvgExportDialog(path);
            return;
        }
        boolean jpeg = isJpegFile(path);
        if (!jpeg && !isPngFile(path)) {
            showError("Only JPEG and PNG supported");
            return;
        }
        if (!jpeg && isPngFile(path)) {
            AppExecutors.io().execute(() -> {
                boolean compiled;
                try {
                    byte[] bytes = java.nio.file.Files.readAllBytes(new File(path).toPath());
                    compiled = NinePatchPng.isNinePatch(bytes);
                } catch (Exception e) {
                    Log.w("NinePatch", "chunk check failed for " + path, e);
                    compiled = false;
                }
                boolean hasNinePatch = compiled;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (hasNinePatch) showNinePatchChooser(path);
                    else openImageEditor(path);
                });
            });
            return;
        }
        openImageEditor(path);
    }

    private void openImageEditor(String path) {
        ImageEditActivity.sessionPath = path;
        startActivityForResult(new Intent(this, ImageEditActivity.class), REQ_EDIT_IMAGE);
    }

    private void showNinePatchChooser(String path) {
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.nine_patch_title)
                .setItems(new CharSequence[]{
                        getString(R.string.nine_patch_edit_regions),
                        getString(R.string.nine_patch_edit_image)
                }, (dialog, which) -> {
                    if (which == 0) {
                        NinePatchEditorDialog.show(this, new File(path), this::refreshCurrentImage);
                    } else {
                        openImageEditor(path);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static final int[] SVG_PNG_SIZES = {512, 1024, 2048};

    private void showSvgExportDialog(String path) {
        String[] items = {
                getString(R.string.svg_export_png_512),
                getString(R.string.svg_export_png_1024),
                getString(R.string.svg_export_png_2048),
                getString(R.string.svg_export_vector)
        };
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.svg_export_title)
                .setItems(items, (dialog, which) -> {
                    if (which == items.length - 1) exportSvgVector(path);
                    else exportSvgPng(path, SVG_PNG_SIZES[which]);
                }));
    }

    private void exportSvgPng(String path, int size) {
        AppExecutors.io().execute(() -> {
            String message;
            try (FileInputStream in = new FileInputStream(path)) {
                Bitmap bitmap = SvgRenderer.decodeStream(in, size, size, false);
                if (bitmap == null) throw new IOException(getString(R.string.svg_render_failed));
                File target = SvgVectorConverter.uniqueSibling(new File(path), ".png");
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(target)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                        throw new IOException(getString(R.string.svg_write_failed));
                } finally {
                    bitmap.recycle();
                }
                message = getString(R.string.svg_export_saved, target.getName());
            } catch (Exception e) {
                message = getString(R.string.svg_export_failed, String.valueOf(e.getMessage()));
            }
            String finalMessage = message;
            AppExecutors.runOnUiIfAlive(this, () -> showError(finalMessage));
        });
    }

    private void exportSvgVector(String path) {
        AppExecutors.io().execute(() -> {
            String message;
            try {
                SvgVectorConverter.Result result = SvgVectorConverter.convertFile(new File(path));
                if (!result.hasPaths())
                    throw new IOException(getString(R.string.svg_export_no_shapes,
                            result.warnings().isEmpty() ? "0" : result.warnings().get(0)));
                File target = SvgVectorConverter.writeVectorBeside(new File(path), result);
                message = result.warnings().isEmpty()
                        ? getString(R.string.svg_export_saved, target.getName())
                        : getString(R.string.svg_export_saved_warn, target.getName(), result.warnings().size());
            } catch (Exception e) {
                message = getString(R.string.svg_export_failed, String.valueOf(e.getMessage()));
            }
            String finalMessage = message;
            AppExecutors.runOnUiIfAlive(this, () -> showError(finalMessage));
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EDIT_IMAGE && resultCode == RESULT_OK) {
            refreshCurrentImage();
        }
    }




    private void showError(String message) {
        // Anchored at the viewer bottom bar, matching the previous
        // Extensions lookup by R.id.bottomBar.
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static Matrix orientationMatrix(int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;
            default:
                return null;
        }
        return matrix;
    }


    private static int[] readImageDims(String path) {
        try {
            if (SvgRenderer.isSvgName(path)) {
                return SvgRenderer.measureFile(path);
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            try {
                int orientation = new ExifInterface(path).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (orientation == ExifInterface.ORIENTATION_ROTATE_90
                        || orientation == ExifInterface.ORIENTATION_ROTATE_270
                        || orientation == ExifInterface.ORIENTATION_TRANSPOSE
                        || orientation == ExifInterface.ORIENTATION_TRANSVERSE) {
                    int swap = w;
                    w = h;
                    h = swap;
                }
            } catch (Exception ignored) {
            }
            return new int[]{w, h};
        } catch (Exception e) {
            return null;
        }
    }

    private interface PagePreparer {
        boolean prepare(String path, int position);
    }

    private interface PageDecodedListener {
        void onDecoded(int position);
    }

    private static class ImagePagerAdapter extends RecyclerView.Adapter<ImagePagerAdapter.ViewHolder> {
        int restoredIndex = -1;
        float[] restoredZoom;
        private final List<String> paths;
        private final Map<String, int[]> dims;
        private final AtomicInteger epoch;
        private final PagePreparer preparer;
        private final PageDecodedListener decodedListener;
        private final Handler mainHandler = AppExecutors.mainHandler();
        private final LruCache<String, Bitmap> bitmapCache;
        private final Set<String> inFlight = new HashSet<>();
        private final Map<String, ViewHolder> waiting = new java.util.HashMap<>();
        private boolean comicMode;
        private boolean comicFitHeight;

        ImagePagerAdapter(List<String> paths, Map<String, int[]> dims, AtomicInteger epoch,
                          PagePreparer preparer, PageDecodedListener decodedListener) {
            this.paths = paths;
            this.dims = dims;
            this.epoch = epoch;
            this.preparer = preparer;
            this.decodedListener = decodedListener;
            int maxBytes = (int) Math.min(64L * 1024L * 1024L,
                    Math.max(8L * 1024L * 1024L, Runtime.getRuntime().maxMemory() / 6L));
            this.bitmapCache = new LruCache<>(maxBytes) {
                @Override
                protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
                    return Math.max(1, value.getByteCount());
                }
            };
        }

        void setComicMode(boolean comic) { comicMode = comic; }

        void setComicFitHeight(boolean fitHeight) { comicFitHeight = fitHeight; }

        void invalidate(String path) {
            if (path == null) return;
            bitmapCache.remove(path);
            inFlight.remove(path);
            waiting.remove(path);
            epoch.incrementAndGet();
        }

        @NonNull @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ComicRow row = new ComicRow(parent.getContext());
            ZoomableImageView imageView = new ZoomableImageView(parent.getContext());
            imageView.setScaleType(ImageView.ScaleType.MATRIX);
            row.addView(imageView, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new ViewHolder(row, imageView);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            String path = paths.get(position);
            if (holder.boundPath != null && !holder.boundPath.equals(path)) {
                waiting.remove(holder.boundPath, holder);
            }
            holder.boundPath = path;
            Bitmap cached = bitmapCache.get(path);
            if (cached != null && cached.isRecycled()) {
                bitmapCache.remove(path);
                cached = null;
            }
            int[] known = dims.get(path);
            int iw = cached != null ? cached.getWidth() : known != null ? known[0] : 0;
            int ih = cached != null ? cached.getHeight() : known != null ? known[1] : 0;
            configureHolder(holder, iw, ih);
            if (cached != null) {
                applyBitmap(holder, position, cached);
            } else {
                holder.imageView.setImageDrawable(null);
                holder.imageView.resetZoom();
                waiting.put(path, holder);
                requestDecode(path, position);
                preloadNeighbors(position);
            }
        }

        private void configureHolder(ViewHolder holder, int imageWidth, int imageHeight) {
            holder.row.setComicMode(comicMode);
            holder.row.setComicFitHeight(comicFitHeight);
            holder.row.setImageSize(imageWidth, imageHeight);
            int height = comicMode
                    ? ViewGroup.LayoutParams.WRAP_CONTENT
                    : ViewGroup.LayoutParams.MATCH_PARENT;
            ViewGroup.LayoutParams lp = holder.itemView.getLayoutParams();
            if (lp == null) {
                lp = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
            } else {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = height;
            }
            holder.itemView.setLayoutParams(lp);
        }

        private void applyBitmap(ViewHolder holder, int position, Bitmap bitmap) {
            holder.imageView.setImageBitmap(bitmap);
            if (position == restoredIndex && restoredZoom != null) {
                holder.imageView.restoreZoomState(restoredZoom);
                restoredZoom = null;
            }
        }

        private void preloadNeighbors(int position) {
            preload(position - 1);
            preload(position + 1);
        }

        private void preload(int position) {
            if (position < 0 || position >= paths.size()) return;
            String path = paths.get(position);
            Bitmap cached = bitmapCache.get(path);
            if (cached != null && !cached.isRecycled()) return;
            requestDecode(path, position);
        }

        private void requestDecode(String path, int position) {
            if (inFlight.contains(path)) return;
            inFlight.add(path);
            final int startEpoch = epoch.get();
            AppExecutors.io().execute(() -> {
                Bitmap decoded = null;
                try {
                    if (preparer == null || preparer.prepare(path, position)) {
                        decoded = decodeSampled(path, 2048);
                    }
                } catch (Throwable ignored) {
                }
                final Bitmap result = decoded;
                if (result != null) {
                    dims.put(path, new int[]{result.getWidth(), result.getHeight()});
                }
                mainHandler.post(() -> {
                    inFlight.remove(path);
                    if (result == null) {
                        ViewHolder failed = waiting.remove(path);
                        if (failed != null && path.equals(failed.boundPath)) {
                            failed.imageView.setImageResource(android.R.drawable.ic_menu_gallery);
                        }
                        return;
                    }
                    if (epoch.get() != startEpoch) {
                        result.recycle();
                        return;
                    }
                    bitmapCache.put(path, result);
                    ViewHolder target = waiting.remove(path);
                    if (target != null && path.equals(target.boundPath)) {
                        target.row.setImageSize(result.getWidth(), result.getHeight());
                        applyBitmap(target, position, result);
                    }
                    if (decodedListener != null) {
                        decodedListener.onDecoded(position);
                    }
                });
            });
        }

        private static Bitmap decodeSampled(String path, int maxSize) {
            if (SvgRenderer.isSvgName(path)) {
                return SvgRenderer.decodeViewerBitmap(path, maxSize);
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            int sample = 1;
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            while (largest / (sample * 2) >= maxSize && sample < 16) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bitmap = null;
            try {
                bitmap = BitmapFactory.decodeFile(path, opts);
            } catch (OutOfMemoryError e) {
                opts.inSampleSize = sample * 2;
                try {
                    bitmap = BitmapFactory.decodeFile(path, opts);
                } catch (OutOfMemoryError ignored) {
                    return null;
                }
            }
            if (bitmap == null) return null;
            try {
                int orientation = new ExifInterface(path).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                Matrix matrix = orientationMatrix(orientation);
                if (matrix != null) {
                    Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0,
                            bitmap.getWidth(), bitmap.getHeight(), matrix, true);
                    bitmap.recycle();
                    bitmap = rotated;
                }
            } catch (Exception ignored) {
            }
            return bitmap;
        }

        @Override public int getItemCount() { return paths.size(); }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final ComicRow row;
            final ZoomableImageView imageView;
            String boundPath;
            ViewHolder(ComicRow row, ZoomableImageView imageView) {
                super(row);
                this.row = row;
                this.imageView = imageView;
            }
        }

        /**
         * One row of the pager. In continuous mode the row measures itself from
         * the real available width each layout pass, so a rotation or a split
         * screen change cannot leave a stale pixel height behind.
         */
        static class ComicRow extends android.widget.FrameLayout {
            private boolean comicMode;
            private boolean comicFitHeight;
            private int imageWidth;
            private int imageHeight;

            ComicRow(Context context) {
                super(context);
            }

            void setComicMode(boolean comic) {
                if (comicMode != comic) {
                    comicMode = comic;
                    requestLayout();
                }
            }

            void setComicFitHeight(boolean fitHeight) {
                if (comicFitHeight != fitHeight) {
                    comicFitHeight = fitHeight;
                    requestLayout();
                }
            }

            void setImageSize(int width, int height) {
                if (imageWidth != width || imageHeight != height) {
                    imageWidth = width;
                    imageHeight = height;
                    requestLayout();
                }
            }

            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                if (!comicMode) {
                    super.onMeasure(widthSpec, heightSpec);
                    return;
                }
                int width = MeasureSpec.getSize(widthSpec);
                int viewportHeight = getParent() instanceof View
                        ? ((View) getParent()).getHeight() : 0;
                int height = ComicLayoutPlanner.rowHeight(
                        imageWidth, imageHeight, width, viewportHeight, comicFitHeight);
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            }
        }
    }
}
