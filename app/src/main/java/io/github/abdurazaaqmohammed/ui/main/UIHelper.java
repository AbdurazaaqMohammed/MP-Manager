package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.io.Files;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

public class UIHelper {
    private final AppCompatActivity context;
    public record AboutLibrary(String name, String author, String url, String licenseName,
                                String licenseFile) {
    }

    public int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private void showLibraryDialog(AboutLibrary lib) {
        StringBuilder message = new StringBuilder(lib.licenseName).append('\n');
        try {
            message.append('\n').append(Files.asCharSource(FileUtils.copyFileFromAssetsAndGetFile(lib.licenseFile, context), StandardCharsets.UTF_8).read());
            //license.replaceFirst("[<\\[](?:yyyy|year)[]>]\\s+[\\[<]name of (?:author|copyright owner)[>\\]]", copyright[which])).
        } catch (Exception ignored) {
        }
        String url = lib.url;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context)
                .setTitle(lib.name)
                .setMessage(message);
        if(!TextUtils.isEmpty(url)) builder.setPositiveButton(context.getString(R.string.github), (dialog, which) -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
        builder.setNegativeButton(context.getString(R.string.close), null);
        applyChrome(DialogUtil.showHorizontal(builder));
    }

    public void showAboutDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View aboutView = BaseDialog.inflate(dialogContext, R.layout.dialog_about);

        TextView versionText = aboutView.findViewById(R.id.aboutVersion);
        try {
            versionText.setText(context.getString(R.string.about_version, context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName));
        } catch (PackageManager.NameNotFoundException ignored) {
        }

