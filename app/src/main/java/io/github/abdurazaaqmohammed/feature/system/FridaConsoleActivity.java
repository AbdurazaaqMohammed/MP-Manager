package io.github.abdurazaaqmohammed.feature.system;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaConfig;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaModuleDialog;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.PackageMetaCache;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Frida console for rooted devices (frida-hook-engine Path C): injects the
 * engine into a running (or freshly launched) app with the official
 * frida-inject binary and streams the engine's log output into a console.
 *
 * <p>The engine agent is the bundle's pre-compiled libfrida-gadget.script.so
 * (frida-java-bridge compiled in, as Frida 17 no longer ships it in the
 * runtime) with an {@code rpc.exports.init(null, parameters)} call appended,
 * so the exact same module configuration drives both this tool and the APK
 * gadget patcher.</p>
 */
public class FridaConsoleActivity extends BaseActivity {

    private static final String REMOTE_DIR = "/data/local/tmp/.mpfrida";
    private static final String KEY_PACKAGE_TEXT = "frida_console_package";
    private static final String KEY_LAUNCH = "frida_console_launch";
    private static final String KEY_ETERNAL = "frida_console_eternal";
    private static final String KEY_CONSOLE_TEXT = "frida_console_text";
    private static final String KEY_CONSOLE_SCROLL_Y = "frida_console_scroll_y";
    // Cap the saved scrollback well under the binder transaction limit; the
    // tail is what matters on restore (the stream keeps appending to it).
    private static final int MAX_SAVED_CONSOLE_CHARS = 65536;

    private MaterialAutoCompleteTextView packageView;
    private TextView moduleSummary;
    private TextView console;
    private ScrollView consoleScroll;
    private MaterialSwitch launchSwitch;
    private MaterialSwitch eternalSwitch;
    private MaterialButton startButton;
    private MaterialButton stopButton;

