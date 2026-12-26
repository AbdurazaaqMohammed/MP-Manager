package io.github.abdurazaaqmohammed.ui.mcp;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.ClipboardManager;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.mcp.McpPathPolicy;
import io.github.abdurazaaqmohammed.mcp.McpPrefs;
import io.github.abdurazaaqmohammed.mcp.McpServerService;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Settings + control panel for the MCP service: start/stop, connect URL,
 * port, home folder, bearer-token auth and the ordered path rules that decide
 * what the AI may read or write (MT Manager style: home is always read/write,
 * everything else follows the rules).
 */
public class McpServerActivity extends BaseActivity {

    private static final String KEY_SCROLL_Y = "mcp_scroll_y";

    private TextView status;
    private TextView url;
    private TextView requestCount;
    private MaterialButton toggle;
    private EditText portInput;
    private EditText homeInput;
    private MaterialSwitch authSwitch;
    private MaterialSwitch autoStartSwitch;
    private TextView tokenView;
    private LinearLayout rulesContainer;
    private ScrollView pageScroll;
    private int pendingScrollY = -1;

    private final Handler handler = AppExecutors.mainHandler();
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            // Port/home texts ride framework view state (both have ids and
            // restore after the prefs setText above them); the page
            // ScrollView has no id, so its offset round-trips here and
            // reapplies when the rule rows next render.
            pendingScrollY = savedInstanceState.getInt(KEY_SCROLL_Y, -1);
        }
        setContentView(R.layout.activity_mcp_server);
        MaterialToolbar toolbar = findViewById(R.id.mcp_toolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.getMenu().add(getString(R.string.mcp_regenerate_token))
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(this::onMenuItem);

        status = findViewById(R.id.mcpStatus);
        url = findViewById(R.id.mcpUrl);
        requestCount = findViewById(R.id.mcpRequestCount);
        toggle = findViewById(R.id.mcpToggle);
        portInput = findViewById(R.id.mcpPort);
        homeInput = findViewById(R.id.mcpHome);
        authSwitch = findViewById(R.id.mcpAuthSwitch);
        autoStartSwitch = findViewById(R.id.mcpAutoStartSwitch);
        tokenView = findViewById(R.id.mcpToken);
        rulesContainer = findViewById(R.id.mcpRulesContainer);
        pageScroll = findScrollView(getWindow().getDecorView());
        MaterialButton addRule = findViewById(R.id.mcpAddRule);
        MaterialButton apply = findViewById(R.id.mcpApply);

        // The inflater factory does not reach the text-field inputs, and the
        // status/token labels are programmatic text: apply explicitly.
        AppFont.applyTo(status);
        AppFont.applyTo(url);
        AppFont.applyTo(requestCount);
        AppFont.applyTo(tokenView);
        AppFont.applyTo(portInput);
        AppFont.applyTo(homeInput);
        AppFont.applyTo(authSwitch);
        AppFont.applyTo(autoStartSwitch);

        portInput.setText(String.valueOf(McpPrefs.getPort(this)));
        homeInput.setText(McpPrefs.getHome(this).getPath());
        authSwitch.setChecked(McpPrefs.authEnabled(this));
        autoStartSwitch.setChecked(McpPrefs.isAutoStartEnabled(this));
        tokenView.setText(getString(R.string.mcp_token_value, McpPrefs.getToken(this)));

        url.setOnClickListener(v -> copy(url.getText().toString()));
        tokenView.setOnClickListener(v -> copy(McpPrefs.getToken(this)));

        toggle.setOnClickListener(v -> {
            if (McpServerService.isRunning()) {
                stopService(new Intent(this, McpServerService.class));
            } else {
                applyAndStart();
            }
            refreshStatus();
        });
        apply.setOnClickListener(v -> {
            applySettings();
            if (McpServerService.isRunning()) {
                // Restart in place so the new port/home/token/policy take effect.
                Intent restart = new Intent(this, McpServerService.class);
                restart.putExtra(McpServerService.EXTRA_RESTART, true);
                ContextCompat.startForegroundService(this, restart);
            }
            MpFeedback.show(this, getString(R.string.mcp_settings_applied), null);
            refreshStatus();
        });
        addRule.setOnClickListener(v -> showAddRuleDialog());
        authSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            McpPrefs.setAuthEnabled(this, isChecked);
            tokenView.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        });
        autoStartSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                McpPrefs.setAutoStartEnabled(this, isChecked));
        tokenView.setVisibility(McpPrefs.authEnabled(this) ? View.VISIBLE : View.GONE);
    }

    private boolean onMenuItem(MenuItem item) {
        McpPrefs.regenerateToken(this);
        tokenView.setText(getString(R.string.mcp_token_value, McpPrefs.getToken(this)));
        MpFeedback.show(this, getString(R.string.mcp_token_regenerated), null);
        return true;
    }

    private void applyAndStart() {
        applySettings();
        ContextCompat.startForegroundService(this, new Intent(this, McpServerService.class));
    }

    private void applySettings() {
        try {
            int port = Integer.parseInt(portInput.getText().toString().trim());
            if (port < 1024 || port > 65535) throw new NumberFormatException();
            McpPrefs.setPort(this, port);
        } catch (NumberFormatException ignored) {
        }
        String home = homeInput.getText().toString().trim();
        if (!home.isEmpty()) {
            McpPrefs.setHome(this, home);
        }
    }

    private void refreshStatus() {
        boolean running = McpServerService.isRunning();
        int port = McpPrefs.getPort(this);
        status.setText(running ? getString(R.string.mcp_status_running) : getString(R.string.mcp_status_stopped));
        url.setText("http://" + (running ? McpServerService.currentUrl(this)
                : "127.0.0.1:" + port + "/mcp"));
        requestCount.setText(getString(R.string.mcp_request_count, McpServerService.getRequestCount()));
        toggle.setText(running ? getString(R.string.mcp_stop) : getString(R.string.mcp_start));
        if (running) {
            renderRules();
        }
    }

    private void renderRules() {
        rulesContainer.removeAllViews();
        JsonArray rules;
        try {
            rules = JsonParser.parseString(McpPrefs.getRulesJson(this)).getAsJsonArray();
        } catch (Exception e) {
            rules = new JsonArray();
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < rules.size(); i++) {
            final int index = i;
            JsonObject rule;
            try {
                rule = rules.get(i).getAsJsonObject();
            } catch (Exception e) {
                continue;
            }
            TextView row = (TextView) inflater.inflate(android.R.layout.simple_list_item_1, rulesContainer, false);
            String mode = rule.has("mode") ? rule.get("mode").getAsString() : "?";
            String path = rule.has("path") ? rule.get("path").getAsString() : "?";
            row.setText(getString(R.string.mcp_rule_row, mode, path));
            row.setMinimumHeight(dp(48));
            row.setGravity(Gravity.CENTER_VERTICAL);
            AppFont.applyTo(row);
            row.setOnClickListener(v -> confirmDeleteRule(index));
            rulesContainer.addView(row);
        }
        TextView home = new TextView(this);
        home.setText(getString(R.string.mcp_rule_home, McpPrefs.getHome(this).getPath()));
        home.setMinimumHeight(dp(48));
        home.setGravity(Gravity.CENTER_VERTICAL);
        AppFont.applyTo(home);
        rulesContainer.addView(home, 0);
        if (pendingScrollY > 0 && pageScroll != null) {
            int restoreY = pendingScrollY;
            pendingScrollY = -1;
            // The re-rendered rows have no height until the next layout,
            // so the offset can only land after that pass.
            pageScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            pageScroll.getViewTreeObserver()
                                    .removeOnGlobalLayoutListener(this);
                            pageScroll.scrollTo(0, restoreY);
                        }
                    });
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pageScroll != null) {
            outState.putInt(KEY_SCROLL_Y, pageScroll.getScrollY());
        }
    }

    private static ScrollView findScrollView(View root) {
        if (root instanceof ScrollView scroll) return scroll;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScrollView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void confirmDeleteRule(int index) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.mcp_delete_rule)
                .setMessage(R.string.mcp_delete_rule_msg)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        JsonArray rules = JsonParser.parseString(McpPrefs.getRulesJson(this)).getAsJsonArray();
                        JsonArray updated = new JsonArray();
                        for (int i = 0; i < rules.size(); i++) {
                            if (i != index) updated.add(rules.get(i));
                        }
                        McpPrefs.setRulesJson(this, updated.toString());
                    } catch (Exception ignored) {
                    }
                    renderRules();
                })
                .setNegativeButton(android.R.string.cancel, null);
        applyDialogChrome(DialogUtil.showHorizontal(builder));
    }

    private void showAddRuleDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.mcp_rule_path_hint), null, false);
        EditText pathInput = field.getEditText();
        int pad = dp(20);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String[] modes = {McpPathPolicy.MODE_RW, McpPathPolicy.MODE_RO, McpPathPolicy.MODE_DENY};
        builder.setTitle(R.string.mcp_add_rule)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String path = pathInput.getText().toString().trim();
                    if (path.isEmpty()) return;
                    MaterialAlertDialogBuilder modeBuilder = BaseDialog.builder(this)
                            .setTitle(R.string.mcp_rule_mode_title)
                            .setItems(modes, (d2, w2) -> {
                                try {
                                    JsonArray rules = JsonParser.parseString(
                                            McpPrefs.getRulesJson(this)).getAsJsonArray();
                                    JsonObject rule = new JsonObject();
                                    rule.addProperty("path", path);
                                    rule.addProperty("mode", modes[w2]);
                                    rules.add(rule);
                                    McpPrefs.setRulesJson(this, rules.toString());
                                } catch (Exception ignored) {
                                }
                                renderRules();
                            });
                    AlertDialog modeDialog = DialogUtil.showHorizontal(modeBuilder);
                    applyDialogChrome(modeDialog);
                    if (modeDialog.getListView() != null) {
                        applyListChrome(modeDialog.getListView());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        applyDialogChrome(DialogUtil.showHorizontal(builder));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static void applyListChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyListChrome(group.getChildAt(i));
            }
        }
    }

    private void copy(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setText(text);
            MpFeedback.show(this, getString(R.string.copied), null);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        handler.postDelayed(refresh, 2000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }
}
