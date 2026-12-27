package io.github.abdurazaaqmohammed.feature.system.appops;


import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.Callable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsDetailInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsEntryInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class AppOpsDetailActivity extends BaseActivity {

    private int secondaryLabelColorCache;

    // Secondary labels (empty-state note, op descriptions, info titles,
    // default mode badge) resolve the on-surface-variant token; the
    // gray literal is only the fallback when a theme omits the attr.
    private int secondaryLabelColor() {
        if (secondaryLabelColorCache == 0) {
            secondaryLabelColorCache = MaterialColors.getColor(this,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        }
        return secondaryLabelColorCache;
    }

    private final Handler mainHandler = AppExecutors.mainHandler();
    private final AppOpsPort appOpsPort = ServiceLocator.get().toolAppOpsPort();

    private String packageName;
    private AppOpsDetailInfo data;

    private MaterialToolbar toolbar;
    private ProgressBar progressBar;
    private NestedScrollView scrollView;
    private FloatingActionButton fabScrollTop;
    private TextInputEditText searchEdit;

    // Battery & Network
    private TextView tvStandbyBucketValue;
    private View rowStandbyBucket;
    private MaterialSwitch switchBatteryOpt;
    private MaterialSwitch switchBlockNet;

    // Error banner shown when no elevated backend (root/Shizuku) is available
    private View bannerError;
    private TextView bannerErrorText;

    // Containers
    private LinearLayout containerSystemPerms;
    private LinearLayout containerRuntimePerms;
    private LinearLayout containerAppOps;
    private LinearLayout containerInfo;

    // Action buttons
    private TextView btnForceStop;
    private TextView btnSuspend;
    private TextView btnDisable;
    private TextView btnClearData;
    private TextView btnUninstall;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_ops_detail);

        packageName = getIntent().getStringExtra("package_name");
        if (TextUtils.isEmpty(packageName)) {
            finish();
            return;
        }

        initViews();
        loadData();
    }

    private void initViews() {
        toolbar = findViewById(R.id.detail_toolbar);
        toolbar.setTitle(packageName);
        toolbar.setNavigationOnClickListener(v -> finish());

        ImageView btnOpenSettings = findViewById(R.id.detail_btn_open_settings);
        btnOpenSettings.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(Uri.parse("package:" + packageName));
                startActivity(intent);
            } catch (Exception ignored) {}
        });

        ImageView btnRefresh = findViewById(R.id.detail_btn_refresh);
        if (btnRefresh != null) {
            btnRefresh.setOnClickListener(v -> {
                feedback(getString(R.string.app_ops_refreshing));
                loadData();
            });
        }

        searchEdit = findViewById(R.id.detail_search_edit);
        if (searchEdit != null) {
            searchEdit.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filterDetailViews(s != null ? s.toString().trim().toLowerCase() : "");
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        progressBar = findViewById(R.id.detail_progress);
        scrollView = findViewById(R.id.detail_scroll);
        fabScrollTop = findViewById(R.id.fab_scroll_top);
        fabScrollTop.setOnClickListener(v -> scrollView.smoothScrollTo(0, 0));

        rowStandbyBucket = findViewById(R.id.row_standby_bucket);
        tvStandbyBucketValue = findViewById(R.id.tv_standby_bucket_value);
        switchBatteryOpt = findViewById(R.id.switch_battery_optimization);
        switchBlockNet = findViewById(R.id.switch_block_network);

        bannerError = findViewById(R.id.detail_banner_error);
        bannerErrorText = findViewById(R.id.detail_banner_error_text);

        containerSystemPerms = findViewById(R.id.container_system_perms);
        containerRuntimePerms = findViewById(R.id.container_runtime_perms);
        containerAppOps = findViewById(R.id.container_app_ops);
        containerInfo = findViewById(R.id.container_info);

        btnForceStop = findViewById(R.id.btn_action_force_stop);
        btnSuspend = findViewById(R.id.btn_action_suspend);
        btnDisable = findViewById(R.id.btn_action_disable);
        btnClearData = findViewById(R.id.btn_action_clear_data);
        btnUninstall = findViewById(R.id.btn_action_uninstall);

        setupActionListeners();
    }

    private void filterDetailViews(String query) {
        filterContainerChildren(containerSystemPerms, query);
        filterContainerChildren(containerRuntimePerms, query);
        filterContainerChildren(containerAppOps, query);
        filterContainerChildren(containerInfo, query);
    }

    private void filterContainerChildren(LinearLayout container, String query) {
        if (container == null) return;
        boolean emptyQuery = TextUtils.isEmpty(query);
        int count = container.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = container.getChildAt(i);
            if (emptyQuery) {
                child.setVisibility(View.VISIBLE);
                continue;
            }
            Object tag = child.getTag();
            String searchable = tag instanceof String ? (String) tag : "";
            if (searchable.toLowerCase().contains(query)) {
                child.setVisibility(View.VISIBLE);
            } else {
                child.setVisibility(View.GONE);
            }
        }
    }

    private void setupActionListeners() {
        rowStandbyBucket.setOnClickListener(v -> showStandbyBucketPicker());

        switchBatteryOpt.setOnCheckedChangeListener((btn, isChecked) -> {
            if (!btn.isPressed()) return;
            AppExecutors.io().execute(() -> {
                boolean ok = appOpsPort.setIgnoreBatteryOptimization(packageName, isChecked);
                mainHandler.post(() -> {
                    if (ok) {
                        feedback(getString(isChecked ? R.string.app_ops_toast_battery_whitelisted : R.string.app_ops_toast_battery_optimized));
                    } else {
                        revertSwitch(btn, isChecked);
                    }
                });
            });
        });

        switchBlockNet.setOnCheckedChangeListener((btn, isChecked) -> {
            if (!btn.isPressed()) return;
            if (data == null) return;
            AppExecutors.io().execute(() -> {
                boolean ok = appOpsPort.setNetworkBlocked(data.uid, isChecked);
                mainHandler.post(() -> {
                    if (ok) {
                        feedback(getString(isChecked ? R.string.app_ops_toast_net_blocked : R.string.app_ops_toast_net_unblocked));
                    } else {
                        revertSwitch(btn, isChecked);
                    }
                });
            });
        });

        btnForceStop.setOnClickListener(v -> AppExecutors.io().execute(() -> {
            CommandOutcome ok = runChecked(() -> appOpsPort.forceStopApp(packageName));
            mainHandler.post(() -> {
                if (ok.success) {
                    feedback(getString(R.string.app_ops_toast_force_stopped));
                } else {
                    toastFailure(ok);
                }
            });
        }));

        // Suspend has an undo path: the button toggles between suspend and
        // unsuspend based on the package's current state.
        btnSuspend.setOnClickListener(v -> {
            boolean suspend = data == null || !data.isSuspended;
            AppExecutors.io().execute(() -> {
                CommandOutcome ok = runChecked(() -> appOpsPort.suspendApp(packageName, suspend));
                if (ok.success) appOpsPort.invalidateAppListCache();
                mainHandler.post(() -> {
                    if (ok.success) {
                        feedback(getString(suspend ? R.string.app_ops_toast_suspended : R.string.app_ops_toast_unsuspended));
                        loadData();
                    } else {
                        toastFailure(ok);
                    }
                });
            });
        });

        btnDisable.setOnClickListener(v -> {
            boolean enable = data != null && !data.isEnabled;
            if (!enable) {
                androidx.appcompat.app.AlertDialog disableDialog =
                        DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.app_ops_action_disable)
                        .setMessage(getString(R.string.app_ops_disable_confirm, packageName))
                        .setPositiveButton(android.R.string.ok, (d, w) -> runEnableDisable(false))
                        .setNegativeButton(android.R.string.cancel, null));
                applyChrome(disableDialog);
                return;
            }
            runEnableDisable(true);
        });

        btnClearData.setOnClickListener(v -> {
            androidx.appcompat.app.AlertDialog clearDialog =
                    DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.app_ops_action_clear_data)
                .setMessage(getString(R.string.app_ops_clear_data_confirm, packageName))
                .setPositiveButton(android.R.string.ok, (d, w) -> AppExecutors.io().execute(() -> {
                    CommandOutcome ok = runChecked(() -> appOpsPort.clearAppData(packageName));
                    if (ok.success) appOpsPort.invalidateAppListCache();
                    mainHandler.post(() -> {
                        if (ok.success) {
                            feedback(getString(R.string.app_ops_toast_data_cleared));
                            loadData();
                        } else {
                            toastFailure(ok);
                        }
                    });
                }))
                .setNegativeButton(android.R.string.cancel, null));
            applyChrome(clearDialog);
        });

        btnUninstall.setOnClickListener(v -> {
            androidx.appcompat.app.AlertDialog uninstallDialog =
                    DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.app_ops_action_uninstall)
                .setMessage(getString(R.string.app_ops_uninstall_confirm, packageName))
                .setPositiveButton(android.R.string.ok, (d, w) -> AppExecutors.io().execute(() -> {
                    CommandOutcome ok = runChecked(() -> appOpsPort.uninstallApp(packageName));
                    if (ok.success) appOpsPort.invalidateAppListCache();
                    mainHandler.post(() -> {
                        if (ok.success) {
                            feedback(getString(R.string.app_ops_toast_uninstalled));
                            finish();
                        } else {
                            toastFailure(ok);
                        }
                    });
                }))
                .setNegativeButton(android.R.string.cancel, null));
            applyChrome(uninstallDialog);
        });
    }

    private void runEnableDisable(boolean enable) {
        AppExecutors.io().execute(() -> {
            CommandOutcome ok = runChecked(() -> appOpsPort.enableDisableApp(packageName, enable));
            if (ok.success) appOpsPort.invalidateAppListCache();
            mainHandler.post(() -> {
                if (ok.success) {
                    feedback(getString(enable ? R.string.app_ops_toast_enabled : R.string.app_ops_toast_disabled));
                    loadData();
                } else {
                    toastFailure(ok);
                }
            });
        });
    }

    private static final class CommandOutcome {
        final boolean success;
        final String error;

        CommandOutcome(boolean success, String error) {
            this.success = success;
            this.error = error == null ? "" : error;
        }
    }

    /**
     * Wraps one engine action with the reason it failed, so the toast says
     * something actionable ("Requires root or Shizuku", stderr detail) instead
     * of the operation failing silently as success.
     */
    private CommandOutcome runChecked(Callable<Boolean> action) {
        try {
            boolean ok = action.call();
            if (ok) return new CommandOutcome(true, "");
            return new CommandOutcome(false, appOpsPort.lastError());
        } catch (Exception e) {
            return new CommandOutcome(false, e.getMessage());
        }
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    private void toastFailure(CommandOutcome outcome) {
        String detail = TextUtils.isEmpty(outcome.error) ? getString(R.string.app_ops_unknown) : outcome.error;
        // Dhizuku-only devices hit "no capable channel / Dhizuku cannot run
        // shell commands" on every action; that deserves the explain dialog
        // with the per-channel status, not a transient toast. Everything
        // else (timeouts, real command errors) keeps the toast path.
        if (detail.contains("Requires root or Shizuku")
                || detail.contains("Dhizuku")) {
            showPrivilegeDialog(detail);
            return;
        }
        feedback(getString(R.string.app_ops_action_failed, detail));
    }

    /** Explains why the action cannot run, with each channel's live status. */
    private void showPrivilegeDialog(String detail) {
        // The localized summary line first; the engine reason (an
        // untranslated diagnostic) goes below it for power users.
        StringBuilder message = new StringBuilder(getString(R.string.app_ops_no_capable_channel));
        if (!TextUtils.equals(detail, getString(R.string.app_ops_no_capable_channel))) {
            message.append('\n').append(detail);
        }
        for (String line : appOpsPort.channelStatusLines()) {
            message.append('\n').append(line);
        }
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.app_ops_privilege_required_title))
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null));
    }

    /** Puts a switch back where it was after its action failed. */
    private void revertSwitch(CompoundButton btn, boolean attempted) {
        btn.setChecked(!attempted);
        toastFailure(new CommandOutcome(false, appOpsPort.lastError()));
    }

    private void loadData() {
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            data = appOpsPort.loadAppDetails(packageName);
            mainHandler.post(() -> {
                progressBar.setVisibility(View.GONE);
                bindData();
            });
        });
    }

    private void bindData() {
        if (data == null) return;
        toolbar.setTitle(data.label);
        toolbar.setSubtitle(data.packageName);

        // No root/Shizuku backend: explain why the live state is empty and
        // disable every mutating control instead of letting the user press
        // placebo buttons that silently do nothing. The banner lists the
        // live status of each privilege channel so the user can see which
        // one is missing what.
        boolean elevated = data.elevatedAvailable;
        if (bannerError != null) {
            bannerError.setVisibility(elevated ? View.GONE : View.VISIBLE);
            if (!elevated && bannerErrorText != null) {
                StringBuilder banner = new StringBuilder(getString(R.string.app_ops_requires_elevated));
                for (String line : appOpsPort.channelStatusLines()) {
                    banner.append('\n').append(line);
                }
                bannerErrorText.setText(banner);
            }
        }

        // Suspend / disable buttons carry their undo path: the label always
        // reflects what the next tap will do.
        btnSuspend.setText(getString(data.isSuspended
                ? R.string.app_ops_action_unsuspend
                : R.string.app_ops_action_suspend));
        btnDisable.setText(getString(data.isEnabled
                ? R.string.app_ops_action_disable
                : R.string.app_ops_action_enable));

        btnForceStop.setEnabled(elevated);
        btnSuspend.setEnabled(elevated);
        btnDisable.setEnabled(elevated);
        btnClearData.setEnabled(elevated);
        btnUninstall.setEnabled(elevated);

        // Standby & Network
        tvStandbyBucketValue.setText(elevated ? data.standbyBucket : getString(R.string.app_ops_unknown));
        switchBatteryOpt.setEnabled(elevated);
        switchBlockNet.setEnabled(elevated);
        rowStandbyBucket.setEnabled(elevated);
        switchBatteryOpt.setChecked(elevated && data.isIgnoringBatteryOptimizations);
        switchBlockNet.setChecked(elevated && data.isNetworkBlocked);

        // Populate System Permissions
        containerSystemPerms.removeAllViews();
        for (AppOpsPermissionInfo p : data.systemPermissions) {
            containerSystemPerms.addView(createPermissionRow(p, true));
        }

        // Populate Runtime Permissions (Smart Dual Verification)
        containerRuntimePerms.removeAllViews();
        if (data.runtimePermissions.isEmpty()) {
            TextView none = new TextView(this);
            none.setPadding(30, 24, 30, 24);
            none.setText(R.string.app_ops_no_runtime_perms);
            none.setTextColor(secondaryLabelColor());
            containerRuntimePerms.addView(none);
        } else {
            for (AppOpsPermissionInfo p : data.runtimePermissions) {
                containerRuntimePerms.addView(createPermissionRow(p, false));
            }
        }

        // Populate Granular AppOps
        containerAppOps.removeAllViews();
        for (AppOpsEntryInfo op : data.appOps) {
            containerAppOps.addView(createAppOpRow(op));
        }

        // Populate App Metadata Info
        containerInfo.removeAllViews();
        populateInfoSection();

        // Re-apply active search filter so filtered results don't get reset when toggling switches
        if (searchEdit != null && searchEdit.getText() != null) {
            String q = searchEdit.getText().toString().trim().toLowerCase();
            if (!TextUtils.isEmpty(q)) {
                filterDetailViews(q);
            }
        }
    }

    private View createPermissionRow(AppOpsPermissionInfo p, boolean isSpecialSystem) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(28, 22, 28, 22);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lparams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textCol.setLayoutParams(lparams);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(p.label);
        tvTitle.setTextSize(14f);
        tvTitle.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        textCol.addView(tvTitle);

        // Localized one-line description under the identifier; the
        // identifier itself stays untranslated.
        if (!TextUtils.isEmpty(p.description)) {
            TextView tvPermDesc = new TextView(this);
            tvPermDesc.setText(p.description);
            tvPermDesc.setTextSize(12f);
            tvPermDesc.setTextColor(secondaryLabelColor());
            tvPermDesc.setPadding(0, 2, 0, 0);
            textCol.addView(tvPermDesc);
        }
        row.setTag(p.label + " " + p.name + " " + p.opName + " " + p.description);

        // SMART TAG: Fake Granted (Restrained)
        if (p.isFakeGranted) {
            TextView tvFake = new TextView(this);
            tvFake.setText(getString(R.string.app_ops_tag_fake_granted));
            tvFake.setTextSize(11f);
            tvFake.setTextColor(MaterialColors.getColor(this,
                    com.google.android.material.R.attr.colorError, 0xFFFF5722));
            tvFake.setPadding(0, 4, 0, 0);
            textCol.addView(tvFake);
        }

        row.addView(textCol);

        MaterialSwitch sw = new MaterialSwitch(this);
        sw.setChecked(p.isGranted);
        sw.setEnabled(data.elevatedAvailable);
        sw.setOnCheckedChangeListener((btn, isChecked) -> {
            if (!btn.isPressed()) return;
            AppExecutors.io().execute(() -> {
                boolean ok;
                if (isSpecialSystem) {
                    // These are AppOps-controlled special access entries; the
                    // package-level op mode is the real mechanism. Never touch
                    // the UID mode here: it silently affects every app sharing
                    // the uid and creates the "fake granted" state this screen
                    // warns about.
                    ok = appOpsPort.setAppOpMode(packageName, p.opName, isChecked ? "allow" : "ignore");
                } else {
                    // Runtime permissions are platform-managed: grant/revoke
                    // through pm and reset the op to "default" so an earlier
                    // forced ignore/deny does not keep silently dropping the
                    // permission after re-granting. The kernel-level dialog
                    // (long press) is the place for UID-wide modes.
                    ok = appOpsPort.setPermissionGranted(packageName, p.name, isChecked)
                            && appOpsPort.setAppOpMode(packageName, p.opName, "default");
                }
                mainHandler.post(() -> {
                    if (!ok) {
                        btn.setChecked(!isChecked);
                        toastFailure(new CommandOutcome(false, appOpsPort.lastError()));
                        return;
                    }
                    // Re-read from the platform instead of trusting the toggle:
                    // the command may have succeeded while the state differs.
                    loadData();
                });
            });
        });

        // HIDDEN KERNEL CONTROL: Long press switch or row to open full kernel AppOp mode dialog!
        View.OnLongClickListener longClickListener = v -> {
            showKernelOpModeDialog(p);
            return true;
        };
        sw.setOnLongClickListener(longClickListener);
        row.setOnLongClickListener(longClickListener);

        row.addView(sw);

        return row;
    }

    private void showKernelOpModeDialog(AppOpsPermissionInfo p) {
        String[] modes = {
                getString(R.string.app_ops_mode_allow_normal),
                getString(R.string.app_ops_mode_ignore_silent),
                getString(R.string.app_ops_mode_deny_hard),
                getString(R.string.app_ops_mode_default)
        };
        String[] cmdModes = {"allow", "ignore", "deny", "default"};

        String currentEffective = !TextUtils.isEmpty(p.uidMode) && !"default".equalsIgnoreCase(p.uidMode) ? p.uidMode : p.opMode;
        int checked = 0;
        for (int i = 0; i < cmdModes.length; i++) {
            if (cmdModes[i].equalsIgnoreCase(currentEffective)) {
                checked = i;
                break;
            }
        }

        final int[] selected = {checked};
        androidx.appcompat.app.AlertDialog kernelDialog = DialogUtil.showHorizontal(
                BaseDialog.builder(this)
                .setTitle(getString(R.string.app_ops_kernel_op_title, p.label))
                .setSingleChoiceItems(modes, checked, (dialog, which) -> selected[0] = which)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String newMode = cmdModes[selected[0]];
                    AppExecutors.io().execute(() -> {
                        // Explicit kernel-level control chosen by the user: apply
                        // to the UID layer and package layer, and verify.
                        CommandOutcome ok = runChecked(() ->
                                appOpsPort.setAppOpMode(packageName, p.opName, newMode, true));
                        mainHandler.post(() -> {
                            if (ok.success) {
                                feedback(getString(R.string.app_ops_toast_mode_set, p.label, newMode));
                                loadData();
                            } else {
                                toastFailure(ok);
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(kernelDialog);
    }

    private View createAppOpRow(AppOpsEntryInfo op) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(28, 20, 28, 20);
        row.setTag(op.label + " " + op.opName + " " + op.description);
        TypedValue outValue = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
        row.setBackgroundResource(outValue.resourceId);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lparams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textCol.setLayoutParams(lparams);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(op.label);
        tvTitle.setTextSize(14f);
        textCol.addView(tvTitle);

        if (!TextUtils.isEmpty(op.description)) {
            TextView tvDesc = new TextView(this);
            tvDesc.setText(op.description);
            tvDesc.setTextSize(12f);
            tvDesc.setTextColor(secondaryLabelColor());
            tvDesc.setPadding(0, 2, 0, 0);
            textCol.addView(tvDesc);
        }

        if (!TextUtils.isEmpty(op.lastAccessTime) || !TextUtils.isEmpty(op.rejectTime)) {
            TextView tvTime = new TextView(this);
            String t = !TextUtils.isEmpty(op.lastAccessTime)
                    ? getString(R.string.app_ops_last_accessed, op.lastAccessTime)
                    : getString(R.string.app_ops_rejected, op.rejectTime);
            tvTime.setText(t);
            tvTime.setTextSize(11f);
            tvTime.setTextColor(MaterialColors.getColor(this,
                    com.google.android.material.R.attr.colorPrimary, 0xFF4CAF50));
            textCol.addView(tvTime);
        }

        row.addView(textCol);

        // Mode badge & Chevron
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.HORIZONTAL);
        rightCol.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvMode = new TextView(this);
        tvMode.setText(formatModeLabel(op.mode));
        tvMode.setTextSize(13f);
        tvMode.setTextColor(getModeColor(op.mode));
        rightCol.addView(tvMode);

        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.chevron_right_24px);
        chev.setAlpha(0.4f);
        rightCol.addView(chev);

        row.addView(rightCol);

        row.setOnClickListener(v -> showOpModeDialog(op));
        return row;
    }

    private void showOpModeDialog(AppOpsEntryInfo op) {
        String[] modes = {
                getString(R.string.app_ops_mode_default),
                getString(R.string.app_ops_mode_allow),
                getString(R.string.app_ops_mode_ignore),
                getString(R.string.app_ops_mode_deny)
        };
        String[] cmdModes = {"default", "allow", "ignore", "deny"};

        int checked = 0;
        for (int i = 0; i < cmdModes.length; i++) {
            if (cmdModes[i].equalsIgnoreCase(op.mode)) {
                checked = i;
                break;
            }
        }

        final int[] selected = {checked};
        androidx.appcompat.app.AlertDialog modeDialog = DialogUtil.showHorizontal(
                BaseDialog.builder(this)
                .setTitle(op.label)
                .setSingleChoiceItems(modes, checked, (dialog, which) -> selected[0] = which)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String newMode = cmdModes[selected[0]];
                    AppExecutors.io().execute(() -> {
                        CommandOutcome ok = runChecked(() ->
                                appOpsPort.setAppOpMode(packageName, op.opName, newMode));
                        mainHandler.post(() -> {
                            if (ok.success) {
                                loadData();
                            } else {
                                toastFailure(ok);
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(modeDialog);
    }

    private void showStandbyBucketPicker() {
        String[] buckets = {"Active (10)", "Working (20)", "Frequent (30)", "Rare (40)", "Restricted (45)"};
        String[] bucketCmds = {"active", "working_set", "frequent", "rare", "restricted"};

        int checked = 0;
        if (data != null && data.standbyBucket != null) {
            for (int i = 0; i < buckets.length; i++) {
                if (data.standbyBucket.startsWith(buckets[i].substring(0, 4))) {
                    checked = i;
                    break;
                }
            }
        }

        final int[] selected = {checked};
        androidx.appcompat.app.AlertDialog standbyDialog = DialogUtil.showHorizontal(
                BaseDialog.builder(this)
                .setTitle(R.string.app_ops_standby_bucket)
                .setSingleChoiceItems(buckets, checked, (dialog, which) -> selected[0] = which)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String chosen = bucketCmds[selected[0]];
                    AppExecutors.io().execute(() -> {
                        CommandOutcome ok = runChecked(() ->
                                appOpsPort.setStandbyBucket(packageName, chosen));
                        mainHandler.post(() -> {
                            if (ok.success) {
                                loadData();
                            } else {
                                toastFailure(ok);
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(standbyDialog);
    }

    private void populateInfoSection() {
        DateFormat df = DateFormat.getDateTimeInstance();
        addInfoRow(getString(R.string.app_ops_info_version), data.versionName);
        addInfoRow(getString(R.string.app_ops_info_uid), String.valueOf(data.uid));
        addInfoRow(getString(R.string.app_ops_info_target_sdk), String.valueOf(data.targetSdk));
        addInfoRow(getString(R.string.app_ops_info_min_sdk), String.valueOf(data.minSdk));
        addInfoRow(getString(R.string.app_ops_info_primary_abi), data.primaryAbi);
        addInfoRow(getString(R.string.app_ops_info_data_dir), data.dataDir);
        addInfoRow(getString(R.string.app_ops_info_signature), data.signaturesSha256);
        addInfoRow(getString(R.string.app_ops_info_installed_from), data.installer);
        addInfoRow(getString(R.string.app_ops_info_installed_date),
                data.firstInstallTime > 0 ? df.format(new Date(data.firstInstallTime)) : getString(R.string.app_ops_unknown));
        addInfoRow(getString(R.string.app_ops_info_updated_date),
                data.lastUpdateTime > 0 ? df.format(new Date(data.lastUpdateTime)) : getString(R.string.app_ops_unknown));
        addInfoRow(getString(R.string.app_ops_info_debuggable),
                data.isDebuggable ? getString(R.string.app_ops_yes) : getString(R.string.app_ops_no));
        addInfoRow(getString(R.string.app_ops_info_backup_allowed),
                data.isBackupAllowed ? getString(R.string.app_ops_yes) : getString(R.string.app_ops_no));
        addInfoRow(getString(R.string.app_ops_info_launcher_entry),
                data.hasLauncherEntry ? getString(R.string.app_ops_yes) : getString(R.string.app_ops_no));
    }

    private void addInfoRow(String title, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, 8, 0, 8);
        row.setTag(title + " " + value);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(12f);
        t.setTextColor(secondaryLabelColor());
        row.addView(t);

        TextView v = new TextView(this);
        v.setText(TextUtils.isEmpty(value) ? getString(R.string.app_ops_none) : value);
        v.setTextSize(13.5f);
        v.setTextIsSelectable(true);
        row.addView(v);

        containerInfo.addView(row);
    }

    private String formatModeLabel(String mode) {
        if ("allow".equalsIgnoreCase(mode)) return getString(R.string.app_ops_mode_allow);
        if ("ignore".equalsIgnoreCase(mode)) return getString(R.string.app_ops_mode_ignore);
        if ("deny".equalsIgnoreCase(mode)) return getString(R.string.app_ops_mode_deny);
        if ("foreground".equalsIgnoreCase(mode)) return getString(R.string.app_ops_mode_foreground);
        if ("ask".equalsIgnoreCase(mode)) return getString(R.string.app_ops_mode_ask);
        return getString(R.string.app_ops_mode_default);
    }

    private int getModeColor(String mode) {
        if ("allow".equalsIgnoreCase(mode)) return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorPrimary, 0xFF4CAF50);
        if ("ignore".equalsIgnoreCase(mode)) return secondaryLabelColor();
        if ("deny".equalsIgnoreCase(mode)) return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorError, 0xFFF44336);
        return secondaryLabelColor();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }
}