    private FridaConfig config;
    private Process process;
    private String pendingPackageText;
    private Boolean pendingLaunch;
    private Boolean pendingEternal;
    private String pendingConsoleText;
    private int pendingConsoleScrollY = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingPackageText = savedInstanceState.getString(KEY_PACKAGE_TEXT);
            if (savedInstanceState.containsKey(KEY_LAUNCH)) {
                pendingLaunch = savedInstanceState.getBoolean(KEY_LAUNCH);
            }
            if (savedInstanceState.containsKey(KEY_ETERNAL)) {
                pendingEternal = savedInstanceState.getBoolean(KEY_ETERNAL);
            }
            pendingConsoleText = savedInstanceState.getString(KEY_CONSOLE_TEXT);
            pendingConsoleScrollY = savedInstanceState.getInt(KEY_CONSOLE_SCROLL_Y, -1);
        }
        Boolean cachedRoot = PrivilegeManager.Root.peekRootAvailable(this);
        if (Boolean.FALSE.equals(cachedRoot)) {
            feedback(getString(R.string.frida_root_required));
            finish();
            return;
        }
        config = FridaConfig.load(this);

        int pad = (int) (16 * getResources().getDisplayMetrics().density + 0.5f);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextInputLayout packageLayout = UiFields.dropdownBox(
                this, getString(R.string.frida_console_target_package));
        packageView = new MaterialAutoCompleteTextView(packageLayout.getContext());
        UiFields.ensureInputPadding(packageView);
        packageView.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        packageLayout.addView(packageView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (pendingPackageText != null) {
            packageView.setText(pendingPackageText);
            pendingPackageText = null;
        }
        root.addView(packageLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialButton browse = UiButtons.create(this, R.string.frida_console_browse_apps, UiButtons.Variant.OUTLINED);
        browse.setOnClickListener(v -> showAppPicker());
        LinearLayout.LayoutParams browseLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        browseLp.topMargin = pad / 2;
        root.addView(browse, browseLp);

        LinearLayout configRow = new LinearLayout(this);
        configRow.setOrientation(LinearLayout.HORIZONTAL);
        configRow.setGravity(Gravity.CENTER_VERTICAL);
        configRow.setPadding(0, pad / 2, 0, 0);
        moduleSummary = new TextView(this);
        moduleSummary.setTextAppearance(this,
                com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        moduleSummary.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        configRow.addView(moduleSummary);
        MaterialButton modulesButton = UiButtons.create(this, R.string.frida_modules_label, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(modulesButton);
        modulesButton.setOnClickListener(v -> FridaModuleDialog.show(this, config, this::updateSummary));
        configRow.addView(modulesButton);
        root.addView(configRow);
        updateSummary();

        launchSwitch = new MaterialSwitch(this);
        launchSwitch.setText(R.string.frida_console_launch);
        launchSwitch.setChecked(true);
        if (pendingLaunch != null) {
            launchSwitch.setChecked(pendingLaunch);
            pendingLaunch = null;
        }
        root.addView(launchSwitch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        eternalSwitch = new MaterialSwitch(this);
        eternalSwitch.setText(R.string.frida_console_eternalize);
        if (pendingEternal != null) {
            eternalSwitch.setChecked(pendingEternal);
            pendingEternal = null;
        }
        root.addView(eternalSwitch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView eternalHint = new TextView(this);
        eternalHint.setText(R.string.frida_console_eternalize_hint);
        eternalHint.setTextAppearance(this,
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        eternalHint.setAlpha(0.7f);
        root.addView(eternalHint);

        ResponsiveButtonBar buttonRow = new ResponsiveButtonBar(this);
        buttonRow.setPadding(0, pad / 2, 0, 0);
        startButton = UiButtons.create(this, R.string.frida_console_start, UiButtons.Variant.TONAL);
        startButton.setOnClickListener(v -> startInjection());
        buttonRow.addView(startButton);
        stopButton = UiButtons.create(this, R.string.frida_console_stop, UiButtons.Variant.OUTLINED);
        stopButton.setEnabled(false);
        stopButton.setOnClickListener(v -> stopInjection(true));
        buttonRow.addView(stopButton);
        root.addView(buttonRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        console = new TextView(this);
        console.setTypeface(Typeface.MONOSPACE);
        console.setTextSize(12f);
        console.setTextIsSelectable(true);
        consoleScroll = new ScrollView(this);
        consoleScroll.addView(console);
        LinearLayout.LayoutParams consoleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        consoleLp.setMargins(0, pad, 0, 0);
        root.addView(consoleScroll, consoleLp);
        if (pendingConsoleText != null) {
            console.setText(pendingConsoleText);
            pendingConsoleText = null;
            if (pendingConsoleScrollY > 0) {
                int restoreY = pendingConsoleScrollY;
                pendingConsoleScrollY = -1;
                // The console has no height until the first layout, so the
                // offset can only land after that pass; scrollTo before it
                // would be clamped away against the not-yet-measured content.
                consoleScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                        new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                            @Override
                            public void onGlobalLayout() {
                                consoleScroll.getViewTreeObserver()
                                        .removeOnGlobalLayoutListener(this);
                                consoleScroll.scrollTo(0, restoreY);
                            }
                        });
            }
        }

        setContentView(root);
        if (cachedRoot == null) {
            startButton.setEnabled(false);
            final android.content.Context appCtx = getApplicationContext();
            AppExecutors.io().execute(() -> {
                boolean hasRoot = PrivilegeManager.Root.isRootAvailable(appCtx);
                AppExecutors.runOnUiIfAlive(FridaConsoleActivity.this, () -> {
                    if (!hasRoot) {
                        feedback(getString(R.string.frida_root_required));
                        finish();
                    } else {
                        startButton.setEnabled(true);
                    }
                });
            });
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (packageView != null && packageView.getText() != null) {
            outState.putString(KEY_PACKAGE_TEXT, packageView.getText().toString());
        }
        if (launchSwitch != null) {
            outState.putBoolean(KEY_LAUNCH, launchSwitch.isChecked());
        }
        if (eternalSwitch != null) {
            outState.putBoolean(KEY_ETERNAL, eternalSwitch.isChecked());
        }
        if (console != null && console.getText() != null && console.getText().length() > 0) {
            String text = console.getText().toString();
            if (text.length() > MAX_SAVED_CONSOLE_CHARS) {
                text = text.substring(text.length() - MAX_SAVED_CONSOLE_CHARS);
            }
            outState.putString(KEY_CONSOLE_TEXT, text);
        }
        if (consoleScroll != null) {
            outState.putInt(KEY_CONSOLE_SCROLL_Y, consoleScroll.getScrollY());
        }
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void updateSummary() {
        moduleSummary.setText(getString(R.string.frida_modules_summary,
                config.enabledModuleCount(), FridaConfig.MODULES.length));
    }

    // ------------------------------------------------------------------
    // app picker (label + package search, icons, name/install/update sort)
    // ------------------------------------------------------------------

    private static final int SORT_NAME = 0;
    private static final int SORT_UPDATED = 1;
    private static final int SORT_INSTALLED = 2;

    private int appSortMode() {
        return getPreferences(MODE_PRIVATE).getInt("frida_console_app_sort", SORT_NAME);
    }

    private void showAppPicker() {
        final android.content.Context appCtx = getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<PackageInfo> apps = new ArrayList<>(PackageMetaCache.getInstalledPackages(appCtx));
            AppExecutors.runOnUiIfAlive(FridaConsoleActivity.this, () -> displayAppPicker(apps));
        });
    }

    private void displayAppPicker(List<PackageInfo> loaded) {
        final List<PackageInfo> visible = new ArrayList<>();
        Map<String, Drawable> icons = new HashMap<>();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, 0, pad, 0);

        EditText search = new EditText(dialogContext);
        search.setHint(R.string.frida_console_search);
        search.setSingleLine(true);
        AppFont.applyTo(search);
        root.addView(search, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialButton sortButton = UiButtons.create(dialogContext, sortLabel(appSortMode()), UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(sortButton);
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sortLp.setMargins(0, pad / 4, 0, pad / 4);
        root.addView(sortButton, sortLp);

        BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return visible.size();
            }

            @Override
            public PackageInfo getItem(int position) {
                return visible.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row;
                IconHolder holder;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof IconHolder) {
                    row = (LinearLayout) convertView;
                    holder = (IconHolder) convertView.getTag();
                } else {
                    int rpad = (int) (12 * getResources().getDisplayMetrics().density + 0.5f);
                    row = new LinearLayout(dialogContext);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight((int) (48 * getResources().getDisplayMetrics().density + 0.5f));
                    row.setPadding(rpad, rpad / 2, rpad, rpad / 2);
                    row.setBackgroundResource(android.R.drawable.list_selector_background);
                    holder = new IconHolder();
                    holder.icon = new TextView(dialogContext);
                    row.addView(holder.icon, new LinearLayout.LayoutParams(
                            (int) (36 * getResources().getDisplayMetrics().density + 0.5f),
                            (int) (36 * getResources().getDisplayMetrics().density + 0.5f)));
                    LinearLayout col = new LinearLayout(dialogContext);
                    col.setOrientation(LinearLayout.VERTICAL);
                    holder.label = new TextView(dialogContext);
                    holder.label.setTypeface(null, Typeface.BOLD);
                    holder.label.setTextSize(15f);
                    AppFont.applyTo(holder.label);
                    col.addView(holder.label);
                    holder.sub = new TextView(dialogContext);
                    holder.sub.setTextSize(12f);
                    AppFont.applyTo(holder.sub);
                    holder.sub.setAlpha(0.7f);
                    col.addView(holder.sub);
                    LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    colLp.setMargins((int) (12 * getResources().getDisplayMetrics().density + 0.5f), 0, 0, 0);
                    row.addView(col, colLp);
                    row.setTag(holder);
                }
                PackageInfo info = visible.get(position);
                holder.pkg = info.packageName;
                holder.label.setText(labelOf(info));
                holder.sub.setText(info.packageName + "  •  "
                        + DateFormat.getMediumDateFormat(FridaConsoleActivity.this)
                        .format(new Date(appSortMode() == SORT_UPDATED
                                ? info.lastUpdateTime : info.firstInstallTime)));
                Drawable icon = icons.get(info.packageName);
                if (icon != null) {
                    holder.icon.setText(null);
                    holder.icon.setBackground(icon);
                } else {
                    holder.icon.setBackgroundResource(android.R.drawable.sym_def_app_icon);
                    AppExecutors.io().execute(() -> {
                        try {
                            Drawable loaded = info.applicationInfo.loadIcon(getPackageManager());
                            icons.put(info.packageName, loaded);
                            AppExecutors.runOnUiIfAlive(FridaConsoleActivity.this, () -> {
                                if (holder.pkg != null && holder.pkg.equals(info.packageName)) {
                                    holder.icon.setText(null);
                                    holder.icon.setBackground(loaded);
                                }
                            });
                        } catch (Exception ignored) {
                        }
                    });
                }
                return row;
            }
        };

        ListView list = new ListView(dialogContext);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (getResources().getDisplayMetrics().heightPixels * 0.6)));

        Runnable resort = () -> {
            List<PackageInfo> filtered = new ArrayList<>();
            String q = search.getText() == null ? "" : search.getText().toString()
                    .trim().toLowerCase(Locale.ROOT);
            for (PackageInfo info : loaded) {
                if (info.packageName.equals(getPackageName())) continue;
                if (q.isEmpty()) {
                    filtered.add(info);
                    continue;
                }
                String label = labelOf(info).toLowerCase(Locale.ROOT);
                if (label.contains(q) || info.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                    filtered.add(info);
                }
            }
            int mode = appSortMode();
            Comparator<PackageInfo> comparator;
            if (mode == SORT_UPDATED) {
                comparator = (a, b) -> Long.compare(b.lastUpdateTime, a.lastUpdateTime);
            } else if (mode == SORT_INSTALLED) {
                comparator = (a, b) -> Long.compare(b.firstInstallTime, a.firstInstallTime);
            } else {
                comparator = (a, b) -> labelOf(a).compareToIgnoreCase(labelOf(b));
            }
            Collections.sort(filtered, comparator);
            visible.clear();
            visible.addAll(filtered);
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                resort.run();
            }
        });
        resort.run();

        sortButton.setOnClickListener(v -> {
            int mode = appSortMode();
            String[] options = {getString(R.string.frida_console_sort_name),
                    getString(R.string.frida_console_sort_updated),
                    getString(R.string.frida_console_sort_installed)};
            AlertDialog sortDialog = DialogUtil.showHorizontal(
                    BaseDialog.builder(FridaConsoleActivity.this)
                    .setTitle(R.string.frida_console_sort)
                    .setSingleChoiceItems(options, mode, (d, which) -> {
                        getPreferences(MODE_PRIVATE).edit()
                                .putInt("frida_console_app_sort", which).apply();
                        sortButton.setText(sortLabel(which));
                        d.dismiss();
                        resort.run();
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            applyChrome(sortDialog);
        });

        AlertDialog dialog = builder
                .setTitle(R.string.frida_console_pick_app)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            packageView.setText(visible.get(position).packageName);
            dialog.dismiss();
        });
        dialog.setOnShowListener(d -> DialogUtil.keepButtonsHorizontal(dialog));
        dialog.show();
        applyChrome(dialog);
    }

    private static final class IconHolder {
        TextView icon;
        TextView label;
        TextView sub;
        String pkg;
    }

    private String labelOf(PackageInfo info) {
        try {
            CharSequence label = info.applicationInfo != null
                    ? info.applicationInfo.loadLabel(getPackageManager()) : null;
            return TextUtils.isEmpty(label) ? info.packageName : label.toString();
        } catch (Exception e) {
            return info.packageName;
        }
    }

    private String sortLabel(int mode) {
        return getString(R.string.frida_console_sort) + ": " + getString(mode == SORT_UPDATED
                ? R.string.frida_console_sort_updated : mode == SORT_INSTALLED
                ? R.string.frida_console_sort_installed : R.string.frida_console_sort_name);
    }

    private String selectedPackage() {
        CharSequence text = packageView.getText();
        if (TextUtils.isEmpty(text)) return null;
        String value = text.toString().trim();
        // The dropdown shows "Label — package"; take the part after the dash.
        int dash = value.lastIndexOf(" — ");
        if (dash >= 0) value = value.substring(dash + 3).trim();
        return value;
    }

    private void startInjection() {
        String pkg = selectedPackage();
        if (pkg == null || pkg.isEmpty() || !pkg.matches("[A-Za-z0-9_.]+")) {
            feedback(getString(R.string.frida_console_pick_package));
            return;
        }
        FridaGadgetPatcher.ensureInject(this, () -> {
            config.save(this);
            try {
                runInjection(pkg);
            } catch (Exception e) {
                new ErrorUtil(this).showError(e);
            }
        });
    }

    private void runInjection(String pkg) throws Exception {
        File script = buildScriptFile();
        File runSh = buildRunScript(pkg, script);
        appendConsole("$ " + PrivilegeManager.Root.suBinary(this) + " -c sh " + runSh.getAbsolutePath() + "\n");
        // shortcut: frida-inject is an interactive long-lived session with live
        // stream pumping; PrivilegeManager.Root.execute buffers output and caps
        // it at a timeout, so keep a local streaming root process here.
        process = new ProcessBuilder(PrivilegeManager.Root.suBinary(this), "-c",
                "sh " + ShellQuote.quoteForSh(runSh.getAbsolutePath()))
                .redirectErrorStream(true)
                .start();
        setRunning(true);
        AppExecutors.io().execute(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int n;
                while ((n = reader.read(buf)) != -1) {
                    appendConsole(new String(buf, 0, n));
                }
            } catch (Exception ignored) {
            }
            int code = -1;
            try {
                code = process.waitFor();
            } catch (Exception ignored) {
            }
            final int exit = code;
            AppExecutors.runOnUiIfAlive(FridaConsoleActivity.this, () -> {
                appendConsole("\n[frida-inject exited with code " + exit + "]\n");
                setRunning(false);
            });
        });
    }

    /** engine agent (raw code, java bridge included) + our init() call. */
    private File buildScriptFile() throws Exception {
        File agent = FridaGadgetPatcher.agentScriptFile(this);
        if (!agent.isFile()) throw new IllegalStateException("Engine bundle is not downloaded");
        File script = new File(getFilesDir(), "frida/inject-script.js");
        new File(getFilesDir(), "frida").mkdirs();
        // The bundle ships with a frida-compile header + source map wrapped
        // around the code; Gadget strips that itself, but frida-inject only
        // accepts the raw script.
        byte[] plain = FridaGadgetPatcher.plainAgentScript(agent);
        try (FileOutputStream fos = new FileOutputStream(script)) {
            fos.write(plain);
            fos.write(FridaConfig.buildInitCall(config.params()).getBytes(StandardCharsets.UTF_8));
        }
        return script;
    }

    private File buildRunScript(String pkg, File script) throws Exception {
        File dir = new File(getFilesDir(), "frida");
        dir.mkdirs();
        File runSh = new File(dir, "run.sh");
        StringBuilder sb = new StringBuilder();
        sb.append("#!/system/bin/sh\n")
                .append("mkdir -p ").append(REMOTE_DIR).append('\n')
                .append("cp ").append(ShellQuote.quoteForSh(
                        FridaGadgetPatcher.injectBinary(this).getAbsolutePath()))
                .append(' ').append(REMOTE_DIR).append("/inject\n")
                .append("chmod 755 ").append(REMOTE_DIR).append("/inject\n")
                .append("cp ").append(ShellQuote.quoteForSh(script.getAbsolutePath()))
                .append(' ').append(REMOTE_DIR).append("/script.js\n");
        // pidof plus a ps fallback for ROMs without toybox pidof.
        sb.append("PID=$(pidof ").append(pkg).append(" 2>/dev/null)\n")
                .append("if [ -z \"$PID\" ]; then\n")
                .append("  PID=$(ps -A 2>/dev/null | grep -w '").append(pkg)
                .append("' | head -n 1 | awk '{print $2}')\n")
                .append("fi\n");
        if (launchSwitch.isChecked()) {
            sb.append("if [ -z \"$PID\" ]; then\n")
                    .append("  echo \"[*] Launching ").append(pkg).append("...\"\n")
                    .append("  monkey -p ").append(pkg)
                    .append(" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1\n")
                    .append("  i=0\n")
                    .append("  while [ $i -lt 40 ]; do\n")
                    .append("    sleep 0.5\n")
                    .append("    PID=$(pidof ").append(pkg).append(" 2>/dev/null)\n")
                    .append("    [ -n \"$PID\" ] && break\n")
                    .append("    i=$((i+1))\n")
                    .append("  done\n")
                    .append("fi\n");
        }
        sb.append("if [ -z \"$PID\" ]; then\n")
                .append("  echo \"[!] ").append(pkg).append(" is not running\"\n")
                .append("  exit 2\n")
                .append("fi\n")
                .append("echo \"[*] Attaching to PID $PID\"\n")
                .append("EXTRA=\"\"\n")
                .append(eternalSwitch.isChecked() ? "EXTRA=\"-e\"\n" : "")
                .append("exec ").append(REMOTE_DIR).append("/inject -p \"$PID\" -s ")
                .append(REMOTE_DIR).append("/script.js $EXTRA\n");
        try (FileOutputStream fos = new FileOutputStream(runSh)) {
            fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        return runSh;
    }

    private void stopInjection(boolean killRemote) {
        if (process != null) {
            process.destroy();
        }
        if (killRemote) {
            // frida-inject runs as root: our destroy() only kills the su shell.
            PrivilegeManager.Root.execute(this, "pkill -f " + REMOTE_DIR + "/inject", 15);
        }
        setRunning(false);
    }

    private void setRunning(boolean running) {
        startButton.setEnabled(!running);
        stopButton.setEnabled(running);
    }

    private void appendConsole(String text) {
        AppExecutors.runOnUiIfAlive(FridaConsoleActivity.this, () -> {
            console.append(text);
            consoleScroll.post(() -> consoleScroll.fullScroll(ScrollView.FOCUS_DOWN));
        });
    }

    @Override
    protected void onDestroy() {
        stopInjection(eternalSwitch == null || !eternalSwitch.isChecked());
        super.onDestroy();
    }
}