        aboutView.findViewById(R.id.aboutGithub).setOnClickListener(v -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AbdurazaaqMohammed/MP-Manager"))));
        aboutView.findViewById(R.id.aboutTg).setOnClickListener(v -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/MP_Manager_Discussion"))));
        aboutView.findViewById(R.id.donate).setOnClickListener(v -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://paypal.me/AbdurazaaqMohammed"))));

        List<AboutLibrary> libraries = Arrays.asList(
                new AboutLibrary("DEX Editor", "Krushna Chandra", "https://github.com/developer-krushna/Dex-Editor-Android", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("APKEditor", "REAndroid", "https://github.com/REAndroid/APKEditor", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("ApkCloner", "Krushna Chandra", "https://github.com/developer-krushna/ApkCloner", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("LSPatch", "JingMatrix and contributors", "https://github.com/JingMatrix/LSPatch", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("NeoApk", "HSSkyBoy", "https://github.com/HSSkyBoy/NeoApk", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("JKS Signature Generator", "Krushna Chandra", "https://github.com/developer-krushna/JKS-SignKey-Generator", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("sun.security for Android", "Muntashir Al-Islam", "https://github.com/MuntashirAkon/sun-security-android", "GPL-2.0", "GPL-2.0.txt"),
                new AboutLibrary("apksig for Android", "Muntashir Al-Islam", "https://github.com/MuntashirAkon/apksig-android", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Sora Editor", "Rosemoe", "https://github.com/Rosemoe/sora-editor", "LGPL-2.1", "LGPL-2.1.txt"),
                new AboutLibrary("InstallerX-Revived", "iamr0s and InstallerX Revived Contributors", "https://github.com/wxxsfxyzm/InstallerX-Revived", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("Frida Hook Engine", "MuhammadRizwan", "https://github.com/muhammadrizwan87/frida-hook-engine", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("il2cppdumper", "MuhammadRizwan", "https://github.com/muhammadrizwan87/il2cppdumper", "MIT", "MIT.txt"),
                new AboutLibrary("LibPatcher", "MuhammadRizwan", null, "MIT", "MIT.txt"),
                new AboutLibrary("zip4j", "Srikanth Lingala", "https://github.com/srikanth-lingala/zip4j", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("aXML", "APK Explorer & Editor", "https://github.com/apk-editor/aXML", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("Commons Collections", "Apache Software Foundation", "https://github.com/apache/commons-collections", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Material Design Icons", "Google", "https://github.com/google/material-design-icons", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("java-diff-utils", "java-diff-utils", "https://github.com/java-diff-utils/java-diff-utils", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Guava", "Google", "https://github.com/google/guava", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("jadx", "skylot", "https://github.com/skylot/jadx", "Apache-2.0", "Apache-2.0.txt"),
new AboutLibrary("CFR", "Lee Benfield", "https://github.com/leibnitz27/cfr", "MIT", "MIT.txt"),
new AboutLibrary("JD-Core", "Emmanuel Dupuy and contributors", "https://github.com/nbauma109/jd-core", "GPL-3.0", "GPL-3.0+.txt"),
new AboutLibrary("Apache Log4j 2", "Apache Software Foundation", "https://logging.apache.org/log4j/2.x/", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("AndroidX", "Google", "https://github.com/androidx/androidx", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Material Components", "Google", "https://github.com/material-components/material-components-android", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("OkHttp", "Square", "https://github.com/square/okhttp", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Gson", "Google", "https://github.com/google/gson", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Commons IO", "Apache Software Foundation", "https://github.com/apache/commons-io", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Markwon", "noties", "https://github.com/noties/Markwon", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("SLF4J", "QOS.ch", "https://github.com/qos-ch/slf4j", "MIT", "MIT.txt"),
                new AboutLibrary("Bouncy Castle", "The Legion of the Bouncy Castle", "https://github.com/bcgit/bc-java", "MIT", "MIT.txt"),
                new AboutLibrary("Android-EZ-FTP", "lilincpp", "https://github.com/lilincpp/Android-EZ-FTP", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Apache MINA FTP Server", "Apache Software Foundation", "https://github.com/apache/mina-ftpserver", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("ANTLR", "The ANTLR Project", "https://github.com/antlr/antlr4", "BSD-3-Clause", "BSD-3-Clause.txt"),
                new AboutLibrary("joni", "JRuby", "https://github.com/jruby/joni", "MIT", "MIT.txt"),
                new AboutLibrary("Volley", "Google", "https://github.com/google/volley", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Shizuku", "RikkaApps", "https://github.com/RikkaApps/Shizuku", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("ZXing", "zxing", "https://github.com/zxing/zxing", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("JCommander", "Cedric Beust", "https://github.com/cbeust/jcommander", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("ARSCLib", "REAndroid", "https://github.com/REAndroid/ARSCLib", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Apache Commons Compress", "Apache Software Foundation", "https://commons.apache.org/proper/commons-compress", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("Zstandard (zstd, vendored)", "Meta Platforms", "https://github.com/facebook/zstd", "BSD-3-Clause", "zstd-LICENSE.txt"),
                new AboutLibrary("Apache Commons Net", "Apache Software Foundation", "https://commons.apache.org/proper/commons-net", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("XZ for Java", "Tukaani", "https://tukaani.org/xz/java.html", "Public Domain", ""),
                new AboutLibrary("JunRAR", "JunRAR", "https://github.com/junrar/junrar", "UnRAR License", ""),
                new AboutLibrary("smali/baksmali", "JesusFreke and the Android Open Source Project", "https://github.com/JesusFreke/smali", "BSD-3-Clause", "BSD-3-Clause.txt"),
                new AboutLibrary("Screen Color Picker", "codehasan", "https://github.com/codehasan/ScreenColorPicker", "MIT", "MIT.txt"),
                new AboutLibrary("Layout Inspector", "Ratul Hasan", "https://github.com/AbdurazaaqMohammed/Layout-Inspector", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("Viz.js", "Mike Daines", "https://github.com/mdaines/viz.js", "MIT", "MIT.txt"),
                new AboutLibrary("AndroidSVG", "Paul LeBeau", "https://github.com/BigBadaboom/androidsvg", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("LibVLC", "VideoLAN and VLC authors", "https://code.videolan.org/videolan/libvlcjni", "LGPL-2.1", "LGPL-2.1.txt"),
                new AboutLibrary("Rive Android runtime", "Rive", "https://github.com/rive-app/rive-android", "MIT", "rive-MIT.txt"),
                new AboutLibrary("LogFox", "Maksim Zoteev", "https://github.com/F0x1d/LogFox", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("dpt-shell", "luoyesiqiu", "https://github.com/luoyesiqiu/dpt-shell", "MIT", "MIT.txt"),
                new AboutLibrary("dx", "Android Open Source Project", "https://android.googlesource.com/platform/dalvik/+/refs/heads/master/dx/", "Apache-2.0", "Apache-2.0.txt"),
                new AboutLibrary("AutoJs6", "SuperMonster003", "https://github.com/SuperMonster003/AutoJs6", "MPL-2.0", "MPL-2.0.txt"),
                new AboutLibrary("ViewOwl", "foxtrotdev", "https://github.com/foxtrotdev/ViewOwl", "MIT", "MIT.txt"),
                new AboutLibrary("ElementCheck", "vitvu", "https://github.com/vitvu/ElementCheck", "No license file", ""),
                new AboutLibrary("Current-Activity", "codehasan", "https://github.com/codehasan/Current-Activity", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("gkd", "gkd-kit", "https://github.com/gkd-kit/gkd", "GPL-3.0", "GPL-3.0+.txt"),
                new AboutLibrary("inspect", "gkd-kit", "https://github.com/gkd-kit/inspect", "No license file", ""),
                new AboutLibrary("ui-layout-inspector", "ReySunDev", "https://github.com/ReySunDev/ui-layout-inspector", "MIT", "MIT.txt"),
                new AboutLibrary("Android-Accessibility-Inspector-App", "jwlilly", "https://github.com/jwlilly/Android-Accessibility-Inspector-App", "GPL-3.0", "GPL-3.0+.txt")
        );

        LinearLayout libsContainer = aboutView.findViewById(R.id.aboutLibs);
        for (AboutLibrary lib : libraries) {
            View row = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_about_item, libsContainer, false);
            ((TextView) row.findViewById(R.id.aboutLibName)).setText(lib.name);
            ((TextView) row.findViewById(R.id.aboutLibAuthor)).setText(context.getString(R.string.about_by_author, lib.author));
            TextView licenseText = row.findViewById(R.id.aboutLibLicense);
            licenseText.setText(lib.licenseName);
            if (licenseText.getBackground() instanceof GradientDrawable gd) {
                gd.setColor(MaterialColors.getColor(context, com.google.android.material.R.attr.colorSecondaryContainer, Color.TRANSPARENT));
            }
            row.setOnClickListener(v -> showLibraryDialog(lib));
            libsContainer.addView(row);
        }

        // Inflated through the dialog context, the body bypasses the
        // activity inflater's app-font factory; apply it (and the 48dp
        // button floor) explicitly over the whole body including rows.
        applyBodyChrome(aboutView, dialogContext);
        int backgroundInset = dp(24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog aboutDialog = DialogUtil.showHorizontal(builder
                .setPositiveButton(R.string.close, null)
                .setView(boundedScroll(dialogContext, aboutView)));
        applyChrome(aboutDialog);

        // Shortcut back into Settings (About is reached from the sidebar
        // header or from inside Settings itself).
        aboutView.findViewById(R.id.aboutSettings).setOnClickListener(v -> {
            aboutDialog.dismiss();
            if (context instanceof MainActivity main) main.showSettingsDialog();
        });
    }

    public UIHelper (AppCompatActivity context) {
        this.context = context;
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // Factory2 (they inflate through the dialog context), so apply the app
    // font explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void applyBodyChrome(View root, Context context) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof MaterialButton) {
            root.setMinimumHeight(dp(48));
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i), context);
            }
        }
    }

    /**
     * Wraps a dialog body in the bounded-scroll precedent (48dp minimum
     * viewport, 55% cap): AppCompat replaces custom-view LayoutParams
     * during attachment, so measurement is bounded instead, respecting
     * the space left by the title/actions.
     */
    private NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(dp(48), Math.max(1, cap55));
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

    public View.OnClickListener showSignSettingsDialog() {
        return v -> SignatureKeyDialog.show(context);
    }

    public static String radioGroupValue(RadioGroup group, String defaultValue) {
        int id = group.getCheckedRadioButtonId();
        if (id == -1) return defaultValue;
        RadioButton rb = group.findViewById(id);
        Object tag = rb.getTag();
        return (tag == null) ? defaultValue : tag.toString();
    }

    public RadioButton makeRadioButton(String value, String label) {
        RadioButton rb = new RadioButton(context);
        rb.setText(label);
        rb.setId(View.generateViewId());
        rb.setTag(value);
        return rb;
    }

    public static void selectRadioByValue(RadioGroup group, String valueToSelect) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof RadioButton rb) {
                Object tag = rb.getTag();
                if (tag != null && tag.toString().equals(valueToSelect)) {
                    group.check(rb.getId());
                    return;
                }
            }
        }
        if (group.getCheckedRadioButtonId() == -1 && group.getChildCount() > 0) {
            RadioButton first = (RadioButton) group.getChildAt(0);
            group.check(first.getId());
        }
    }

    public void styleEditText(EditText editText) {
        editText.setBackgroundColor(Color.TRANSPARENT);
        editText.setTextColor(resolveOnSurfaceColor());
        editText.setHintTextColor(resolveOnSurfaceVariantColor());
    }

    public static String fullTextOf(TextView textView) {
        if (textView == null) return "";
        Object full = textView.getTag(R.id.compress_path_full);
        if (full instanceof String s) return s;
        CharSequence text = textView.getText();
        return text != null ? text.toString() : "";
    }

    public void scrollTextView(TextView textView) {
        clearPendingCompressListener(textView);
        textView.setSingleLine(true);

        textView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        textView.setMarqueeRepeatLimit(1);
        textView.setHorizontallyScrolling(true);
        textView.setSelected(true); // Start without focus
    }

    public void applyFolderPath(TextView textView, String fullPath) {
        String resolved = fullPath != null ? fullPath : "";
        Object previousFull = textView.getTag(R.id.compress_path_full);
        boolean samePath = previousFull instanceof String s && resolved.equals(s);
        textView.setTag(R.id.compress_path_full, resolved);
        if (PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean("compress_path_display", false)) {
            compressPath(textView, resolved);
            return;
        }
        clearPendingCompressListener(textView);
        if (shouldKeepMarquee(samePath,
                textView.getEllipsize() == TextUtils.TruncateAt.MARQUEE,
                textView.isSelected(),
                resolved.contentEquals(textView.getText()))) {
            return;
        }
        setTextIfChanged(textView, resolved);
        scrollTextView(textView);
    }

    /**
     * Re-applying the same folder path must not restart the marquee, so the
     * pane header stays visually put across row taps and redundant refreshes.
     */
    static boolean shouldKeepMarquee(boolean samePath, boolean marqueeEllipsize,
                                     boolean selected, boolean sameText) {
        return samePath && marqueeEllipsize && selected && sameText;
    }

    private static void setTextIfChanged(TextView textView, String text) {
        CharSequence current = textView.getText();
        if (current != null && text.contentEquals(current)) return;
        textView.setText(text);
    }

    private static void clearPendingCompressListener(TextView textView) {
        Object prev = textView.getTag(R.id.compress_path_pending);
        if (prev instanceof ViewTreeObserver.OnPreDrawListener listener) {
            ViewTreeObserver vto = textView.getViewTreeObserver();
            if (vto.isAlive()) vto.removeOnPreDrawListener(listener);
        }
        textView.setTag(R.id.compress_path_pending, null);
    }

    // Keeps the head and tail of an overlong path, dropping middle segments,
    // so the current folder stays visible and the bar stays as full as fits.
    // Short paths are shown untouched.
    private void compressPath(TextView textView, String fullPath) {
        textView.setSingleLine(true);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setHorizontallyScrolling(false);
        textView.setSelected(false);

        int available = textView.getWidth() - textView.getPaddingLeft() - textView.getPaddingRight();
        if (available <= 0) {
            setTextIfChanged(textView, fullPath);
            // View not laid out yet (first draw); retry once right before draw.
            if (textView.getTag(R.id.compress_path_pending) == null) {
                ViewTreeObserver vto = textView.getViewTreeObserver();
                if (vto.isAlive()) {
                    ViewTreeObserver.OnPreDrawListener listener = new ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            ViewTreeObserver currentVto = textView.getViewTreeObserver();
                            if (currentVto.isAlive()) currentVto.removeOnPreDrawListener(this);
                            if (textView.getTag(R.id.compress_path_pending) == this) {
                                textView.setTag(R.id.compress_path_pending, null);
                            }
                            String latest = fullTextOf(textView);
                            if (PreferenceManager.getDefaultSharedPreferences(context)
                                    .getBoolean("compress_path_display", false)) {
                                compressPath(textView, latest);
                            } else {
                                setTextIfChanged(textView, latest);
                                scrollTextView(textView);
                            }
                            return true;
                        }
                    };
                    textView.setTag(R.id.compress_path_pending, listener);
                    vto.addOnPreDrawListener(listener);
                }
            }
            return;
        }

        String full = fullPath != null ? fullPath : "";
        TextPaint paint = textView.getPaint();
        if (paint.measureText(full) <= available) {
            setTextIfChanged(textView, full);
            return;
        }

        String head = leadingSegment(full);
        // Drop tail segments from the front until the compressed form fits.
        List<String> middle = new ArrayList<>();
        String tail = full.substring(head.length());
        String sep = head.endsWith("/") ? "…" : "/…";
        while (!tail.isEmpty() && paint.measureText(head + sep + tail) > available) {
            String seg = leadingSegment(tail);
            middle.add(seg);
            tail = tail.substring(seg.length());
        }
        if (tail.isEmpty()) {
            setTextIfChanged(textView, full);
            return; // even the head alone does not fit; keep END ellipsize
        }

        // Grow the head back into the dropped middle, as far as still fits.
        StringBuilder grown = new StringBuilder(head);
        for (String seg : middle) {
            if (paint.measureText(grown + seg + sep + tail) <= available) grown.append(seg);
            else break;
        }
        setTextIfChanged(textView, grown + sep + tail);
    }

    private static String leadingSegment(String path) {
        int scheme = path.indexOf("://");
        if (scheme > 0) {
            int slash = path.indexOf('/', scheme + 3);
            return slash < 0 ? path : path.substring(0, slash);
        }
        // Keep a leading "/" attached to the first segment.
        int i = path.indexOf('/', 1);
        return i < 0 ? path : path.substring(0, i);
    }

    public LinearLayout getProperties() {
        LinearLayout parentLayout = new LinearLayout(context);
        parentLayout.setOrientation(LinearLayout.HORIZONTAL);
        parentLayout.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));

        LinearLayout firstVerticalLayout = new LinearLayout(context);
        firstVerticalLayout.setOrientation(LinearLayout.VERTICAL);
        firstVerticalLayout.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));

        int labelTextColor = resolveOnSurfaceColor();
        String[] labels = {"Name", "Parent", "Type", "Size", "Modified", "Permissions", "Owner", "Group"};
        for (String label : labels) {
            TextView textView = new TextView(context);
            textView.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            ));
            textView.setText(label);
            textView.setTextColor(labelTextColor);
            textView.setPadding(10, 10, 10, 10);
            firstVerticalLayout.addView(textView);
        }

        LinearLayout secondVerticalLayout = new LinearLayout(context);
        secondVerticalLayout.setOrientation(LinearLayout.VERTICAL);
        secondVerticalLayout.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));

        for (int i = 0; i < labels.length; i++) {
            TextView textView = new TextView(context);
            textView.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            ));
            textView.setTextColor(labelTextColor);
            textView.setPadding(10, 10, 10, 10);
            secondVerticalLayout.addView(textView);
        }

        parentLayout.addView(firstVerticalLayout);
        parentLayout.addView(secondVerticalLayout);
        return parentLayout;
    }

    private int resolveOnSurfaceColor() {
        return ThemeRegistry.onSurfaceColor(context, ThemeRegistry.elevatedSurfaceColor(context));
    }

    private int resolveOnSurfaceVariantColor() {
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                Color.GRAY);
    }
}