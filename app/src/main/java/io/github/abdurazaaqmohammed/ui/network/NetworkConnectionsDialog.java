package io.github.abdurazaaqmohammed.ui.network;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.network.common.FtpConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfilePort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoveryListener;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoverySession;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolInfo;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkController;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.PrivateKeyImporter;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/** A single connection editor. Switching protocol never loses the other tab's input. */
public final class NetworkConnectionsDialog implements AutoCloseable {
    /** FTP stays first because it is its own subsystem; the rest follow registration order. */
    private static final String FTP = "ftp";
    private final List<String> protocols = new ArrayList<>();
    /** Values of NetworkProfile.authentication; keep in sync with the backend contract. */
    private static final String AUTH_PASSWORD = "password";
    private static final String AUTH_PRIVATE_KEY = "private_key";
    private final MainActivity activity;
    private final NetworkController controller;
    private final NetworkConnectionPort networkPort = ServiceLocator.get().netNetworkConnectionPort();
    private final FtpProfilePort ftpPort = ServiceLocator.get().netFtpProfilePort();
    private final AlertDialog dialog;
    private final TabLayout tabs;
    private final NestedScrollView scroll;
    private final Map<String, Form> forms = new LinkedHashMap<>();
    private final Map<String, NetworkConnectionProfile> discovered = new LinkedHashMap<>();
    private final LinearLayout results;
    private final TextView discoveryStatus;
    private NetworkDiscoverySession discovery;
    private String protocol = "ftp";

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    public NetworkConnectionsDialog(MainActivity activity, NetworkController controller) {
        this.activity = activity;
        this.controller = controller;
        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_network_connections, null);
        tabs = root.findViewById(R.id.networkTabs);
        // Four tabs are wider than three: auto fills the row where they fit and scrolls where they
        // do not, instead of squeezing or clipping labels on narrow screens.
        tabs.setTabMode(TabLayout.MODE_AUTO);
        // Bounded scroll: the viewport re-measures against the space the dialog
        // leaves above the keyboard, so every field stays reachable.
        FrameLayout scrollHost = root.findViewById(R.id.networkScrollHost);
        LinearLayout container = root.findViewById(R.id.networkForms);
        scrollHost.removeView(container);
        scroll = KeyboardUtil.boundedScroll(activity, container);
        scrollHost.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        protocols.add(FTP);
        protocols.addAll(networkPort.protocolIds());
        for (String p : protocols) {
            tabs.addTab(tabs.newTab().setText(tabLabel(p)), false);
            Form form = new Form(p);
            forms.put(p, form);
            container.addView(form.view);
        }
        Form smb = forms.get("smb");
        TextView heading = new TextView(activity);
        heading.setText(R.string.network_discover);
        heading.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        heading.setPadding(0, dp(16), 0, dp(4));
        smb.view.addView(heading, 1);
        MaterialButton scan = textButton(R.string.network_scan_smb);
        scan.setOnClickListener(v -> startDiscovery(true));
        smb.view.addView(scan, 2);
        discoveryStatus = new TextView(activity);
        discoveryStatus.setText(R.string.network_discovery_help);
        smb.view.addView(discoveryStatus, 3);
        results = new LinearLayout(activity);
        results.setOrientation(LinearLayout.VERTICAL);
        smb.view.addView(results, 4);
        dialog = activity.dialogUtil.getDialogBuilder().setTitle(R.string.network_connections).setView(root)
                .setNegativeButton(android.R.string.cancel, null).setNeutralButton(R.string.save, null)
                .setPositiveButton(R.string.connect, null).create();
        dialog.setOnDismissListener(d -> stopDiscovery());
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> submit(true));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> submit(false));
            KeyboardUtil.resizeForIme(dialog);
        });
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) { select(protocols.get(tab.getPosition())); }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    public boolean isShowing() { return dialog.isShowing(); }

    public void show(String protocol) {
        boolean first = !dialog.isShowing();
        if (first) dialog.show();
        int index = protocols.indexOf(protocol);
        if (index < 0) index = 0;
        int previous = tabs.getSelectedTabPosition();
        tabs.selectTab(tabs.getTabAt(index));
        if (previous == index) select(protocols.get(index));
        if (first) reloadSaved();
    }

    private void select(String p) {
        protocol = p;
        for (Form form : forms.values()) form.view.setVisibility(form.protocol.equals(p) ? View.VISIBLE : View.GONE);
        scroll.scrollTo(0, 0);
        if (p.equals("smb")) startDiscovery(false);
        else stopDiscovery();
    }

    public void loadProfile(NetworkProfile profile) {
        forms.get(profile.protocol).load(profile, true);
    }

    public void loadFtpProfile(FtpProfile profile) { forms.get("ftp").load(profile); }

    private void reloadSaved() {
        List<FtpProfile> ftpProfiles = new ArrayList<>();
        for (FtpConnectionProfile dto : ftpPort.loadFtpProfiles(false)) {
            ftpProfiles.add(toFtpFeature(dto));
        }
        Form ftp = forms.get("ftp");
        ftp.ftpProfiles = ftpProfiles;
        ftp.refreshSaved();
        if (!ftp.dirty && ftp.savedName == null && !ftpProfiles.isEmpty()) {
            ftp.load(ftpProfiles.get(ftpPort.initialFtpSelectionIndex(false, ftpProfiles.size())));
        }
        AppExecutors.io().execute(() -> {
            try {
                List<NetworkConnectionProfile> loaded = networkPort.loadNetworkProfiles();
                activity.handler.post(() -> {
                    if (activity.isDestroyed() || !isShowing()) return;
                    for (String p : networkPort.protocolIds()) {
                        Form form = forms.get(p);
                        if (form == null) continue;
                        form.profiles = new ArrayList<>();
                        for (NetworkConnectionProfile dto : loaded) {
                            if (p.equals(dto.protocol)) form.profiles.add(toNetworkFeature(dto));
                        }
                        form.refreshSaved();
                    }
                });
            } catch (Exception e) {
                activity.handler.post(() -> {
                    if (!activity.isDestroyed()) new ErrorUtil(activity).showError(e);
                });
            }
        });
    }

    private void submit(boolean connect) {
        Form form = forms.get(protocol);
        boolean pin = form.pin.isChecked();
        boolean remember = form.remember.isChecked() || pin;
        if (protocol.equals("ftp")) {
            String host = form.address.getText().toString().trim();
            int port;
            try {
                port = Integer.parseInt(form.port.getText().toString().trim());
            } catch (NumberFormatException e) {
                form.port.setError(activity.getString(R.string.network_invalid_port)); return;
            }
            ValidationResult endpoint = networkPort.validateFtpEndpoint(host, port);
            if (!endpoint.valid()) {
                if ("port".equals(endpoint.errorField())) form.port.setError(endpoint.message());
                else form.address.setError(endpoint.message());
                return;
            }
            String name = networkPort.defaultFtpProfileName(form.name.getText().toString(), host, port);
            int security = networkPort.ftpSecurityIndexOf(form.security.getText().toString());
            FtpConnectionProfile dto = new FtpConnectionProfile(name, host, port,
                    form.username.getText().toString(), form.password.getText().toString(), false, security);
            if (!connect || remember) {
                ftpPort.saveFtpProfile(dto, form.savedName, pin);
                activity.getFtp().evictSpaceReports(name, form.savedName);
                activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                form.load(toFtpFeature(dto));
                reloadSaved();
            }
            if (connect) {
                boolean pane1 = activity.lastPaneSelected == 1;
                dialog.dismiss();
                activity.getFtp().connect(toFtpFeature(dto), pane1);
            } else feedback(R.string.network_connection_saved);
        } else {
            boolean keyAuth = protocol.equals("sftp") && form.keyAuth();
            if (protocol.equals("sftp")) {
                if (form.username.getText().toString().trim().isEmpty()) {
                    form.username.setError(activity.getString(R.string.network_sftp_username_required));
                    form.username.requestFocus(); return;
                }
                if (keyAuth) {
                    if (form.privateKeyContents == null || form.privateKeyContents.isEmpty()) {
                        form.keyName.setError(activity.getString(R.string.network_sftp_key_required));
                        form.keyName.requestFocus(); return;
                    }
                } else if (form.password.getText().toString().isEmpty()) {
                    form.password.setError(activity.getString(R.string.network_sftp_password_required));
                    form.password.requestFocus(); return;
                }
            }
            // A pin belongs to one server and account: never carry it to a different endpoint,
            // unless the user typed a new one on purpose.
            String hostKey = form.hostKey == null ? "" : form.hostKey.getText().toString().trim();
            if (form.hostKey != null && !hostKey.isEmpty()) {
                try { networkPort.normalizeFingerprint(hostKey); }
                catch (IllegalArgumentException e) {
                    form.hostKey.setError(activity.getString(R.string.network_sftp_key_invalid));
                    form.hostKey.requestFocus(); return;
                }
            }
            if (form.hostKey != null && !form.pinTouched && form.pinEndpoint != null
                    && !form.pinEndpoint.equals(form.endpoint())) {
                // The endpoint moved: drop the old server's key from the field too, so what is
                // saved matches what will actually be verified.
                hostKey = "";
                form.loading = true; form.hostKey.setText(""); form.loading = false;
            }
            // Clearing the field is how a saved key is deliberately forgotten.
            boolean pinDropped = form.hostKey != null && !form.loadedPin.isEmpty() && hostKey.isEmpty();
            NetworkConnectionProfile dto = new NetworkConnectionProfile();
            dto.protocol = protocol;
            dto.name = form.name.getText().toString().trim();
            dto.address = form.address.getText().toString().trim();
            dto.username = form.username.getText().toString();
            dto.password = keyAuth ? "" : form.password.getText().toString();
            dto.authentication = keyAuth ? AUTH_PRIVATE_KEY : AUTH_PASSWORD;
            dto.privateKey = protocol.equals("sftp") && keyAuth ? form.privateKeyContents : "";
            dto.privateKeyPassphrase = protocol.equals("sftp") && keyAuth
                    ? form.passphrase.getText().toString() : "";
            dto.privateKeyName = protocol.equals("sftp") && keyAuth ? form.privateKeyName : "";
            dto.domain = form.domain == null ? "" : form.domain.getText().toString().trim();
            dto.hostKeyFingerprint = hostKey;
            dto.previousName = form.savedName;
            ValidationResult validation = networkPort.validateNetworkProfile(dto);
            if (!validation.valid()) {
                // Point at the field the rule is about instead of always the address.
                String field = validation.errorField();
                String message = validation.message();
                if ("username".equals(field)) {
                    form.username.setError(message); form.username.requestFocus();
                } else if ("password".equals(field)) {
                    form.password.setError(message); form.password.requestFocus();
                } else if ("hostKey".equals(field)) {
                    if (form.hostKey != null) form.hostKey.setError(message);
                } else if ("key".equals(field)) {
                    if (form.keyName != null) form.keyName.setError(message);
                } else form.address.setError(message);
                return;
            }
            boolean pinReset = form.hostKey != null && form.savedName != null && !form.loadedPin.isEmpty()
                    && !form.loadedPin.equals(hostKey);
            if (connect) {
                // A saved profile still holds its old key, so a changed key can only take
                // effect by saving first: the connection would otherwise be refused.
                if (pinReset) {
                    form.hostKey.requestFocus();
                    feedback(hostKey.isEmpty()
                            ? R.string.network_sftp_key_cleared : R.string.network_sftp_key_save_first);
                    return;
                }
                if (form.hostKey != null) form.pinEndpoint = hostKey.isEmpty() ? null : form.endpoint();
                boolean pane1 = activity.lastPaneSelected == 1;
                dialog.dismiss();
                controller.connect(toNetworkFeature(dto), remember, pin, pane1);
            } else {
                controller.runOperation(activity.getString(R.string.save),
                        () -> networkPort.saveNetworkProfile(dto, pin), () -> {
                            activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                            if (!isShowing()) return;
                            form.load(toNetworkFeature(dto), true);
                            reloadSaved();
                            feedback(pinDropped
                                    ? R.string.network_sftp_key_cleared_saved : R.string.network_connection_saved);
                        });
            }
        }
    }

    private void startDiscovery(boolean rescan) {
        if (!isShowing() || !protocol.equals("smb")) return;
        if (discovery != null && !rescan) return;
        controller.withLocalNetworkPermission(() -> {
            if (!isShowing() || !protocol.equals("smb")) return;
            stopDiscovery();
            if (rescan) { discovered.clear(); results.removeAllViews(); }
            NetworkDiscoverySession session = networkPort.createDiscovery(new NetworkDiscoveryListener() {
                @Override public void onFound(NetworkConnectionProfile profile) {
                    if (!isShowing()) return;
                    discovered.put(networkPort.discoveryEndpointKey(profile), profile);
                    results.removeAllViews();
                    for (NetworkConnectionProfile found : discovered.values()) {
                        MaterialButton result = textButton(0);
                        result.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        result.setText((found.protocol.equals("smb") ? "SMB • " : "WebDAV • ") + found.name + "\n" + found.address);
                        result.setOnClickListener(v -> {
                            Form target = forms.get(found.protocol);
                            target.load(toNetworkFeature(found), false);
                            if (!found.protocol.equals(protocol)) show(found.protocol);
                            else scroll.scrollTo(0, 0);
                            target.address.requestFocus();
                            target.address.setSelection(target.address.length());
                        });
                        results.addView(result);
                    }
                }
                @Override public void onStatus(String message) { discoveryStatus.setText(message); }
            });
            discovery = session;
            session.start();
            session.scanSmb();
        });
    }

    private void stopDiscovery() {
        if (discovery != null) discovery.close();
        discovery = null;
    }

    @Override public void close() { stopDiscovery(); dialog.dismiss(); }

    private int dp(int value) { return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f); }

    private static NetworkConnectionProfile toNetworkDto(NetworkProfile profile) {
        NetworkConnectionProfile dto = new NetworkConnectionProfile();
        dto.name = profile.name;
        dto.protocol = profile.protocol;
        dto.address = profile.address;
        dto.username = profile.username;
        dto.password = profile.password;
        dto.domain = profile.domain;
        dto.authentication = profile.authentication;
        dto.privateKey = profile.privateKey;
        dto.privateKeyPassphrase = profile.privateKeyPassphrase;
        dto.privateKeyName = profile.privateKeyName;
        dto.hostKeyFingerprint = profile.hostKeyFingerprint;
        dto.previousName = profile.previousName;
        return dto;
    }

    private static NetworkProfile toNetworkFeature(NetworkConnectionProfile dto) {
        NetworkProfile profile = new NetworkProfile();
        profile.name = dto.name;
        profile.protocol = dto.protocol;
        profile.address = dto.address;
        profile.username = dto.username;
        profile.password = dto.password;
        profile.domain = dto.domain;
        profile.authentication = dto.authentication;
        profile.privateKey = dto.privateKey;
        profile.privateKeyPassphrase = dto.privateKeyPassphrase;
        profile.privateKeyName = dto.privateKeyName;
        profile.hostKeyFingerprint = dto.hostKeyFingerprint;
        profile.previousName = dto.previousName;
        return profile;
    }

    private static FtpProfile toFtpFeature(FtpConnectionProfile dto) {
        return new FtpProfile(dto.getName(), dto.getIp(), dto.getPort(), dto.getUsername(),
                dto.getPassword(), dto.isServerProfile(), dto.getSecurityType());
    }

    /** Tab label for a registered protocol; FTP keeps its own fixed label. */
    private CharSequence tabLabel(String protocol) {
        if (FTP.equals(protocol)) return activity.getString(R.string.network_ftp_tab);
        NetworkProtocolInfo info = networkPort.protocolInfo(protocol);
        return info == null ? protocol : info.label();
    }

    /** Localized help text for a registered non-FTP protocol, with the WebDAV fallback. */
    private String protocolHelp(String protocol) {
        NetworkProtocolInfo info = networkPort.protocolInfo(protocol);
        return info == null ? activity.getString(R.string.network_webdav_help) : info.help();
    }

    /** Localized address hint for a registered non-FTP protocol, with the WebDAV fallback. */
    private String protocolAddressHint(String protocol) {
        NetworkProtocolInfo info = networkPort.protocolInfo(protocol);
        return info == null ? activity.getString(R.string.network_webdav_address) : info.addressHint();
    }

    private MaterialButton textButton(int label) {
        MaterialButton button = (MaterialButton) LayoutInflater.from(activity).inflate(R.layout.item_network_connection_button, null);
        if (label != 0) button.setText(label);
        button.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private final class Form {
        final String protocol;
        final LinearLayout view;
        final MaterialAutoCompleteTextView saved;
        final EditText name, address, username, password, port, domain;
        final TextInputLayout passwordBox;
        final MaterialAutoCompleteTextView security;
        /** SFTP-only sign-in method; null on every other form. */
        final MaterialAutoCompleteTextView authMode;
        /** SFTP-only private key block; all null on every other form. */
        final LinearLayout keyBlock;
        final MaterialButton chooseKey;
        final TextView keyName;
        final EditText passphrase;
        final TextInputLayout passphraseBox;
        String privateKeyContents = "";
        String privateKeyName = "";
        /** SFTP-only optional host key pin; null on every other form. */
        final EditText hostKey;
        final MaterialCheckBox remember, pin;
        final MaterialButton delete;
        List<NetworkProfile> profiles = new ArrayList<>();
        List<FtpProfile> ftpProfiles = new ArrayList<>();
        String savedName;
        /** Endpoint the current host key pin belongs to, so a pin is never reused for another server. */
        String pinEndpoint;
        /** Pin value the saved profile holds, so a changed key is recognized as a deliberate reset. */
        String loadedPin = "";
        /** True once the user edits the host key field, so an explicit pin is never discarded. */
        boolean pinTouched;
        boolean loading, dirty;

        Form(String p) {
            protocol = p;
            view = new LinearLayout(activity);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setVisibility(View.GONE);
            TextView help = new TextView(activity);
            help.setText(p.equals("ftp") ? activity.getString(R.string.network_ftp_help) : protocolHelp(p));
            view.addView(help);
            TextInputLayout savedBox = UiFields.dropdownBox(activity, activity.getString(R.string.network_saved_connections));
            saved = new MaterialAutoCompleteTextView(savedBox.getContext());
            UiFields.ensureInputPadding(saved);
            saved.setInputType(InputType.TYPE_NULL);
            savedBox.addView(saved, new LinearLayout.LayoutParams(-1, -2));
            addBox(savedBox);
            name = field(R.string.network_connection_name, InputType.TYPE_CLASS_TEXT);
            address = fieldText(p.equals("ftp") ? activity.getString(R.string.ip_address_hint)
                            : protocolAddressHint(p),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            port = p.equals("ftp") ? field(R.string.port, InputType.TYPE_CLASS_NUMBER) : null;
            username = field(p.equals("sftp") ? R.string.network_sftp_username
                    : R.string.network_username, InputType.TYPE_CLASS_TEXT);
            if (p.equals("sftp")) {
                TextInputLayout box = UiFields.box(activity, activity.getString(R.string.network_sftp_auth));
                authMode = new MaterialAutoCompleteTextView(activity);
                authMode.setInputType(InputType.TYPE_NULL);
                box.addView(authMode, new LinearLayout.LayoutParams(-1, -2));
                box.setEndIconMode(TextInputLayout.END_ICON_DROPDOWN_MENU);
                addBox(box);
                String[] options = activity.getResources().getStringArray(R.array.network_sftp_auth_options);
                authMode.setSimpleItems(options);
                authMode.setText(options[0], false);
            } else authMode = null;
            password = field(R.string.network_password, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            passwordBox = boxOf(password);
            if (p.equals("sftp")) {
                keyBlock = new LinearLayout(activity);
                keyBlock.setOrientation(LinearLayout.VERTICAL);
                chooseKey = textButton(R.string.network_sftp_choose_key);
                keyBlock.addView(chooseKey, new LinearLayout.LayoutParams(-1, -2));
                keyName = new TextView(activity);
                keyName.setText(R.string.network_sftp_key_none);
                keyName.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                keyName.setPadding(0, dp(4), 0, dp(4));
                keyName.setFocusable(true);
                keyBlock.addView(keyName);
                LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(-1, -2);
                keyParams.topMargin = dp(8);
                view.addView(keyBlock, keyParams);
                passphrase = field(R.string.network_sftp_key_passphrase,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                passphraseBox = boxOf(passphrase);
                passphraseBox.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
                chooseKey.setOnClickListener(v -> controller.choosePrivateKey(this::onPrivateKeyPicked));
                authMode.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        if (!loading) dirty = true;
                    }
                    @Override public void afterTextChanged(Editable s) { applyAuthMode(); }
                });
            } else {
                keyBlock = null; chooseKey = null; keyName = null; passphrase = null; passphraseBox = null;
            }
            domain = p.equals("smb") ? field(R.string.network_domain, InputType.TYPE_CLASS_TEXT)
                    : p.equals("s3") ? field(R.string.network_s3_region, InputType.TYPE_CLASS_TEXT) : null;
            if (p.equals("sftp")) {
                TextInputLayout box = UiFields.box(activity, activity.getString(R.string.network_sftp_key_fingerprint));
                hostKey = UiFields.field(box, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                hostKey.setSingleLine(true);
                box.setHelperText(activity.getString(R.string.network_sftp_key_help));
                addBox(box);
            } else hostKey = null;
            if (p.equals("ftp")) {
                TextInputLayout box = UiFields.dropdownBox(activity, activity.getString(R.string.ftp_security));
                security = new MaterialAutoCompleteTextView(box.getContext());
                UiFields.ensureInputPadding(security);
                security.setInputType(InputType.TYPE_NULL);
                box.addView(security, new LinearLayout.LayoutParams(-1, -2));
                addBox(box);
                List<String> options = networkPort.ftpSecurityOptions();
                security.setSimpleItems(options.toArray(new String[0]));
            } else security = null;
            remember = new MaterialCheckBox(activity);
            remember.setText(p.equals("ftp") ? R.string.network_remember_ftp : R.string.network_remember);
            view.addView(remember);
            pin = new MaterialCheckBox(activity);
            pin.setText(R.string.pin_to_sidebar);
            view.addView(pin);
            pin.setOnCheckedChangeListener((button, checked) -> {
                if (checked) remember.setChecked(true);
                remember.setEnabled(!checked);
            });
            delete = textButton(R.string.network_delete_connection);
            view.addView(delete);
            delete.setOnClickListener(v -> deleteSaved());
            saved.setOnItemClickListener((parent, v, index, id) -> {
                if (index == 0) { reset(); dirty = true; }
                else if (p.equals("ftp")) load(ftpProfiles.get(index - 1));
                else load(profiles.get(index - 1), true);
            });
            reset();
            TextWatcher edits = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { if (!loading) dirty = true; }
                @Override public void afterTextChanged(Editable s) {}
            };
            for (EditText edit : new EditText[]{name, address, port, username, password, domain, security, passphrase})
                if (edit != null) edit.addTextChangedListener(edits);
            if (hostKey != null) hostKey.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    // Typing in this field is a deliberate pin (or a deliberate clear).
                    if (!loading) { dirty = true; pinTouched = true; hostKey.setError(null); }
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            // Password is the default: hide the key controls before the form is first shown.
            applyAuthMode();
        }

        private void addBox(TextInputLayout box) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = dp(8);
            view.addView(box, params);
        }

        /** TextInputLayout moves its EditText into an internal frame, so walk up to find the box. */
        private static TextInputLayout boxOf(EditText field) {
            for (ViewParent parent = field.getParent(); parent != null; parent = parent.getParent())
                if (parent instanceof TextInputLayout) return (TextInputLayout) parent;
            throw new IllegalStateException("Field is not inside a TextInputLayout");
        }

        private EditText field(int hint, int type) {
            EditText edit = fieldText(activity.getString(hint), type);
            if (hint == R.string.network_password) boxOf(edit).setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            return edit;
        }

        private EditText fieldText(String hint, int type) {
            TextInputLayout box = UiFields.box(activity, hint);
            final EditText edit = UiFields.field(box, type);
            edit.setSingleLine(true);
            // A corrected field should stop showing the mistake it had.
            edit.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (!loading) edit.setError(null);
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            addBox(box);
            return edit;
        }

        /**
         * Host, port and account together, normalized: what a host key pin is actually valid for.
         * The host is case-insensitive, but the SSH account name is case-sensitive and is compared
         * exactly as the profile stores it.
         * Falls back to the raw text when the address is not yet a usable SFTP URL.
         */
        private String endpoint() {
            return networkPort.pinEndpointKey(address.getText().toString(),
                    port == null ? null : port.getText().toString(), username.getText().toString());
        }

        private void clearErrors() {
            for (EditText edit : new EditText[]{name, address, username, password, port, domain, security, hostKey, passphrase})
                if (edit != null) edit.setError(null);
            if (keyName != null) keyName.setError(null);
            if (chooseKey != null) chooseKey.setError(null);
        }

        /** True when the SFTP form is set to authenticate with an imported private key. */
        private boolean keyAuth() {
            if (authMode == null) return false;
            String[] options = activity.getResources().getStringArray(R.array.network_sftp_auth_options);
            CharSequence current = authMode.getText();
            for (int i = 0; i < options.length; i++) if (options[i].contentEquals(current)) return i == 1;
            return false;
        }

        private void applyAuthMode() {
            if (authMode == null) return;
            boolean key = keyAuth();
            passwordBox.setVisibility(key ? View.GONE : View.VISIBLE);
            keyBlock.setVisibility(key ? View.VISIBLE : View.GONE);
            passphraseBox.setVisibility(key ? View.VISIBLE : View.GONE);
        }

        private void onPrivateKeyPicked(PrivateKeyImporter.Result result) {
            if (!isShowing()) return;
            privateKeyContents = result.contents;
            privateKeyName = result.name;
            keyName.setText(activity.getString(R.string.network_sftp_key_selected, result.name));
            keyName.setError(null);
            dirty = true;
            applyAuthMode();
            feedback(activity.getString(R.string.network_sftp_key_imported, result.name));
        }

        void refreshSaved() {
            List<String> names = new ArrayList<>();
            names.add(activity.getString(R.string.network_new_connection));
            if (protocol.equals("ftp")) for (FtpProfile profile : ftpProfiles) names.add(profile.getName());
            else for (NetworkProfile profile : profiles) names.add(profile.name);
            saved.setSimpleItems(names.toArray(new String[0]));
            saved.setText(savedName == null ? names.get(0) : savedName, false);
            delete.setVisibility(savedName == null ? View.GONE : View.VISIBLE);
        }

        void reset() {
            loading = true;
            savedName = null;
            pinEndpoint = null;
            loadedPin = "";
            pinTouched = false;
            name.setText("");
            address.setText(protocol.equals("ftp") ? "" : protocol.equals("sftp") ? "sftp://"
                    : protocol.equals("smb") ? "smb://" : "https://");
            username.setText(""); password.setText("");
            if (authMode != null) authMode.setText(
                    activity.getResources().getStringArray(R.array.network_sftp_auth_options)[0], false);
            privateKeyContents = "";
            privateKeyName = "";
            if (passphrase != null) passphrase.setText("");
            if (keyName != null) keyName.setText(R.string.network_sftp_key_none);
            applyAuthMode();
            if (port != null) port.setText("21");
            if (domain != null) domain.setText("");
            if (hostKey != null) hostKey.setText("");
            if (security != null) security.setText(networkPort.ftpSecurityLabel(0), false);
            pin.setChecked(false); remember.setChecked(false);
            address.setError(null);
            clearErrors();
            dirty = false; loading = false;
            refreshSaved();
        }

        void load(NetworkProfile profile, boolean savedProfile) {
            loading = true;
            savedName = savedProfile ? profile.name : null;
            name.setText(profile.name); address.setText(profile.address);
            username.setText(profile.username); password.setText(profile.password);
            if (authMode != null) {
                String[] options = activity.getResources().getStringArray(R.array.network_sftp_auth_options);
                boolean key = AUTH_PRIVATE_KEY.equals(profile.authentication);
                authMode.setText(options[key ? 1 : 0], false);
                passphrase.setText(profile.privateKeyPassphrase == null ? "" : profile.privateKeyPassphrase);
                privateKeyContents = profile.privateKey == null ? "" : profile.privateKey;
                privateKeyName = profile.privateKeyName == null ? "" : profile.privateKeyName;
                keyName.setText(privateKeyName.isEmpty()
                        ? activity.getString(R.string.network_sftp_key_none)
                        : activity.getString(R.string.network_sftp_key_selected, privateKeyName));
                applyAuthMode();
            }
            if (domain != null) domain.setText(profile.domain);
            if (hostKey != null) {
                String fingerprint = networkPort.pinnedFingerprintForDisplay(toNetworkDto(profile));
                hostKey.setText(fingerprint);
                loadedPin = fingerprint;
                pinEndpoint = fingerprint.isEmpty() ? null : endpoint();
                pinTouched = false;
            }
            pin.setChecked(savedProfile && networkPort.isPinned(toNetworkDto(profile).pinId()));
            remember.setChecked(savedProfile);
            address.setError(null);
            clearErrors();
            dirty = !savedProfile; loading = false;
            refreshSaved();
        }

        void load(FtpProfile profile) {
            loading = true;
            savedName = profile.getName();
            name.setText(profile.getName()); address.setText(profile.getIp()); port.setText(String.valueOf(profile.getPort()));
            username.setText(profile.getUsername()); password.setText(profile.getPassword());
            security.setText(networkPort.ftpSecurityLabel(profile.getSecurityType()), false);
            pin.setChecked(ftpPort.isFtpProfilePinned(profile.getName()));
            remember.setChecked(true);
            for (int i = 0; i < ftpProfiles.size(); i++) if (ftpProfiles.get(i).getName().equals(profile.getName())) {
                ftpPort.setLastSelectedFtpProfileIndex(false, i);
                break;
            }
            dirty = false; loading = false;
            refreshSaved();
        }

        private void deleteSaved() {
            if (savedName == null) return;
            String name = savedName;
            activity.dialogUtil.getDialogBuilder().setTitle(R.string.network_delete_connection)
                    .setMessage(activity.getString(R.string.network_delete_connection_confirm, name))
                    .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.delete, (d, w) -> {
                        if (protocol.equals("ftp")) {
                            ftpPort.deleteFtpProfile(name, false);
                            activity.getFtp().evictSpaceReports(name, null);
                            activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                            reset(); reloadSaved();
                        } else {
                            controller.runOperation(activity.getString(R.string.delete),
                                    () -> networkPort.deleteNetworkProfile(protocol, name), () -> {
                                        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                                        if (isShowing()) { reset(); reloadSaved(); }
                                    });
                        }
                    }).show();
        }
    }
}
