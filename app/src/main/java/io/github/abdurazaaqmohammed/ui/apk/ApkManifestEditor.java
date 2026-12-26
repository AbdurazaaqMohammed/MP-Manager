package io.github.abdurazaaqmohammed.ui.apk;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalyzer;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.ColorUtil;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.RunUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Color;
import androidx.preference.PreferenceManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import io.github.codehasan.colorpicker.extensions.Extensions;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;
import com.apk.axml.serializableItems.XMLEntry;

import android.os.Environment;
import com.google.android.material.checkbox.MaterialCheckBox;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class ApkManifestEditor {

    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    final Resources rss;
    private String cachedResKey;
    private List<ResEntry> cachedResTable;

    public ApkManifestEditor(MainActivity context, DialogUtil dialogUtil, UIHelper uiHelper) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        rss = context.rss;
    }

    private void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    private static class ManifestData {
        List<XMLEntry> entries;
        List<ResEntry> res;
    }

    private static int resolveInstallLocIndex(String installLoc) {
        if (installLoc == null || installLoc.isEmpty()) return 3;
        try {
            return Integer.parseInt(installLoc.trim());
        } catch (Exception ignored) {
            String l = installLoc.trim().toLowerCase();
            if (l.startsWith("auto")) return 0;
            if (l.startsWith("internal")) return 1;
            if (l.startsWith("prefer")) return 2;
            return 3;
        }
    }

    /**
     * True when the row is one inlined element line that carries its own
     * attributes inside the tag text (the decoder merges short elements such
     * as {@code <uses-sdk android:minSdkVersion="21" ... />} into a single
     * entry whose value is empty).
     */
    private static boolean isInlinedElement(XMLEntry e) {
        String tag = e.getTag();
        return !"=\"".equals(e.getMiddleTag()) && tag != null && tag.contains("=\"");
    }

    private static final Pattern BARE_AMP = Pattern.compile("&(?!(?:amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);)");

    private static String escapeXmlAttr(String value) {
        if (value == null || value.isEmpty()) return "";
        return BARE_AMP.matcher(value).replaceAll("&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    /** Value of {@code name="..."} inside an inlined element line, or null when absent. */
    private static String inlineAttrValue(String line, String name) {
        if (line == null) return null;
        Matcher m = Pattern.compile("(?:^|\\s)" + Pattern.quote(name) + "=\"([^\"]*)\"").matcher(line);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Reads an attribute's value from either entry form: split attribute rows
     * hold it in the entry value, inlined element lines in the tag text.
     */
    private static String attrValue(XMLEntry e, String attrName) {
        if ("=\"".equals(e.getMiddleTag())) return e.getValue();
        return inlineAttrValue(e.getTag(), attrName);
    }

    /** Rewrites {@code name="..."} inside an inlined element line. */
    private static void setInlineAttr(XMLEntry e, String attrName, String newValue) {
        String tag = e.getTag();
        if (tag == null) return;
        Matcher m = Pattern.compile("(^|\\s)" + Pattern.quote(attrName) + "=\"[^\"]*\"").matcher(tag);
        if (m.find()) {
            e.setTag(tag.substring(0, m.start()) + m.group(1) + attrName + "=\"" + escapeXmlAttr(newValue) + '"'
                    + tag.substring(m.end()));
        }
    }

    /** Inserts or updates {@code name="..."} inside an inlined element line. */
    private static void upsertInlineAttr(XMLEntry e, String attrName, String newValue) {
        String tag = e.getTag();
        if (tag == null) return;
        String safeValue = escapeXmlAttr(newValue);
        Matcher m = Pattern.compile("(^|\\s)" + Pattern.quote(attrName) + "=\"[^\"]*\"").matcher(tag);
        if (m.find()) {
            e.setTag(tag.substring(0, m.start()) + m.group(1) + attrName + "=\"" + safeValue + '"'
                    + tag.substring(m.end()));
            return;
        }
        int selfClose = tag.lastIndexOf("/>");
        if (selfClose >= 0) {
            e.setTag(tag.substring(0, selfClose) + ' ' + attrName + "=\"" + safeValue + '"' + tag.substring(selfClose));
            return;
        }
        int close = tag.lastIndexOf('>');
        if (close >= 0) {
            e.setTag(tag.substring(0, close) + ' ' + attrName + "=\"" + safeValue + '"' + tag.substring(close));
        } else {
            e.setTag(tag + ' ' + attrName + "=\"" + safeValue + '"');
        }
    }

    private static int findApplicationStart(List<XMLEntry> entries) {
        if (entries == null) return -1;
        for (int i = 0; i < entries.size(); i++) {
            XMLEntry e = entries.get(i);
            if ("=\"".equals(e.getMiddleTag()) || e.getTag() == null) continue;
            String t = e.getTag().trim();
            if ("<application".equals(t) || "<application>".equals(t)
                    || "<application/>".equals(t) || t.startsWith("<application ")) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isSingleLineTag(XMLEntry e) {
        String raw = e.getTag();
        if (raw == null || "=\"".equals(e.getMiddleTag())) return false;
        String t = raw.trim();
        return isInlinedElement(e) || t.endsWith("/>") || (t.startsWith("<application ") && t.endsWith(">"));
    }

    private static String readApplicationAttr(List<XMLEntry> entries, String attrName) {
        int appIdx = findApplicationStart(entries);
        if (appIdx < 0) return null;
        XMLEntry appRow = entries.get(appIdx);
        if (isSingleLineTag(appRow)) {
            return inlineAttrValue(appRow.getTag(), attrName);
        }
        for (int i = appIdx + 1; i < entries.size(); i++) {
            XMLEntry e = entries.get(i);
            if (!"=\"".equals(e.getMiddleTag())) break;
            if (attrName.equals(e.getTag().trim())) return e.getValue();
        }
        return null;
    }

    private static boolean upsertApplicationAttr(List<XMLEntry> entries, String attrName, String newValue) {
        int appIdx = findApplicationStart(entries);
        if (appIdx < 0) return false;
        XMLEntry appRow = entries.get(appIdx);
        if (isSingleLineTag(appRow)) {
            upsertInlineAttr(appRow, attrName, newValue);
            return true;
        }
        int lastAttrIdx = appIdx;
        String attrIndent = "        ";
        for (int i = appIdx + 1; i < entries.size(); i++) {
            XMLEntry e = entries.get(i);
            if (!"=\"".equals(e.getMiddleTag())) break;
            lastAttrIdx = i;
            String rawTag = e.getTag();
            int trimStart = 0;
            while (trimStart < rawTag.length() && Character.isWhitespace(rawTag.charAt(trimStart))) trimStart++;
            if (trimStart > 0) attrIndent = rawTag.substring(0, trimStart);
            if (attrName.equals(rawTag.trim())) {
                e.setValue(newValue);
                return true;
            }
        }
        String suffix = "\"";
        if (lastAttrIdx == appIdx) {
            String raw = appRow.getTag();
            int gt = raw.lastIndexOf('>');
            if (gt >= 0) {
                appRow.setTag(raw.substring(0, gt));
                suffix = "\">";
            }
        } else {
            XMLEntry lastAttr = entries.get(lastAttrIdx);
            String end = lastAttr.getEndTag();
            if (end != null && end.endsWith(">")) {
                lastAttr.setEndTag(end.substring(0, end.length() - 1));
                suffix = "\">";
            }
        }
        entries.add(lastAttrIdx + 1, new XMLEntry(attrIndent + attrName, "=\"", newValue, suffix));
        return true;
    }

    /** Deletes {@code name="..."} (with its leading space) from an inlined element line. */
    private static void removeInlineAttr(XMLEntry e, String attrName) {
        String tag = e.getTag();
        if (tag == null) return;
        Matcher m = Pattern.compile("\\s+" + Pattern.quote(attrName) + "=\"[^\"]*\"").matcher(tag);
        if (m.find()) {
            e.setTag(tag.substring(0, m.start()) + tag.substring(m.end()));
        }
    }

    private ManifestData decodeManifestWithRes(File apkFile) {
        ManifestData data = new ManifestData();
        try (ZipFile zf = new ZipFile(apkFile)) {
            FileHeader manifestEntry = zf.getFileHeader("AndroidManifest.xml");
            if (manifestEntry == null) return null;
            List<ResEntry> res = cachedResourceTable(apkFile, zf);
            try (InputStream is = zf.getInputStream(manifestEntry)) {
                data.entries = new aXMLDecoder(is, res).decode();
                data.res = res;
                return data;
            }
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * {@code resources.arsc} parsed from an open zip, memoised per APK revision.
     *
     * <p>Parsing costs ~10 ms for a large table, and every open of the quick-edit dialog, the
     * manifest tree and the icon flow parses it again; caching keeps the dialogs responsive.
     */
    private List<ResEntry> cachedResourceTable(File apkFile, ZipFile zf) {
        String key = apkFile.getPath() + '\n' + apkFile.length() + '\n' + apkFile.lastModified();
        if (key.equals(cachedResKey)) return cachedResTable;
        FileHeader resHeader;
        try {
            resHeader = zf.getFileHeader("resources.arsc");
        } catch (Exception e) {
            return null;
        }
        if (resHeader == null) return null;
        List<ResEntry> res = null;
        try (InputStream ris = zf.getInputStream(resHeader)) {
            res = new ResourceTableParser(ris).parse();
        } catch (Exception ignored) {
        }
        cachedResKey = key;
        cachedResTable = res;
        return res;
    }

    private String resolveLabelRef(String ref, List<ResEntry> res) {
        if (ref == null || res == null) return null;
        String r = ref.trim();
        if (!r.startsWith("@")) return null;
        // @string/name form
        for (ResEntry e : res) {
            if (r.equals(e.getName())) return e.getValue();
        }
        // @0x7F... / @7F... hex form
        try {
            String hex = r.substring(1);
            if (hex.startsWith("0x") || hex.startsWith("0X")) hex = hex.substring(2);
            long id = Long.parseLong(hex, 16);
            for (ResEntry e : res) {
                if ((e.getResourceId() & 0xFFFFFFFFL) == id) {
                    if (e.getValue() != null) return e.getValue();
                    return e.getName();
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private void updateResolvedLabel(TextView resolvedView, String current, List<ResEntry> res) {        if (resolvedView == null) return;
        if (current == null || current.trim().isEmpty() || !current.trim().startsWith("@")) {
            resolvedView.setVisibility(View.GONE);
            return;
        }
        String v = resolveLabelRef(current, res);
        if (v == null || v.isEmpty()) {
            resolvedView.setVisibility(View.GONE);
        } else {
            resolvedView.setVisibility(View.VISIBLE);
            resolvedView.setText(rss.getString(R.string.resolved_value, v));
        }
    }

    private void wireCompressionDropdown(View root) {
        try {
            AutoCompleteTextView compressTv = root.findViewById(R.id.compressLevelTv);
            if (compressTv == null) return;
            List<String> levels = new ArrayList<>();
            for (CompressionLevel cl
                    : CompressionLevel.values()) levels.add(cl.name());
            SharedPreferences defSettings = PreferenceManager.getDefaultSharedPreferences(context);
            compressTv.setText(defSettings.getString(MergeUtil.APK_COMPRESS_LEVEL_KEY,
                    CompressionLevel.NORMAL.name()), false);
            compressTv.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_dropdown_item_1line, levels));
            compressTv.setOnItemClickListener((parent, view, position, id) ->
                    defSettings.edit().putString(MergeUtil.APK_COMPRESS_LEVEL_KEY, levels.get(position)).apply());
        } catch (Exception ignored) { }
    }

    public void showEditManifestDialog(File apkFile) {
        // Decoding reads the whole manifest plus the resource table, so it runs in the
        // background with a progress indicator instead of blocking the UI thread.
        ProgressManager pm = new ProgressManager(context, true)
                .setOperation(R.string.loading)
                .setText(rss.getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                ManifestData manifestData = decodeManifestWithRes(apkFile);
                List<XMLEntry> loadedEntries = manifestData != null ? manifestData.entries : null;
                if (loadedEntries == null && !pm.isCancelling()) loadedEntries = decodeManifest(apkFile);
                final ManifestData data = manifestData;
                final List<XMLEntry> finalEntries = loadedEntries;
                if (pm.isCancelling()) return;
                if (finalEntries == null) {
                    context.handler.post(() -> feedback(R.string.could_not_decode_am));
                    return;
                }
                context.handler.post(() -> showQuickEditDialog(apkFile, finalEntries, data));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showQuickEditDialog(File apkFile, List<XMLEntry> entries, ManifestData manifestData) {
        View quickEditDialog = LayoutInflater.from(context).inflate(R.layout.quick_edit_dialog, null, false);
        quickEditDialog.findViewById(R.id.app_lancer_icon).setOnClickListener(v -> editLauncherIcon(apkFile));

        quickEditDialog.findViewById(R.id.install_location_dropdown);
        AutoCompleteTextView installLocationTextView = quickEditDialog.findViewById(R.id.install_location);
        final List<ResEntry> resEntries = manifestData != null ? manifestData.res : null;

        String installLoc = "";
        TextView pkgNameInput = quickEditDialog.findViewById(R.id.pkgNameInput);
        TextView appNameInput = quickEditDialog.findViewById(R.id.appNameInput);
        TextView appNameResolved = quickEditDialog.findViewById(R.id.appNameResolved);
        TextView verCodeInput = quickEditDialog.findViewById(R.id.verCodeInput);
        TextView verNameInput = quickEditDialog.findViewById(R.id.verNameInput);
        AutoCompleteTextView targetSdk = quickEditDialog.findViewById(R.id.targetSdk);
        AutoCompleteTextView minSdk = quickEditDialog.findViewById(R.id.minSdk);

        final String[] versions = {
                "1 (BASE/SDK 1)", "1.1 (BASE_1_1/SDK 2)", "1.5 (Cupcake/SDK 3)", "1.6 (Donut/SDK 4)",
                "2 (Eclair/SDK 5)", "2.0.1 (Eclair_0_1/SDK 6)", "2.1 (Eclair_MR1/SDK 7)", "2.2 (Froyo/SDK 8)",
                "2.3 (Gingerbread/SDK 9)", "2.3.3 (Gingerbread_MR1/SDK 10)", "3 (Honeycomb/SDK 11)",
                "3.1 (Honeycomb_MR1/SDK 12)", "3.2 (Honeycomb_MR2/SDK 13)", "4 (Ice Cream Sandwich/SDK 14)",
                "4.0.3 (Ice Cream Sandwich_MR1/SDK 15)", "4.1 (Jellybean/SDK 16)", "4.2 (Jellybean_MR1/SDK 17)",
                "4.3 (Jellybean_MR2/SDK 18)", "4.4 (Kitkat/SDK 19)", "4.4W (Kitkat Watch/SDK 20)",
                "5 (Lollipop/SDK 21)", "5.1 (Lollipop_MR1/SDK 22)", "6 (Marshmallow/SDK 23)",
                "7 (Nougat/SDK 24)", "7.1 (Nougat_MR1/SDK 25)", "8 (Oreo/SDK 26)",
                "8.1 (Oreo_MR1/SDK 27)", "9 (Pie/SDK 28)", "10 (Q/SDK 29)",
                "11 (R/SDK 30)", "12 (S/SDK 31)", "12L (S_V2/SDK 32)", "13 (Tiramisu/SDK 33)",
                "14 (Upside Down Cake/SDK 34)", "15 (Vanilla Ice Cream/SDK 35)", "16 (Baklava/SDK 36)", "17 (Cinnamon Bun/SDK 37)"
        };

        String minSdkVersion = "", targetSdkVersion = "", verCode = "", verName = "", appName = "", pkgName = "";
        boolean foundMinSdk = false;
        for (XMLEntry e : entries) {
            String tag = e.getTag();
            String trimmed = tag.trim();
            if ("package".equals(trimmed)) {
                if (pkgNameInput != null) pkgNameInput.setText(pkgName = e.getValue());
                else pkgName = e.getValue();
            } else if (tag.contains("android:installLocation")) {
                installLoc = attrValue(e, "android:installLocation");
            } else if (tag.contains("android:versionCode")) {
                String verCodeValue = attrValue(e, "android:versionCode");
                verCodeInput.setText(verCode = verCodeValue != null ? verCodeValue : "");
            } else if (tag.contains("android:versionName")) {
                String verNameValue = attrValue(e, "android:versionName");
                verNameInput.setText(verName = verNameValue != null ? verNameValue : "");
            } else {
                if (!foundMinSdk && tag.contains("android:minSdkVersion")) {
                    foundMinSdk = true; // Avoid getting wrong minsdk from other property
                    String minSdkValue = attrValue(e, "android:minSdkVersion");
                    minSdkVersion = minSdkValue != null ? minSdkValue : "";
                    try {
                        int minSdkVer = Integer.parseInt(minSdkVersion);
                        if (minSdkVer >= 1 && minSdkVer <= versions.length)
                            minSdk.setText(rss.getString(R.string.android_ver_text, versions[minSdkVer-1], minSdkVer));
                        else minSdk.setText(minSdkVersion);
                    } catch (Exception ignored) { minSdk.setText(minSdkVersion); }
                }
                if (tag.contains("android:targetSdkVersion")) {
                    String targetSdkValue = attrValue(e, "android:targetSdkVersion");
                    targetSdkVersion = targetSdkValue != null ? targetSdkValue : "";
                    try {
                        int targetSdkVer = Integer.parseInt(targetSdkVersion);
                        if (targetSdkVer >= 1 && targetSdkVer <= versions.length)
                            targetSdk.setText(rss.getString(R.string.android_ver_text, versions[targetSdkVer-1], targetSdkVer));
                        else targetSdk.setText(targetSdkVersion);
                    } catch (Exception ignored) { targetSdk.setText(targetSdkVersion); }
                }
            }
        }
        String appLabelValue = readApplicationAttr(entries, "android:label");
        if (appLabelValue != null) {
            appNameInput.setText(appName = appLabelValue);
        }
        // Fallback: package name via PackageManager if manifest decode missed it.
        if ((pkgName == null || pkgName.isEmpty()) && pkgNameInput != null) {
            try {
                PackageInfo pi = context.getPackageManager()
                        .getPackageArchiveInfo(apkFile.getPath(), 0);
                if (pi != null && pi.packageName != null) pkgNameInput.setText(pkgName = pi.packageName);
            } catch (Exception ignored) { }
        }
        updateResolvedLabel(appNameResolved, appName, resEntries);
        if (appNameInput instanceof EditText) {
            appNameInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void afterTextChanged(Editable s) {
                    updateResolvedLabel(appNameResolved, s.toString(), resEntries);
                }
            });
        }
        final String[] minSdkVersionSelected = new String[1];
        final String[] targetSdkVersionSelected = new String[1];
        minSdk.setOnItemClickListener((parent, view, position, id) -> minSdkVersionSelected[0] = (position+1) +"");
        targetSdk.setOnItemClickListener((parent, view, position, id) -> targetSdkVersionSelected[0] = (position+1) +"");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.dropdownitem, versions) {
            @NonNull
            @Override
            public View getView(int position1, @Nullable View convertView, @NonNull ViewGroup parent1) {
                if (convertView == null)
                    convertView = LayoutInflater.from(context).inflate(R.layout.dropdownitem, parent1, false);
                TextView view1 = (TextView) convertView;
                view1.setText(rss.getString(R.string.android_ver_text, versions[position1], position1 + 1));
                return convertView;
            }
        };
        targetSdk.setAdapter(adapter);
        minSdk.setAdapter(adapter);
        String[] items = rss.getStringArray(R.array.install_locations);
        if ("".equals(installLoc)) installLocationTextView.setText(items[3]);
        else {
            int locIdx = 3;
            try {
                locIdx = Integer.parseInt(installLoc.trim());
            } catch (Exception ignored) {
                String l = installLoc.trim().toLowerCase();
                if (l.startsWith("auto")) locIdx = 0;
                else if (l.startsWith("internal")) locIdx = 1;
                else if (l.startsWith("prefer")) locIdx = 2;
            }
            if (locIdx < 0 || locIdx >= items.length) locIdx = 3;
            installLocationTextView.setText(items[locIdx]);
        }

        final String[] installLocationSelected = new String[1];
        installLocationTextView.setOnItemClickListener((parent, view, position, id) -> installLocationSelected[0] = position +"");
        installLocationTextView.setAdapter(new ArrayAdapter<String>(context, R.layout.dropdownitem, items) {
            @NonNull @Override
            public View getView(int position1, @Nullable View convertView, @NonNull ViewGroup parent1) {
                if (convertView == null)
                    convertView = LayoutInflater.from(context).inflate(R.layout.dropdownitem, parent1, false);
                TextView view1 = (TextView) convertView;
                view1.setText(items[position1]);
                return convertView;
            }
        });

        quickEditDialog.findViewById(R.id.editall).setOnClickListener(v -> editAllManifestEntries(apkFile));

        wireCompressionDropdown(quickEditDialog);

        String finalAppName = appName;
        String finalPkgName = pkgName;
        String finalVerCode = verCode;
        String finalVerName = verName;
        String finalTargetSdkVersion = targetSdkVersion;
        String finalMinSdkVersion = minSdkVersion;
        String finalInstallLoc = installLoc;
        final boolean[] sign = new boolean[1];
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        MaterialCheckBox autosign = quickEditDialog.findViewById(R.id.autosign);
        autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        quickEditDialog.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());

        AlertDialog menuDialog = dialogUtil.getDialogBuilder()
                .setTitle((rss.getString(R.string.me_fast_attrs)))
                .setPositiveButton(rss.getString(R.string.done), (dialog, which) -> {
                    CharSequence pkgNameInputText = pkgNameInput != null ? pkgNameInput.getText() : null;
                    String pkgNameSelected = TextUtils.isEmpty(pkgNameInputText) ? "" : pkgNameInputText.toString().trim();
                    boolean pkgNameChanged = !pkgNameSelected.isEmpty() && (!finalPkgName.equals(pkgNameSelected));
                    if (pkgNameChanged && !pkgNameSelected.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) {
                        feedback( rss.getString(R.string.invalid_pkg_name));
                        return;
                    }
                    CharSequence appNameInputText = appNameInput.getText();
                    String appNameSelected = TextUtils.isEmpty(appNameInputText) ? "" : appNameInputText.toString();
                    boolean appNameChanged = (!finalAppName.equals(appNameSelected));

                    CharSequence verCodeInputText = verCodeInput.getText();
                    String verCodeSelected = TextUtils.isEmpty(verCodeInputText) ? "" : verCodeInputText.toString();
                    boolean verCodeChanged = (!finalVerCode.equals(verCodeSelected));

                    CharSequence verNameInputText = verNameInput.getText();
                    String verNameSelected = TextUtils.isEmpty(verNameInputText) ? "" : verNameInputText.toString();
                    boolean verNameChanged = (!finalVerName.equals(verNameSelected));

                    boolean minSdkVersionChanged = minSdkVersionSelected[0] != null && (!finalMinSdkVersion.equals(minSdkVersionSelected[0]));
                    boolean targetSdkVersionChanged = targetSdkVersionSelected[0] != null && (!finalTargetSdkVersion.equals(targetSdkVersionSelected[0]));

                    boolean installLocationChanged = installLocationSelected[0] != null
                            && !installLocationSelected[0].equals(String.valueOf(resolveInstallLocIndex(finalInstallLoc)));
                    StringBuilder sb = new StringBuilder();
                    String[] options = {
                            rss.getString(R.string.me_icon),
                            rss.getString(R.string.pkgName),
                            rss.getString(R.string.appname),
                            rss.getString(R.string.install_location),
                            rss.getString(R.string.version_code),
                            rss.getString(R.string.version_name),
                            rss.getString(R.string.me_min_sdk_v),
                            rss.getString(R.string.me_target_sdk_v),
                            rss.getString(R.string.me_edit_all)
                    };

                    if(pkgNameChanged) sb.append(options[1]).append(", ");
                    if(appNameChanged) sb.append(options[2]).append(", ");
                    if(installLocationChanged) sb.append(options[3]).append(", ");
                    if(verCodeChanged) sb.append(options[4]).append(", ");
                    if(verNameChanged) sb.append(options[5]).append(", ");
                    if(minSdkVersionChanged) sb.append(options[6]).append(", ");
                    if(targetSdkVersionChanged) sb.append(options[7]);
                    sb.append(rss.getString(R.string.me_updated));
                    SignWrapper[] wrapper = new SignWrapper[1];
                    Runnable doEdit = () -> {
                        ProgressManager pm = new ProgressManager(context, false)
                                .setOperation(R.string.saving)
                                .setText(rss.getString(R.string.saving))
                                .setProgress(0, 100)
                                .setCancellable(true)
                                .setHideable(false)
                                .show();

                        Future<?> future = new RunUtil(context.handler, context, sb, true,
                                () -> context.reloadCurrentFolder())
                                .runInBackground(() -> {
                                    try {
                                        pm.control().checkpoint();
                                        boolean foundMinSdk2 = false;
                                        boolean foundInstallLocation = false;
                                        int entryToRemove = -1;
                                        int manifestStart = -1;
                                        int lastManifestAttr = -1;
                                        for (int i = 0, entriesSize = entries.size(); i < entriesSize; i++) {
                                            XMLEntry e = entries.get(i);
                                            String tag = e.getTag();
                                            String trimmed = tag != null ? tag.trim() : "";
                                            if (manifestStart < 0 && ("<manifest".equals(trimmed)
                                                    || "<manifest>".equals(trimmed) || trimmed.startsWith("<manifest "))) {
                                                manifestStart = i;
                                                lastManifestAttr = i;
                                            } else if (manifestStart >= 0 && lastManifestAttr == i - 1
                                                    && "=\"".equals(e.getMiddleTag())) {
                                                lastManifestAttr = i;
                                            }
                                            if (isInlinedElement(e)) {
                                                // One line can carry several edited
                                                // attributes (<uses-sdk
                                                // android:minSdkVersion=.. android:targetSdkVersion=.. />
                                                // is always inlined by the decoder), so every
                                                // pending change is applied to the tag text
                                                // instead of only the first matching one.
                                                if (minSdkVersionChanged && tag.contains("android:minSdkVersion")) {
                                                    setInlineAttr(e, "android:minSdkVersion", minSdkVersionSelected[0]);
                                                    foundMinSdk2 = true;
                                                    tag = e.getTag();
                                                }
                                                if (targetSdkVersionChanged && tag.contains("android:targetSdkVersion")) {
                                                    setInlineAttr(e, "android:targetSdkVersion", targetSdkVersionSelected[0]);
                                                }
                                                continue;
                                            }
                                            if (pkgNameChanged && trimmed.equals("package"))
                                                e.setValue(pkgNameSelected);
                                            else if (verCodeChanged && trimmed.equals("android:versionCode"))
                                                e.setValue(verCodeSelected);
                                            else if (verNameChanged && trimmed.equals("android:versionName"))
                                                e.setValue(verNameSelected);
                                            else if (!foundMinSdk2 && minSdkVersionChanged && trimmed.equals("android:minSdkVersion")) {
                                                foundMinSdk2 = true;
                                                e.setValue(minSdkVersionSelected[0]);
                                            } else if (targetSdkVersionChanged && trimmed.equals("android:targetSdkVersion"))
                                                e.setValue(targetSdkVersionSelected[0]);
                                            else if (installLocationChanged && trimmed.equals("android:installLocation")) {
                                                foundInstallLocation = true;
                                                // Dropdown index 3 = "Default" => remove the attribute.
                                                if (installLocationSelected[0].isEmpty() || "3".equals(installLocationSelected[0])) entryToRemove = i;
                                                else e.setValue(installLocationSelected[0]);
                                            }
                                        }
                                        if (appNameChanged) {
                                            upsertApplicationAttr(entries, "android:label", appNameSelected);
                                        }
                                        if (installLocationChanged) {
                                            if (foundInstallLocation) {
                                                if (entryToRemove >= 0) {
                                                    XMLEntry removed = entries.remove(entryToRemove);
                                                    String end = removed.getEndTag();
                                                    if (end != null && end.endsWith(">") && entryToRemove > 0) {
                                                        XMLEntry prev = entries.get(entryToRemove - 1);
                                                        if ("=\"".equals(prev.getMiddleTag())) {
                                                            prev.setEndTag((prev.getEndTag() != null ? prev.getEndTag() : "\"") + ">");
                                                        } else if (prev.getTag() != null && !prev.getTag().endsWith(">")) {
                                                            prev.setTag(prev.getTag() + ">");
                                                        }
                                                    }
                                                }
                                            } else if (!"3".equals(installLocationSelected[0]) && manifestStart >= 0) {
                                                int insertAt = lastManifestAttr + 1;
                                                String suffix = "\"";
                                                if (lastManifestAttr == manifestStart) {
                                                    XMLEntry mRow = entries.get(manifestStart);
                                                    String raw = mRow.getTag();
                                                    int gt = raw.lastIndexOf('>');
                                                    if (gt >= 0) {
                                                        mRow.setTag(raw.substring(0, gt));
                                                        suffix = "\">";
                                                    }
                                                } else {
                                                    XMLEntry lastAttr = entries.get(lastManifestAttr);
                                                    String end = lastAttr.getEndTag();
                                                    if (end != null && end.endsWith(">")) {
                                                        lastAttr.setEndTag(end.substring(0, end.length() - 1));
                                                        suffix = "\">";
                                                    }
                                                }
                                                entries.add(insertAt, new XMLEntry("    android:installLocation", "=\"", installLocationSelected[0], suffix));
                                            }
                                        }

                                        pm.control().checkpoint();
                                        pm.setProgress(25, 100);
                                        backupApk(apkFile);
                                        pm.setProgress(45, 100);
                                        writeManifestEntries(apkFile, entries, resEntries);
                                        pm.control().checkpoint();
                                        pm.setProgress(sign[0] ? 65 : 100, 100);
                                        if(sign[0]) wrapper[0].signApk(apkFile, pm, 65, 100);
                                        return true;
                                    } catch (Exception e) {
                                        if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                            return false;
                                        }
                                        new ErrorUtil(context).showError(e);
                                        return false;
                                    } finally {
                                        pm.onFinished();
                                        pm.dismiss();
                                    }
                                });
                        pm.bindFuture(future);
                    };
                    if(sign[0]) SignWrapper.requireAuth(context, sw -> {
                        wrapper[0] = sw;
                        doEdit.run();
                    }); else doEdit.run();

                })
                .setNegativeButton(android.R.string.cancel, null)
                .setView(quickEditDialog)
                .create();
        KeyboardUtil.resizeForIme(menuDialog);
        dialogUtil.styleAlertDialog(menuDialog);
    }

    public void editLauncherIcon(File apkFile) {
        FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
        properties.selection_mode = FilePickerDialog.SINGLE_MODE;
        properties.selection_type = FilePickerDialog.FILE_SELECT;
        properties.root = new File(Environment.getExternalStorageDirectory().getPath());
        properties.offset = new File(Environment.getExternalStorageDirectory().getPath());
        properties.preferenceKey = "icon";
        properties.extensions = new String[]{"png", "webp", "jpg", "jpeg"};
        FilePickerDialog fpd = new FilePickerDialog(context, properties);
        fpd.setTitle(context.rss.getString(R.string.select_icon));

        fpd.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || TextUtils.isEmpty(files[0])) return;
            String selectedIconPath = files[0];
            boolean doSign = PreferenceManager.getDefaultSharedPreferences(context).getBoolean("autosign", true);
            SignWrapper[] wrapper = new SignWrapper[1];
            Runnable runIcon = () -> {
                ProgressManager pm = new ProgressManager(context, false)
                        .setOperation(R.string.saving)
                        .setText(context.rss.getString(R.string.loading))
                        .setProgress(0, 100)
                        .setCancellable(true)
                        .setHideable(false)
                        .show();
                Future<?> future = AppExecutors.io().submit(() -> {
                    try {
                        pm.control().checkpoint();
                        IconTargets targets = resolveIconTargets(apkFile);
                        pm.setProgress(20, 100);

                        byte[] iconBytes;
                        try (InputStream is = FileUtils.getInputStream(selectedIconPath)) {
                            iconBytes = readAllBytes(is);
                        } catch (Exception e) {
                            context.handler.post(() -> new ErrorUtil(context).showError(e));
                            return;
                        }

                        if (targets.isEmpty()) {
                            context.handler.post(() -> feedback(R.string.icon_not_found));
                            return;
                        }

                        pm.control().checkpoint();
                        pm.setText(context.rss.getString(R.string.adding, selectedIconPath));
                        backupApk(apkFile);
                        writeLauncherIcon(apkFile, iconBytes, targets);
                        pm.setProgress(45, 100);
                        pm.control().checkpoint();
                        ApkZipAlignUtil.ensureInstallable(apkFile);
                        pm.setProgress(60, 100);
                        String failure = null;
                        int problem = verifyLauncherIcon(apkFile, iconBytes, targets);
                        if (problem != 0) failure = rss.getString(problem);
                        pm.control().checkpoint();
                        boolean willSignIcon = failure == null && doSign && wrapper[0] != null;
                        pm.setProgress(willSignIcon ? 65 : 100, 100);
                        if (willSignIcon) {
                            wrapper[0].signApk(apkFile, pm, 65, 100);
                        }
                        pm.setProgress(100, 100);
                        String msg = failure;
                        context.handler.post(() -> {
                            if (msg != null) {
                                feedback(msg);
                            } else {
                                feedback(R.string.icon_changed);
                                try {
                                    context.refreshAllPanes();
                                } catch (Exception ignored) {
                                }
                            }
                        });
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                            context.handler.post(() -> feedback(R.string.cancelled));
                            return;
                        }
                        context.handler.post(() -> new ErrorUtil(context).showError(e));
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                });
                pm.bindFuture(future);
            };
            if (doSign) {
                SignWrapper.requireAuth(context, sw -> {
                    wrapper[0] = sw;
                    runIcon.run();
                });
            } else {
                runIcon.run();
            }
        });
        fpd.show();
    }

    /**
     * Re-reads the APK after writing to confirm every icon entry now holds the new bytes and
     * that each re-pointed resource-table entry really resolves to a bitmap.
     *
     * @return a string resource id describing the problem, or null when everything is in place
     */
    private int verifyLauncherIcon(File apkFile, byte[] iconBytes, IconTargets targets) {
        Set<String> expect = new HashSet<>(targets.rasterPaths);
        for (String xmlPath : targets.xmlPaths) expect.add(toBitmapPath(xmlPath));
        if (expect.isEmpty()) return R.string.icon_not_found;

        byte[] arsc = null;
        try (ZipFile zf = new ZipFile(apkFile)) {
            for (String path : expect) {
                FileHeader h = zf.getFileHeader(path);
                if (h == null) return R.string.icon_not_found;
                byte[] actual;
                try (InputStream is = zf.getInputStream(h)) {
                    actual = readAllBytes(is);
                }
                if (!Arrays.equals(iconBytes, actual)) return R.string.icon_not_found;
            }
            if (!targets.xmlPaths.isEmpty()) arsc = readZipEntry(apkFile, "resources.arsc");
        } catch (Exception e) {
            return R.string.icon_not_found;
        }
        if (arsc != null) {
            for (String xmlPath : targets.xmlPaths) {
                if (containsBytes(arsc, (toBitmapPath(xmlPath) + "\0").getBytes(StandardCharsets.UTF_8))) continue;
                if (containsBytes(arsc, toUtf16Le(toBitmapPath(xmlPath) + "\0"))) continue;
                return R.string.icon_not_found;
            }
        }
        return 0;
    }

    private static boolean containsBytes(byte[] haystack, byte[] needle) {
        int end = haystack.length - needle.length;
        outer:
        for (int i = 0; i <= end; i++) {
            for (int j = 0; j < needle.length; j++) if (haystack[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }

    /**
     * Writes the new icon: raster files are overwritten in place, and every icon stored as
     * compiled drawable XML (typically {@code res/mipmap-anydpi-v26/ic_launcher.xml} for
     * adaptive icons) has its resource-table entry re-pointed at a bitmap that is added
     * alongside it.
     */
    private void writeLauncherIcon(File apkFile, byte[] iconBytes, IconTargets targets) throws IOException {
        // Read the table before any rewrite so the bytes analysed are the ones patched.
        Set<String> patched = new HashSet<>();
        byte[] patchedArsc = targets.xmlPaths.isEmpty() ? null
                : rePointIconEntriesToBitmap(readZipEntry(apkFile, "resources.arsc"), targets.xmlPaths, patched);

        for (String path : targets.rasterPaths) {
            replaceZipEntry(apkFile, path, new ByteArrayInputStream(iconBytes));
        }
        // Re-pointed entries now resolve to these paths, so the launcher decodes them as bitmaps.
        for (String xmlPath : targets.xmlPaths) {
            if (!patched.contains(xmlPath)) continue;
            replaceZipEntry(apkFile, toBitmapPath(xmlPath), new ByteArrayInputStream(iconBytes));
        }
        if (patchedArsc != null) {
            replaceZipEntry(apkFile, "resources.arsc", new ByteArrayInputStream(patchedArsc));
        }
    }

    private static String toBitmapPath(String xmlPath) {
        return xmlPath.substring(0, xmlPath.length() - 4) + ".png";
    }

    /**
     * Rewrites each icon path string in the resource table from ".xml" to ".png" in place.
     *
     * <p>Only the extension changes, so every string keeps its exact length and the pool's
     * lengths and offsets are untouched. The config the resource is filed under
     * ({@code anydpi-v26} for adaptive icons) is untouched, so the platform still selects the
     * same entry but now decodes it as a bitmap.
     *
     * @param patched receives the paths that were successfully rewritten
     * @return the new table bytes, or null when nothing could be rewritten
     */
    private byte[] rePointIconEntriesToBitmap(byte[] arsc, List<String> xmlPaths, Set<String> patched) {
        if (arsc == null || arsc.length == 0) return null;
        byte[] out = arsc;
        for (String path : xmlPaths) {
            String bitmapPath = toBitmapPath(path);
            if (bitmapPath.length() != path.length()) continue;
            for (boolean utf16 : new boolean[]{false, true}) {
                byte[] from = pathBytes(path + "\0", utf16);
                byte[] to = pathBytes(bitmapPath + "\0", utf16);
                byte[] res = replaceBytes(out, from, to);
                if (res != null) {
                    out = res;
                    patched.add(path);
                    break;
                }
            }
        }
        return out == arsc ? null : out;
    }

    private static byte[] pathBytes(String s, boolean utf16) {
        return utf16 ? toUtf16Le(s) : s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] toUtf16Le(String s) {
        byte[] out = new byte[s.length() * 2];
        for (int i = 0; i < s.length(); i++) {
            out[i * 2] = (byte) (s.charAt(i) & 0xFF);
            out[i * 2 + 1] = (byte) (s.charAt(i) >> 8);
        }
        return out;
    }

    /** Replaces every occurrence of {@code from} with {@code to}; both must be the same length. */
    private static byte[] replaceBytes(byte[] src, byte[] from, byte[] to) {
        if (from.length != to.length || from.length == 0) return null;
        List<Integer> positions = new ArrayList<>();
        int end = src.length - from.length;
        outer:
        for (int i = 0; i <= end; i++) {
            for (int j = 0; j < from.length; j++) {
                if (src[i + j] != from[j]) continue outer;
            }
            positions.add(i);
        }
        if (positions.isEmpty()) return null;
        byte[] out = src.clone();
        for (int p : positions) System.arraycopy(to, 0, out, p, to.length);
        return out;
    }

    private byte[] readZipEntry(File apkFile, String entry) {
        try (ZipFile zf = new ZipFile(apkFile)) {
            FileHeader h = zf.getFileHeader(entry);
            if (h == null) return null;
            try (InputStream is = zf.getInputStream(h)) {
                return readAllBytes(is);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Resolves the launcher icon files that the launcher actually reads, using the resource
     * table rather than guessing from the manifest's {@code android:icon} value alone.
     *
     * <p>The resource table lists every density/API variant of the icon, which is what makes
     * adaptive icons ({@code res/mipmap-anydpi-v26/ic_launcher.xml}) show up here; those are
     * what modern launchers load on API 26+ and what a PNG-only edit misses.
     */
    private IconTargets resolveIconTargets(File apkFile) {
        IconTargets targets = new IconTargets();
        try (ZipFile zf = new ZipFile(apkFile)) {
            FileHeader manifestEntry = zf.getFileHeader("AndroidManifest.xml");
            if (manifestEntry == null) return targets;

            // Same resource table the quick-edit dialog uses, read from this open zip rather
            // than through APKParser.parse(), which holds a second descriptor on the APK.
            List<ResEntry> decodedResources = cachedResourceTable(apkFile, zf);

            List<XMLEntry> entries;
            try (InputStream mis = zf.getInputStream(manifestEntry)) {
                entries = new aXMLDecoder(mis, decodedResources).decode();
            }

            // Only the <application> element's own icons. Nested <service>/<activity>/
            // <receiver> elements may declare their own android:icon, which must be left alone.
            Set<String> refs = new HashSet<>();
            boolean inApplication = false;
            boolean pastAppAttributes = false;
            for (XMLEntry e : entries) {
                String raw = e.getTag();
                if (raw == null) continue;
                String t = raw.trim();
                if ("=\"".equals(e.getMiddleTag())) {
                    // attribute entry, emitted right after its element's start tag
                    if (inApplication && !pastAppAttributes && e.getValue() != null
                            && (t.equals("android:icon") || t.equals("android:roundIcon"))) {
                        refs.add(e.getValue());
                    }
                    continue;
                }
                if (isSingleLineTag(e) && t.startsWith("<application")) {
                    String iconRef = inlineAttrValue(raw, "android:icon");
                    if (iconRef != null) refs.add(iconRef);
                    String roundRef = inlineAttrValue(raw, "android:roundIcon");
                    if (roundRef != null) refs.add(roundRef);
                    break;
                }
                if (t.equals("<application") || t.equals("<application>")) {
                    inApplication = true;
                    pastAppAttributes = false;
                } else if (t.equals("</application>")) {
                    break;
                } else if (inApplication) {
                    // first nested element: the application's own attributes are done
                    pastAppAttributes = true;
                }
            }
            if (refs.isEmpty()) return targets;

            List<ResEntry> iconEntries = new ArrayList<>();
            if (decodedResources != null) {
                Set<String> wanted = new HashSet<>();
                for (String ref : refs) {
                    if (ref.startsWith("@") && ref.indexOf('/') > 0) wanted.add(ref);
                }
                if (wanted.isEmpty()) {
                    // Reference decoded to a raw id (no resource name available): match on id.
                    Set<Integer> ids = new HashSet<>();
                    for (String ref : refs) {
                        if (ref.startsWith("@")) {
                            try {
                                ids.add((int) Long.parseLong(ref.substring(1).replaceAll("[^0-9a-fA-F]", ""), 16));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                    for (ResEntry e : decodedResources) {
                        if (ids.contains(e.getResourceId())) iconEntries.add(e);
                    }
                } else {
                    for (ResEntry e : decodedResources) {
                        if (wanted.contains(e.getName())) iconEntries.add(e);
                    }
                }
                if (iconEntries.isEmpty()) return targets;
            }

            for (ResEntry e : iconEntries) addIconPath(zf, targets, e.getValue());

            // An adaptive icon (res/mipmap-anydpi-v26/ic_launcher.xml) composes a background and
            // a foreground drawable. Both layers must be replaced too, otherwise the launcher
            // keeps drawing the old artwork through whichever layer was not touched.
            for (String xmlPath : new ArrayList<>(targets.xmlPaths)) {
                for (String layerRef : readDrawableRefs(zf, xmlPath)) {
                    for (ResEntry e : decodedResources != null ? decodedResources : new ArrayList<ResEntry>()) {
                        if (layerRef.equals(e.getName())) addIconPath(zf, targets, e.getValue());
                    }
                }
            }

            if (targets.isEmpty()) {
                // Resource table carries no file paths: fall back to matching files by name.
                Set<String> stems = new HashSet<>();
                for (ResEntry e : iconEntries) {
                    String n = e.getName();
                    if (n != null && n.startsWith("@") && n.contains("/")) stems.add(n.substring(n.lastIndexOf('/') + 1));
                }
                if (!stems.isEmpty()) {
                    for (FileHeader fh : zf.getFileHeaders()) {
                        if (fh.isDirectory() || fh.getFileName() == null) continue;
                        String path = fh.getFileName();
                        int slash = path.lastIndexOf('/');
                        if (slash < 0) continue;
                        String base = path.substring(slash + 1);
                        int dot = base.lastIndexOf('.');
                        if (dot < 0) continue;
                        String stem = base.substring(0, dot);
                        String ext = base.substring(dot + 1).toLowerCase(Locale.ROOT);
                        if (stems.contains(stem) && isIconImageExt(ext)) targets.rasterPaths.add(path);
                    }
                }
            }
        } catch (Exception ignored) {}
        return targets;
    }

    /**
     * Reads the {@code android:drawable} references out of an adaptive-icon XML, i.e. its
     * background and foreground layers. The file is compiled AXML, so it is decoded first.
     */
    private List<String> readDrawableRefs(ZipFile zf, String xmlPath) {
        List<String> refs = new ArrayList<>();
        try (InputStream is = zf.getInputStream(zf.getFileHeader(xmlPath))) {
            for (XMLEntry e : new aXMLDecoder(is).decode()) {
                if ("android:drawable".equals(e.getTag() == null ? null : e.getTag().trim())
                        && e.getValue() != null) {
                    refs.add(e.getValue());
                }
            }
        } catch (Exception ignored) {
        }
        return refs;
    }

    private static boolean isIconImageExt(String ext) {
        return "png".equals(ext) || "webp".equals(ext) || "jpg".equals(ext) || "jpeg".equals(ext);
    }

    /** Buckets one icon path; a ".xml" entry must be re-pointed, not overwritten with image bytes. */
    private void addIconPath(ZipFile zf, IconTargets targets, String path) {
        if (path == null || !path.startsWith("res/")) return;
        if (targets.rasterPaths.contains(path) || targets.xmlPaths.contains(path)) return;
        boolean present;
        try {
            FileHeader h = zf.getFileHeader(path);
            present = h != null && !h.isDirectory();
        } catch (Exception e) {
            return;
        }
        if (!present) return;
        if (path.toLowerCase(Locale.ROOT).endsWith(".xml")) targets.xmlPaths.add(path);
        else {
            int dot = path.lastIndexOf('.');
            if (dot >= 0 && isIconImageExt(path.substring(dot + 1).toLowerCase(Locale.ROOT))) {
                targets.rasterPaths.add(path);
            }
        }
    }

    /**
     * Everything needed to rewrite a launcher icon.
     *
     * <p>{@code rasterPaths} are files the platform already treats as bitmaps. {@code xmlPaths}
     * are icon files stored as compiled drawable XML - typically
     * {@code res/mipmap-anydpi-v26/ic_launcher.xml} - which the resource loader inflates as XML
     * and so cannot simply be replaced with image bytes; they are re-pointed at a bitmap file
     * through the resource table instead.
     */
    private static final class IconTargets {
        private final List<String> rasterPaths = new ArrayList<>();
        private final List<String> xmlPaths = new ArrayList<>();

        private boolean isEmpty() {
            return rasterPaths.isEmpty() && xmlPaths.isEmpty();
        }
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /**
     * Creates {@code apkFile + ".bak"} before the first edit of an APK so it holds the real
     * original. Later edits (icon change, then a manifest save, ...) must not overwrite an
     * existing backup with an already-modified APK, which is what made backups useless.
     */
    private void backupApk(File apkFile) {
        if (!UiPrefs.genBackup(context)) return;
        File bak = new File(apkFile.getPath() + ".bak");
        if (bak.exists()) return;
        try {
            FileUtils.backupCopy(apkFile, bak);
        } catch (Exception ignored) {
        }
    }

    public void editAllManifestEntries(File apkFile) {
        AppExecutors.io().execute(() -> {
            try {
                ManifestData data = decodeManifestWithRes(apkFile);
                List<XMLEntry> entries = data != null ? data.entries : null;
                List<ResEntry> resEntries = data != null ? data.res : null;
                if (entries == null) entries = decodeManifest(apkFile);
                if (entries == null) {
                    context.handler.post(() -> feedback( R.string.could_not_decode_am));
                    return;
                }
                List<XMLEntry> finalEntries = entries;
                context.handler.post(() -> showManifestTreeDialog(apkFile, finalEntries, resEntries));
            } catch (Exception e) {
                context.handler.post(() -> new ErrorUtil(context).showError(e));
            }
        });
    }

    private static boolean isToggleableEntry(XMLEntry entry) {
        if ("=\"".equals(entry.getMiddleTag())) return true;
        return isInlinedElement(entry) && inlineAttrValue(entry.getTag(), "android:name") != null;
    }

    @SuppressLint("SetTextI18n")
    private void showManifestTreeDialog(File apkFile, List<XMLEntry> entries, List<ResEntry> resEntries) {
        ListView listView = new ListView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec,
                        KeyboardUtil.boundedHeightSpec(this, heightMeasureSpec, 0.55f));
            }
        };
        listView.setDividerHeight(1);

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount()          { return entries.size(); }
            @Override public Object getItem(int p)   { return entries.get(p); }
            @Override public long getItemId(int p)   { return p; }

            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                LinearLayout row;
                TextView label;
                CheckBox disableChk;
                ImageView editBtn;

                if (convertView == null) {
                    row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setPadding(8, 8, 8, 8);

                    disableChk = new CheckBox(context);
                    disableChk.setTag("chk");
                    disableChk.setPaddingRelative(0, 0, 8, 0);

                    label = new TextView(context);
                    label.setTag("lbl");
                    label.setTextSize(12);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    label.setLayoutParams(lp);
                    label.setSingleLine(false);
                    ColorUtil.setTextViewColor(label, Color.WHITE);

                    editBtn = new ImageView(context);
                    editBtn.setTag("btn");
                    editBtn.setImageResource(android.R.drawable.ic_menu_edit);
                    editBtn.setPaddingRelative(8, 0, 0, 0);

                    row.addView(disableChk);
                    row.addView(label);
                    row.addView(editBtn);
                    convertView = row;
                } else {
                    row        = (LinearLayout) convertView;
                    disableChk = row.findViewWithTag("chk");
                    label      = row.findViewWithTag("lbl");
                    editBtn    = row.findViewWithTag("btn");
                }

                XMLEntry entry = entries.get(pos);
                String text = entry.getText();
                label.setText(text);

                boolean toggleable = isToggleableEntry(entry);
                boolean isDisabled = toggleable && isDisabledEntry(entry);
                disableChk.setOnCheckedChangeListener(null);
                disableChk.setVisibility(toggleable ? View.VISIBLE : View.INVISIBLE);
                disableChk.setEnabled(toggleable);
                disableChk.setChecked(isDisabled);
                if (toggleable) {
                    disableChk.setOnCheckedChangeListener((btn, checked) -> {
                        toggleDisabled(entry, checked);
                        label.setText(entry.getText());
                    });
                }

                editBtn.setOnClickListener(v -> showEntryEditDialog(apkFile, entries, entry, this::notifyDataSetChanged));

                return convertView;
            }
        };

        listView.setAdapter(adapter);

        AlertDialog d = dialogUtil.getDialogBuilder()
                .setTitle(rss.getString(R.string.me_edit_entries))
                .setView(listView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(rss.getString(R.string.me_save_all), (dlg, w) -> {
                    boolean doSign = PreferenceManager.getDefaultSharedPreferences(context).getBoolean("autosign", true);
                    SignWrapper[] wrapper = new SignWrapper[1];
                    Runnable saveTask = () -> {
                        ProgressManager pm = new ProgressManager(context, false)
                                .setOperation(R.string.saving)
                                .setFile(apkFile.getName())
                                .setText(rss.getString(R.string.saving))
                                .setProgress(0, 100)
                                .setCancellable(true)
                                .setHideable(false)
                                .show();
                        Future<?> future = AppExecutors.io().submit(() -> {
                            try {
                                pm.control().checkpoint();
                                pm.setProgress(10, 100);
                                backupApk(apkFile);
                                pm.control().checkpoint();
                                pm.setProgress(30, 100);
                                writeManifestEntries(apkFile, entries, resEntries);
                                boolean willSign = doSign && wrapper[0] != null;
                                pm.setProgress(willSign ? 60 : 100, 100);
                                if (willSign) {
                                    pm.control().checkpoint();
                                    pm.setText(rss.getString(R.string.signing, apkFile.getName()));
                                    wrapper[0].signApk(apkFile, pm, 60, 100);
                                }
                                context.handler.post(() -> {
                                    try { context.refreshAllPanes(); } catch (Exception ignored) {}
                                    feedback(rss.getString(R.string.me_manifest_saved));
                                });
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                    context.handler.post(() -> feedback(R.string.cancelled));
                                } else {
                                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                                }
                            } finally {
                                pm.onFinished();
                                pm.dismiss();
                            }
                        });
                        pm.bindFuture(future);
                    };
                    if (doSign) {
                        SignWrapper.requireAuth(context, sw -> {
                            wrapper[0] = sw;
                            saveTask.run();
                        });
                    } else {
                        saveTask.run();
                    }
                })
                .create();
        KeyboardUtil.resizeForIme(d);
        dialogUtil.styleAlertDialog(d);
    }

    private boolean isDisabledEntry(XMLEntry entry) {
        if ("=\"".equals(entry.getMiddleTag())) {
            String val = entry.getValue();
            return val != null && val.startsWith(DISABLED_PREFIX);
        }
        if (isInlinedElement(entry)) {
            String name = inlineAttrValue(entry.getTag(), "android:name");
            return name != null && name.startsWith(DISABLED_PREFIX);
        }
        return false;
    }

    private void toggleDisabled(XMLEntry entry, boolean disable) {
        // Inlined element lines keep their name in the tag text; the toggle
        // only makes sense for entries that have one (permission lines).
        boolean inline = isInlinedElement(entry);
        String current = inline ? inlineAttrValue(entry.getTag(), "android:name") : entry.getValue();
        if (current == null) current = "";
        if (disable) {
            if (!current.startsWith(DISABLED_PREFIX)) {
                if (inline) setInlineAttr(entry, "android:name", DISABLED_PREFIX + current);
                else entry.setValue(DISABLED_PREFIX + current);
            }
        } else {
            if (current.startsWith(DISABLED_PREFIX)) {
                String restored = current.substring(DISABLED_PREFIX.length());
                if (inline) setInlineAttr(entry, "android:name", restored);
                else entry.setValue(restored);
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private void showEntryEditDialog(File apkFile,
                                     List<XMLEntry> entries,
                                     XMLEntry entry,
                                     Runnable onEdited) {

        boolean inline = isInlinedElement(entry);
        // Inlined lines are edited as raw text: their value slot is empty.
        String current = inline ? entry.getTag() : entry.getValue();
        String rawValue = current != null ? current.replace(DISABLED_PREFIX, "") : "";
        boolean wasDisabled = isDisabledEntry(entry);

        EditText input = new EditText(context);
        input.setText(rawValue);
        uiHelper.styleEditText(input);

        AlertDialog d = dialogUtil.getDialogBuilder()
                .setTitle(rss.getString(R.string.me_edit_prefix, entry.getMiddleTag().trim()))
                .setView(UiFields.wrap(context, input, null, 16))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dlg, w) -> {
                    String newVal = input.getText().toString();
                    if (inline) {
                        entry.setTag(newVal);
                        // A stripped disabled marker only had somewhere to live
                        // when the line carries the name it applies to.
                        if (wasDisabled && newVal.contains("android:name=\"")) {
                            String name = inlineAttrValue(newVal, "android:name");
                            if (name != null && !name.isEmpty() && !name.startsWith(DISABLED_PREFIX)) {
                                setInlineAttr(entry, "android:name", DISABLED_PREFIX + name);
                            }
                        }
                    } else {
                        entry.setValue(wasDisabled && !newVal.startsWith(DISABLED_PREFIX) ? DISABLED_PREFIX + newVal : newVal);
                    }
                    if (onEdited != null) onEdited.run();
                })
                .create();
        dialogUtil.styleAlertDialog(d);
    }

    private List<XMLEntry> decodeManifest(File apkFile) {
        try (ZipFile zf = new ZipFile(apkFile)) {
            FileHeader manifestEntry = zf.getFileHeader("AndroidManifest.xml");
            if (manifestEntry == null) return null;
            try (InputStream is = zf.getInputStream(manifestEntry)) {
                return new aXMLDecoder(is).decode();
            }
        } catch (Exception e) {
            return null;
        }
    }

    public String readManifestAttrValue(File apkFile, String attrName) {
        List<XMLEntry> entries = decodeManifest(apkFile);
        if (entries == null) return "";
        String v = readApplicationAttr(entries, attrName);
        if (v != null) return v;
        for (XMLEntry e : entries) {
            if ("=\"".equals(e.getMiddleTag()) && attrName.equals(e.getTag().trim())) {
                return e.getValue() != null ? e.getValue() : "";
            }
            if (isInlinedElement(e)) {
                String iv = inlineAttrValue(e.getTag(), attrName);
                if (iv != null) return iv;
            }
        }
        return "";
    }

    public void writeManifestAttrValue(File apkFile, String attrName, String newValue) throws Exception {
        ManifestData data = decodeManifestWithRes(apkFile);
        List<XMLEntry> entries = data != null ? data.entries : decodeManifest(apkFile);
        List<ResEntry> res = data != null ? data.res : null;
        if (entries == null) throw new IOException(rss.getString(R.string.me_decode_fail));

        boolean found = false;
        if (readApplicationAttr(entries, attrName) != null) {
            found = upsertApplicationAttr(entries, attrName, newValue);
        }
        if (!found) {
            for (XMLEntry e : entries) {
                if ("=\"".equals(e.getMiddleTag()) && attrName.equals(e.getTag().trim())) {
                    e.setValue(newValue);
                    found = true;
                } else if (isInlinedElement(e) && inlineAttrValue(e.getTag(), attrName) != null) {
                    setInlineAttr(e, attrName, newValue);
                    found = true;
                }
            }
        }
        boolean nonApplicationAttr = "package".equals(attrName)
                || "android:versionCode".equals(attrName)
                || "android:versionName".equals(attrName)
                || "android:installLocation".equals(attrName)
                || "android:minSdkVersion".equals(attrName)
                || "android:targetSdkVersion".equals(attrName)
                || "android:maxSdkVersion".equals(attrName)
                || "android:compileSdkVersion".equals(attrName)
                || "android:compileSdkVersionCodename".equals(attrName)
                || "android:sharedUserId".equals(attrName);
        if (!found && !nonApplicationAttr) {
            found = upsertApplicationAttr(entries, attrName, newValue);
        }
        if (!found) {
            throw new IOException(rss.getString(R.string.me_attr_missing, attrName));
        }
        backupApk(apkFile);
        writeManifestEntries(apkFile, entries, res);
    }

    public void removeManifestAttr(File apkFile, String attrName) throws Exception {
        List<XMLEntry> entries = decodeManifest(apkFile);
        if (entries == null) throw new IOException(rss.getString(R.string.me_decode_fail));
        for (int i = 0, listSize = entries.size(); i < listSize; i++) {
            XMLEntry item = entries.get(i);
            if (!item.getTag().contains(attrName)) continue;
            // An inlined line holds the whole element; deleting the row would
            // take the element with it, so only the attribute is stripped.
            if (isInlinedElement(item)) removeInlineAttr(item, attrName);
            else entries.remove(i);
        }
        writeManifestEntries(apkFile, entries);
    }

    /** Prefix marking a permission ineffective while keeping it declared (and re-listable). */
    public static final String DISABLED_PREFIX = "__DISABLED__";

    /**
     * Enables/disables permissions non-destructively in a single decode/encode pass.
     * Disabling prefixes the permission name so the system ignores it, while it stays
     * declared and therefore keeps showing up in this dialog for re-enabling.
     * Returns the number of changed permissions.
     */
    public int setPermissionsDisabled(File apkFile, List<String> toDisable, List<String> toEnable) throws Exception {
        ManifestData data = decodeManifestWithRes(apkFile);
        List<XMLEntry> entries = data != null ? data.entries : null;
        List<ResEntry> res = data != null ? data.res : null;
        if (entries == null) entries = decodeManifest(apkFile);
        if (entries == null) throw new IOException(rss.getString(R.string.me_decode_fail));
        Set<String> disableSet = new HashSet<>(toDisable);
        Set<String> enableSet = new HashSet<>(toEnable);
        int changed = 0;
        // Decoder emits "<uses-permission" open row followed by attribute rows
        // ("    android:name=\"...\"" merged with "/>"). Toggle the name value in place.
        for (int i = entries.size() - 1; i >= 0; i--) {
            XMLEntry item = entries.get(i);
            String tag = item.getTag();
            if (tag == null || !tag.contains("uses-permission")) continue;
            String trimmed = tag.trim();
            boolean isElementStart = trimmed.startsWith("<");
            if (!isElementStart) continue;
            int end = i;
            // Span extends over following attribute rows until next element start/end row.
            int j = i + 1;
            while (j < entries.size()) {
                String nt = entries.get(j).getTag();
                if (nt == null) break;
                String ntrim = nt.trim();
                if (ntrim.startsWith("<") || ntrim.startsWith("</")) break;
                end = j;
                j++;
            }
            for (int k = i; k <= end; k++) {
                XMLEntry attr = entries.get(k);
                String at = attr.getTag();
                if (at == null || !at.contains("android:name")) continue;
                boolean inline = isInlinedElement(attr);
                // Inlined <uses-permission android:name="..." /> lines carry
                // the name in the tag text; split rows in the entry value.
                String v = inline ? inlineAttrValue(at, "android:name") : attr.getValue();
                if (v == null || v.isEmpty()) continue;
                if (disableSet.contains(v)) {
                    if (inline) setInlineAttr(attr, "android:name", DISABLED_PREFIX + v);
                    else attr.setValue(DISABLED_PREFIX + v);
                    changed++;
                } else if (v.startsWith(DISABLED_PREFIX)
                        && enableSet.contains(v.substring(DISABLED_PREFIX.length()))) {
                    String restored = v.substring(DISABLED_PREFIX.length());
                    if (!restored.isEmpty()) {
                        if (inline) setInlineAttr(attr, "android:name", restored);
                        else attr.setValue(restored);
                        changed++;
                    }
                }
            }
        }
        if (changed > 0) {
            backupApk(apkFile);
            writeManifestEntries(apkFile, entries, res);
        }
        return changed;
    }

    /**
     * Permanently deletes matching permission entries (both enabled and disabled forms).
     * Returns the number of removed permissions.
     */
    public int removeManifestPermissions(File apkFile, List<String> perms) throws Exception {
        ManifestData data = decodeManifestWithRes(apkFile);
        List<XMLEntry> entries = data != null ? data.entries : null;
        List<ResEntry> res = data != null ? data.res : null;
        if (entries == null) entries = decodeManifest(apkFile);
        if (entries == null) throw new IOException(rss.getString(R.string.me_decode_fail));
        Set<String> targets = new HashSet<>(perms);
        int removed = 0;
        // Decoder emits "<uses-permission" open row followed by attribute rows
        // ("    android:name=\"...\"" merged with "/>"). Remove the whole span.
        for (int i = entries.size() - 1; i >= 0; i--) {
            XMLEntry item = entries.get(i);
            String tag = item.getTag();
            if (tag == null || !tag.contains("uses-permission")) continue;
            String trimmed = tag.trim();
            boolean isElementStart = trimmed.startsWith("<");
            if (!isElementStart) continue;
            int end = i;
            // Span extends over following attribute rows until next element start/end row.
            int j = i + 1;
            while (j < entries.size()) {
                String nt = entries.get(j).getTag();
                if (nt == null) break;
                String ntrim = nt.trim();
                if (ntrim.startsWith("<") || ntrim.startsWith("</")) break;
                end = j;
                j++;
            }
            boolean match = targets.contains(item.getValue());
            if (!match) {
                for (int k = i; k <= end; k++) {
                    XMLEntry attr = entries.get(k);
                    String at = attr.getTag();
                    if (at == null || !at.contains("android:name")) continue;
                    // Inlined <uses-permission android:name="..." /> lines carry
                    // the name in the tag text, not in the entry value.
                    String v = isInlinedElement(attr) ? inlineAttrValue(at, "android:name") : attr.getValue();
                    if (v != null && targets.contains(v)) {
                        match = true;
                        break;
                    }
                }
            }
            if (match) {
                // An inlined line is the whole element; removing it removes
                // exactly the one permission.
                if (isInlinedElement(item)) entries.remove(i);
                else for (int k = end; k >= i; k--) entries.remove(k);
                removed++;
            }
        }
        if (removed > 0) {
            backupApk(apkFile);
            writeManifestEntries(apkFile, entries, res);
        }
        return removed;
    }

    private interface PermissionOp {
        int apply() throws Exception;
    }

    private void runPermissionOp(File apkFile, PermissionOp op, int doneMsgRes,
                                 boolean[] sign, SignWrapper[] wrapper) {
        Runnable doEdit = () -> {
            ProgressManager pm2 = new ProgressManager(context, false)
                    .setOperation(R.string.saving)
                    .setText(rss.getString(R.string.saving))
                    .setProgress(0, 100)
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> future = AppExecutors.io().submit(() -> {
                try {
                    pm2.control().checkpoint();
                    pm2.setProgress(20, 100);
                    int changed;
                    try {
                        changed = op.apply();
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e) || pm2.isCancelling()) {
                            return;
                        }
                        new ErrorUtil(context).showError(e);
                        return;
                    }
                    pm2.control().checkpoint();
                    boolean willSign = changed > 0 && sign[0];
                    pm2.setProgress(willSign ? 65 : 100, 100);
                    if (willSign) wrapper[0].signApk(apkFile, pm2, 65, 100);
                    int done = changed;
                    context.handler.post(() -> {
                        feedback( rss.getString(doneMsgRes, done));
                        try { context.refreshAllPanes(); }
                        catch (Exception ignored) {
                            context.loadFolderInPane(apkFile.getParentFile(), true);
                        }
                    });
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e) || pm2.isCancelling()) {
                        context.handler.post(() -> feedback(R.string.cancelled));
                        return;
                    }
                    new ErrorUtil(context).showError(e);
                } finally {
                    pm2.onFinished();
                    pm2.dismiss();
                }
            });
            pm2.bindFuture(future);
        };
        if (sign[0]) SignWrapper.requireAuth(context, sw -> {
            wrapper[0] = sw;
            doEdit.run();
        });
        else doEdit.run();
    }

    private static final class PermEditItem {
        final String baseName;
        final boolean origDisabled;
        final ApkPermissionAnalyzer.Entry entry;
        boolean wantEnabled;

        PermEditItem(String baseName, boolean origDisabled, ApkPermissionAnalyzer.Entry entry) {
            this.baseName = baseName;
            this.origDisabled = origDisabled;
            this.entry = entry;
            this.wantEnabled = !origDisabled;
        }
    }

    public void showPermissionsDialog(File apkFile) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.loading)
                .setText(rss.getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            List<PermEditItem> items;
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                PackageInfo pi = context.getPackageManager().getPackageArchiveInfo(
                        apkFile.getPath(), PackageManager.GET_PERMISSIONS);
                String[] perms = pi == null ? null : pi.requestedPermissions;
                if (perms == null || perms.length == 0) throw new IOException("No permissions found");
                Set<String> declaredSet = ApkPermissionAnalyzer.collectDeclaredNames(pi);
                items = new ArrayList<>(perms.length);
                int idx = 0;
                for (String raw : perms) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                    idx++;
                    pm.setScaledProgress(idx, perms.length, 10, 95);
                    if (raw == null || raw.trim().isEmpty()) continue;
                    boolean disabled = raw.startsWith(DISABLED_PREFIX);
                    String base = disabled ? raw.substring(DISABLED_PREFIX.length()) : raw;
                    ApkPermissionAnalyzer.Entry entry = ApkPermissionAnalyzer.analyzeSingle(context, base, declaredSet);
                    items.add(new PermEditItem(base, disabled, entry));
                }
                if (items.isEmpty()) throw new IOException("No permissions found");
                java.util.Collections.sort(items, (a, b) -> {
                    int r = Integer.compare(a.entry.risk.ordinal(), b.entry.risk.ordinal());
                    return r != 0 ? r : a.baseName.compareToIgnoreCase(b.baseName);
                });
                pm.setProgress(100, 100);
            } catch (Exception e) {
                if (!pm.isCancelling()) {
                    new ErrorUtil(context).showError(e);
                }
                return;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            if (pm.isCancelling()) return;
            context.handler.post(() -> {
                SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
                boolean[] sign = {settings.getBoolean("autosign", true)};

                View permDialog = LayoutInflater.from(context).inflate(R.layout.dialog_permissions, null, false);
                wireCompressionDropdown(permDialog);
                CheckBox autosign = permDialog.findViewById(R.id.autosign);
                autosign.setChecked(sign[0]);
                autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                        settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
                permDialog.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());
                androidx.recyclerview.widget.RecyclerView permList = permDialog.findViewById(R.id.permList);
                permList.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(context));
                permList.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
                    @NonNull
                    @Override
                    public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                        View v = LayoutInflater.from(context).inflate(R.layout.item_apk_permission_check, parent, false);
                        return new androidx.recyclerview.widget.RecyclerView.ViewHolder(v) {};
                    }

                    @Override
                    public void onBindViewHolder(@NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
                        PermEditItem item = items.get(position);
                        TextView titleView = holder.itemView.findViewById(R.id.permTitle);
                        TextView badgeView = holder.itemView.findViewById(R.id.permRiskBadge);
                        TextView descView = holder.itemView.findViewById(R.id.permDescription);
                        TextView fullNameView = holder.itemView.findViewById(R.id.permFullName);
                        MaterialCheckBox checkView = holder.itemView.findViewById(R.id.permCheck);

                        String titleText = item.origDisabled
                                ? item.entry.title + " (" + rss.getString(R.string.disabled) + ")"
                                : item.entry.title;
                        ApkPermissionAnalyzer.applyCardBackground(holder.itemView, item.entry.risk);
                        titleView.setText(titleText);
                        ApkPermissionAnalyzer.applyTitleColor(titleView, item.entry.risk);
                        ApkPermissionAnalyzer.applyBadgeStyle(badgeView, item.entry.risk);
                        descView.setText(item.entry.description);
                        fullNameView.setText(item.entry.fullName);
                        checkView.setChecked(item.wantEnabled);

                        holder.itemView.setOnClickListener(v -> {
                            int pos = holder.getBindingAdapterPosition();
                            if (pos == androidx.recyclerview.widget.RecyclerView.NO_POSITION) return;
                            PermEditItem clicked = items.get(pos);
                            clicked.wantEnabled = !clicked.wantEnabled;
                            checkView.setChecked(clicked.wantEnabled);
                        });
                    }

                    @Override
                    public int getItemCount() {
                        return items.size();
                    }
                });

                AlertDialog dialog = dialogUtil.getDialogBuilder()
                        .setTitle(rss.getString(R.string.me_perms_n, items.size()))
                        .setView(permDialog)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(rss.getString(R.string.apply), (d, which) -> {
                            SignWrapper[] wrapper = new SignWrapper[1];
                            List<String> toDisable = new ArrayList<>();
                            List<String> toEnable = new ArrayList<>();
                            for (PermEditItem item : items) {
                                if (item.baseName.isEmpty()) continue;
                                if (!item.wantEnabled && !item.origDisabled) toDisable.add(item.baseName);
                                else if (item.wantEnabled && item.origDisabled) toEnable.add(item.baseName);
                            }
                            if (toDisable.isEmpty() && toEnable.isEmpty()) return;
                            runPermissionOp(apkFile,
                                    () -> setPermissionsDisabled(apkFile, toDisable, toEnable),
                                    R.string.me_perms_updated, sign, wrapper);
                        })
                        .setNeutralButton(rss.getString(R.string.remove), (d, which) -> {
                            List<String> toRemove = new ArrayList<>();
                            for (PermEditItem item : items) {
                                if (item.wantEnabled || item.baseName.isEmpty()) continue;
                                toRemove.add(item.baseName);
                                toRemove.add(DISABLED_PREFIX + item.baseName);
                            }
                            if (toRemove.isEmpty()) return;
                            int count = toRemove.size() / 2;
                            dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                                    .setTitle(rss.getString(R.string.remove))
                                    .setMessage(rss.getString(R.string.me_confirm_remove, count))
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .setPositiveButton(android.R.string.ok, (dd, ww) -> {
                                        SignWrapper[] wrapper = new SignWrapper[1];
                                        runPermissionOp(apkFile,
                                                () -> removeManifestPermissions(apkFile, toRemove),
                                                R.string.me_perms_updated, sign, wrapper);
                                    })
                                    .create());
                        }).create();
                dialogUtil.styleAlertDialog(dialog);
            });
        });
        pm.bindFuture(future);
    }

    public void showManifestTogglesDialog(File apkFile) {
        String[] attrs = {"android:debuggable", "android:allowBackup", "android:usesCleartextTraffic",
                "android:requestLegacyExternalStorage", "android:largeHeap"};
        String[] labels = {rss.getString(R.string.me_tog_debug), rss.getString(R.string.me_tog_backup), rss.getString(R.string.me_tog_cleartext), rss.getString(R.string.me_tog_legacy), rss.getString(R.string.me_tog_heap)};
        ProgressManager pm = new ProgressManager(context, true)
                .setOperation(R.string.loading)
                .setText(rss.getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            boolean[] current = new boolean[attrs.length];
            try {
                ManifestData loadedData = decodeManifestWithRes(apkFile);
                List<XMLEntry> loadedEntries = loadedData != null ? loadedData.entries : decodeManifest(apkFile);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                if (loadedEntries == null) throw new IOException(rss.getString(R.string.me_decode_fail));
                for (int i = 0; i < attrs.length; i++) {
                    String val = readApplicationAttr(loadedEntries, attrs[i]);
                    // allowBackup defaults to true on Android when omitted from <application>.
                    current[i] = val != null ? "true".equalsIgnoreCase(val) : (i == 1);
                }
            } catch (Exception e) {
                if (!pm.isCancelling()) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
                return;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            if (pm.isCancelling()) return;
            context.handler.post(() -> {
                LinearLayout root = new LinearLayout(context);
                root.setOrientation(LinearLayout.VERTICAL);
                int pad = (int) (16 * context.getResources().getDisplayMetrics().density + 0.5f);
                root.setPadding(pad, pad / 2, pad, pad / 2);
                CheckBox[] boxes = new CheckBox[attrs.length];
                for (int i = 0; i < attrs.length; i++) {
                    boxes[i] = new CheckBox(context);
                    boxes[i].setText(labels[i]);
                    boxes[i].setChecked(current[i]);
                    root.addView(boxes[i]);
                }
                SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
                boolean[] sign = new boolean[1];
                CheckBox autosign = new CheckBox(context);
                autosign.setText(rss.getString(R.string.auto_sign));
                autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
                autosign.setOnCheckedChangeListener((b, c) -> settings.edit().putBoolean("autosign", sign[0] = c).apply());
                root.addView(autosign);
                dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                        .setTitle(rss.getString(R.string.me_toggles))
                        .setView(root)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(rss.getString(R.string.apply), (dialog, which) -> {
                            SignWrapper[] wrapper = new SignWrapper[1];
                            Runnable doEdit = () -> {
                                ProgressManager pm2 = new ProgressManager(context, false)
                                        .setOperation(R.string.saving)
                                        .setText(rss.getString(R.string.saving))
                                        .setProgress(0, 100)
                                        .setCancellable(true)
                                        .setHideable(false)
                                        .show();
                                Future<?> saveFuture = AppExecutors.io().submit(() -> {
                                    try {
                                        pm2.control().checkpoint();
                                        pm2.setProgress(20, 100);
                                        ManifestData latest = decodeManifestWithRes(apkFile);
                                        List<XMLEntry> entries = latest != null ? latest.entries : decodeManifest(apkFile);
                                        List<ResEntry> res = latest != null ? latest.res : null;
                                        if (entries == null) throw new IOException(rss.getString(R.string.me_decode_fail));
                                        int changed = 0;
                                        for (int i = 0; i < attrs.length; i++) {
                                            if (boxes[i].isChecked() == current[i]) continue;
                                            if (!upsertApplicationAttr(entries, attrs[i], Boolean.toString(boxes[i].isChecked()))) {
                                                throw new IOException(rss.getString(R.string.me_attr_missing, attrs[i]));
                                            }
                                            changed++;
                                        }
                                        pm2.control().checkpoint();
                                        pm2.setProgress(45, 100);
                                        if (changed > 0) {
                                            backupApk(apkFile);
                                            writeManifestEntries(apkFile, entries, res);
                                            pm2.control().checkpoint();
                                            pm2.setProgress(sign[0] ? 65 : 100, 100);
                                            if (sign[0]) wrapper[0].signApk(apkFile, pm2, 65, 100);
                                        } else {
                                            pm2.setProgress(100, 100);
                                        }
                                        int done = changed;
                                        context.handler.post(() -> {
                                            feedback( rss.getString(R.string.me_toggles_applied, done));
                                            try { context.refreshAllPanes(); }
                                            catch (Exception ignored) {
                                                context.loadFolderInPane(apkFile.getParentFile(), true);
                                            }
                                        });
                                    } catch (Exception e) {
                                        if (TransferCancelledException.isCancellation(e) || pm2.isCancelling()) {
                                            context.handler.post(() -> feedback(R.string.cancelled));
                                            return;
                                        }
                                        context.handler.post(() -> new ErrorUtil(context).showError(e));
                                    } finally {
                                        pm2.onFinished();
                                        pm2.dismiss();
                                    }
                                });
                                pm2.bindFuture(saveFuture);
                            };
                            if (sign[0]) SignWrapper.requireAuth(context, sw -> {
                                wrapper[0] = sw;
                                doEdit.run();
                            });
                            else doEdit.run();
                        }).create());
            });
        });
        pm.bindFuture(future);
    }

    private void writeManifestEntries(File apkFile, List<XMLEntry> entries) throws Exception {
        writeManifestEntries(apkFile, entries, null);
    }

    private void writeManifestEntries(File apkFile, List<XMLEntry> entries, List<ResEntry> resEntries) throws Exception {
        // The same resource table used at decode time must be supplied at encode time:
        // symbolic references (e.g. "@string/app_name") otherwise resolve to 0 and break the APK.
        // The original string pool encoding has to be kept as well, otherwise a UTF-8 pool
        // is rewritten as UTF-16 and every manifest edit changes the file size for no reason.
        replaceZipEntry(apkFile, "AndroidManifest.xml",
                new aXMLEncoder().encodeString(entries, context, resEntries, manifestPoolEncoding(apkFile)));
        ApkZipAlignUtil.ensureInstallable(apkFile);
    }

    private StringPoolChunk.Encoding manifestPoolEncoding(File apkFile) {
        try (ZipFile zf = new ZipFile(apkFile)) {
            FileHeader header = zf.getFileHeader("AndroidManifest.xml");
            if (header == null) return null;
            try (InputStream is = zf.getInputStream(header)) {
                byte[] head = new byte[28];
                int read = 0;
                while (read < head.length) {
                    int n = is.read(head, read, head.length - read);
                    if (n < 0) break;
                    read += n;
                }
                if (read < head.length) return null;
                int flags = (head[24] & 0xFF) | ((head[25] & 0xFF) << 8)
                        | ((head[26] & 0xFF) << 16) | ((head[27] & 0xFF) << 24);
                return (flags & 0x100) != 0 ? StringPoolChunk.Encoding.UTF8 : StringPoolChunk.Encoding.UNICODE;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private String appendDisabled(String middleTag) {
        int eqIdx = middleTag.lastIndexOf('=');
        if (eqIdx > 0) {
            return middleTag.substring(0, eqIdx) + "_disabled" + middleTag.substring(eqIdx);
        }
        return middleTag.trim().isEmpty() ? middleTag : middleTag + "_disabled";
    }

    private void replaceZipEntry(File apkFile, String entryPath, byte[] newBytes)
            throws IOException {
        ZipParameters zp = MergeUtil.newPreferredZipParameters(context);
        zp.setFileNameInZip(entryPath);
        try (ZipFile sourceZip = new ZipFile(apkFile); InputStream is = new ByteArrayInputStream(newBytes)) {
            sourceZip.addStream(is, zp);
        }
    }

    private void replaceZipEntry(File apkFile, String entryPath, InputStream is)
            throws IOException {
        ZipParameters zp = MergeUtil.newPreferredZipParameters(context);
        zp.setFileNameInZip(entryPath);
        try (ZipFile sourceZip = new ZipFile(apkFile)) {
            sourceZip.addStream(is, zp);
        }
    }
}
