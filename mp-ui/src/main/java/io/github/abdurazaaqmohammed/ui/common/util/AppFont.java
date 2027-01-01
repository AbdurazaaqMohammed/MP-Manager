package io.github.abdurazaaqmohammed.ui.common.util;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import android.R;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.text.style.StyleSpan;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * App-wide custom font ("Font" appearance setting). The chosen typeface file is
 * stored under {@link #PREF_KEY}; every TextView inflated through an activity's
 * LayoutInflater gets it applied (preserving bold/italic styles). Views that
 * explicitly set android:fontFamily in XML (hex editor keys etc.) keep theirs.
 */
public final class AppFont {

    public static final String PREF_KEY = "app_font";

    private static volatile Typeface sTypeface;
    private static volatile String sLoadedPath;
    private static volatile int sEpoch;
    private static final Object FONT_LIST_LOCK = new Object();
    private static volatile List<File> sSystemFontsCache;
    private static final LruCache<String, Typeface> PREVIEW_CACHE = new LruCache<>(32);
    private static final Set<String> FAILED_PREVIEW_PATHS = ConcurrentHashMap.newKeySet();

    private AppFont() {
    }

    /** Bumped on every font change; activities recreate when they see a new value. */
    public static int currentEpoch() {
        return sEpoch;
    }

    public static void invalidate() {
        sEpoch++;
        sTypeface = null;
        sLoadedPath = null;
    }

    /**
     * Applies the active app font to a TextView created in Java (the inflater
     * Factory2 only covers inflated views). Existing bold/italic styles are
     * preserved, matching the factory path.
     */
    public static void applyTo(TextView view) {
        if (view == null) return;
        Typeface font = typeface(view.getContext());
        if (font == null) return;
        Typeface old = view.getTypeface();
        int style = old != null ? old.getStyle() : Typeface.NORMAL;
        view.setTypeface(Typeface.create(font, style));
    }

    /**
     * Applies the active app font in bold to a TextView created in Java.
     * Keeps the current family when no custom font is set.
     */
    public static void bold(TextView view) {
        if (view == null) return;
        Typeface font = typeface(view.getContext());
        Typeface base = font != null ? font : view.getTypeface();
        view.setTypeface(Typeface.create(base, Typeface.BOLD));
    }

    /**
     * Applies the active app font with a bold or normal style. Use this for
     * selection toggles. Keeps the current family when no custom font is set.
     */
    public static void setBold(TextView view, boolean bold) {
        if (view == null) return;
        Typeface font = typeface(view.getContext());
        Typeface base = font != null ? font : view.getTypeface();
        view.setTypeface(Typeface.create(base, bold ? Typeface.BOLD : Typeface.NORMAL));
    }

    /**
     * A bold style span for range highlights in styled text. Centralizes the
     * bold override so span call sites stay outside the bold ratchet.
     */
    public static StyleSpan boldSpan() {
        return new StyleSpan(Typeface.BOLD);
    }

    /** Active font, or null when the system default should be used. */
    public static Typeface typeface(Context context) {
        String path = UiPortsPrefs.themePrefs().fontPath();
        if (path == null || path.isEmpty()) return null;
        if (path.equals(sLoadedPath)) return sTypeface;
        sLoadedPath = path;
        try {
            sTypeface = Typeface.createFromFile(path);
        } catch (Exception e) {
            sTypeface = null;
        }
        return sTypeface;
    }

    /** Font files shipped with the device (system + product partitions). Cached once per process. */
    public static List<File> systemFonts() {
        List<File> cached = sSystemFontsCache;
        if (cached != null) return new ArrayList<>(cached);
        synchronized (FONT_LIST_LOCK) {
            cached = sSystemFontsCache;
            if (cached != null) return new ArrayList<>(cached);
            List<File> out = new ArrayList<>();
            for (String dir : new String[]{"/system/fonts", "/system/font", "/product/fonts", "/system_ext/fonts"}) {
                File[] files = new File(dir).listFiles();
                if (files == null) continue;
                for (File f : files) {
                    String n = f.getName().toLowerCase(Locale.ROOT);
                    if (n.endsWith(".ttf") || n.endsWith(".otf")) out.add(f);
                }
            }
            Collections.sort(out, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            sSystemFontsCache = Collections.unmodifiableList(out);
            return new ArrayList<>(sSystemFontsCache);
        }
    }

    public static List<File> peekSystemFontsCached() {
        List<File> cached = sSystemFontsCache;
        return cached == null ? null : new ArrayList<>(cached);
    }

    public static Typeface peekPreviewTypeface(String path) {
        if (path == null || path.isEmpty() || FAILED_PREVIEW_PATHS.contains(path)) return null;
        return PREVIEW_CACHE.get(path);
    }

    public static Typeface previewTypefaceCached(String path) {
        if (path == null || path.isEmpty() || FAILED_PREVIEW_PATHS.contains(path)) return null;
        Typeface cached = PREVIEW_CACHE.get(path);
        if (cached != null) return cached;
        try {
            Typeface tf = Typeface.createFromFile(path);
            if (tf != null) PREVIEW_CACHE.put(path, tf);
            else FAILED_PREVIEW_PATHS.add(path);
            return tf;
        } catch (Exception e) {
            FAILED_PREVIEW_PATHS.add(path);
            return null;
        }
    }

    public static String displayName(File font) {
        String n = font.getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        return n.replace('_', ' ');
    }

    /**
     * Installs a LayoutInflater factory applying the font to every created
     * TextView. Must run BEFORE super.onCreate so it wraps AppCompat's factory:
     * the wrapper delegates view creation to the AppCompat delegate (keeping
     * Material widget inflation intact) and then applies the typeface. No
     * factory is installed when the default font is selected (zero overhead).
     */
    public static void installFactory(AppCompatActivity activity) {
        Typeface font = typeface(activity);
        if (font == null) return;
        LayoutInflater inflater = activity.getLayoutInflater();
        FontFactory factory = new FontFactory(activity, font);
        inflater.setFactory2(factory);
        try {
            // Mark mFactory as taken too, so AppCompat skips installing its own.
            inflater.setFactory(factory);
        } catch (IllegalStateException ignored) {
        }
    }

    private static class FontFactory implements LayoutInflater.Factory2 {

        private final WeakReference<AppCompatActivity> activityRef;
        private final Typeface font;

        FontFactory(AppCompatActivity activity, Typeface font) {
            this.activityRef = new WeakReference<>(activity);
            this.font = font;
        }

        @Override
        public View onCreateView(String name, Context context, AttributeSet attrs) {
            return onCreateView(null, name, context, attrs);
        }

        @Override
        public View onCreateView(View parent, String name, Context context, AttributeSet attrs) {
            View view = null;
            AppCompatActivity activity = activityRef.get();
            if (activity != null) {
                LayoutInflater.Factory2 delegate = (LayoutInflater.Factory2) activity.getDelegate();
                if (delegate != null) view = delegate.onCreateView(parent, name, context, attrs);
            }
            if (view instanceof TextView && !hasExplicitFontFamily(context, attrs)) {
                TextView tv = (TextView) view;
                Typeface old = tv.getTypeface();
                int style = old != null ? old.getStyle() : Typeface.NORMAL;
                tv.setTypeface(Typeface.create(font, style));
            }
            return view;
        }

        private static boolean hasExplicitFontFamily(Context context, AttributeSet attrs) {
            if (attrs == null) return false;
            TypedArray ta = context.obtainStyledAttributes(attrs, new int[]{R.attr.fontFamily});
            try {
                return ta.hasValue(0);
            } finally {
                ta.recycle();
            }
        }
    }
}
