package io.github.abdurazaaqmohammed.ui.ftp;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;
import io.github.abdurazaaqmohammed.feature.ftp.ProfileManager;

import io.github.abdurazaaqmohammed.ui.network.ftp.ProfileAdapter;
import android.content.Context;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.StringRes;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;

public class ProfileHelper {
    private final MainActivity context;
    private final TextView portInput, userInput, passInput, ipInput;
    private final MaterialAutoCompleteTextView profileSpinner;
    private final ImageButton profileManageButton;
    private ProfileManager profileManager;
    private final MaterialAutoCompleteTextView securityInput;

    public ProfileHelper(MainActivity context, TextView ipInput, TextView portInput, TextView userInput, TextView passInput, MaterialAutoCompleteTextView securityInput, MaterialAutoCompleteTextView profileSpinner, ImageButton profileManageButton) {
        this.context = context;
        this.portInput = portInput;
        this.userInput = userInput;
        this.ipInput = ipInput;
        this.passInput = passInput;
        this.securityInput = securityInput;
        this.profileSpinner = profileSpinner;
        this.profileManageButton = profileManageButton;
    }

    public void setupProfileSpinner(boolean isServer) {
        setupProfileSpinner(isServer, null);
    }

    public void setupProfileSpinner(boolean isServer, FtpProfile toLoad) {
        if(profileManager == null) profileManager = new ProfileManager(context);
        List<FtpProfile> profiles = profileManager.getProfiles().stream()
                .filter(p -> p.isServerProfile() == isServer)
                .toList();

        String[] values = new String[profiles.size()];
        for (int i = 0, profilesSize = profiles.size(); i < profilesSize; i++) {
            FtpProfile profile = profiles.get(i);
            values[i] = profile.getName();
         }
        AppSettingsPrefsPort settings = appSettings();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.dropdownitem, values) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                if (convertView == null)
                    convertView = LayoutInflater.from(context).inflate(R.layout.dropdownitem, parent, false);
                TextView view = (TextView) convertView;
                // The dropdown item layout already resolves ?attr/colorOnSurface
                // from the applied Activity theme (including packs and accents).
                view.setText(values[position]);
                view.setOnClickListener(v -> {
                    profileSpinner.dismissDropDown();
                    settings.putInt(isServer ? "lastSelectedServerProfile" : "lastSelectedClientProfile", position);
                    FtpProfile profile = profiles.get(position);
                    if (profile != null) {
                        setupProfileSpinner(isServer, profile);
                        profileSpinner.dismissDropDown();
                    }
                });
                return convertView;
            }
        };

        if (!profiles.isEmpty()) {
            FtpProfile profile;
            if(toLoad == null) {
                int lastSelectedProfile = settings.getInt(isServer ? "lastSelectedServerProfile" : "lastSelectedClientProfile", 0);
                profileSpinner.setText(values[lastSelectedProfile]);
                profileSpinner.setAdapter(adapter);
                profile = profiles.get(lastSelectedProfile);
            } else {
                profileSpinner.setText(toLoad.getName());
                profileSpinner.setAdapter(adapter);
                profile = toLoad;
            }
            loadProfileIntoFields(profile);
        }

        profileManageButton.setOnClickListener(v -> showProfileManagementDialog(isServer));
    }

    private void loadProfileIntoFields(FtpProfile profile) {
        if(ipInput != null) ipInput.setText(profile.getIp());
        portInput.setText(String.valueOf(profile.getPort()));
        userInput.setText(profile.getUsername());
        passInput.setText(profile.getPassword());
        if(securityInput != null) {
            String[] opts = getSecurityOptions();
            int idx = profile.getSecurityType();
            if (idx >= 0 && idx < opts.length) {
                securityInput.setText(opts[idx], false);
            }
        }
    }

    private String[] getSecurityOptions() {
        return context.getResources().getStringArray(R.array.ftp_security_options);
    }

    private int getSecurityTypeFromText(String text) {
        String[] options = getSecurityOptions();
        for (int i = 0; i < options.length; i++) {
            if (options[i].equals(text)) {
                return i;
            }
        }
        return 0;
    }

    // Anchored at the MainActivity bottom bar.
    private void feedback(CharSequence message) {
        if (context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

    private void feedback(@StringRes int messageRes) {
        feedback(context.getString(messageRes));
    }

    private void showProfileManagementDialog(boolean isServer) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        builder.setTitle(context.rss.getString(R.string.manage_profiles));

        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_profile_management);
        RecyclerView recyclerView = view.findViewById(R.id.profile_list);
        recyclerView.setLayoutManager(new LinearLayoutManager(dialogContext));

        List<FtpProfile> profiles = profileManager.getProfiles().stream()
                .filter(p -> p.isServerProfile() == isServer)
                .toList();

        builder.setView(view).setPositiveButton(android.R.string.ok, null);
        AlertDialog ad = DialogUtil.showHorizontal(builder);
        ProfileAdapter adapter = new ProfileAdapter(profiles, profile -> {
            ad.dismiss();
            showEditProfileDialog(profiles.size() > 1, profile);
        }, () -> {
            ad.dismiss();
            showProfileDialog(true,null, isServer);
        }, (profile, anchor) -> {
            // Long-press pins/unpins the profile among the sidebar storage
            // entries, so a server is one tap away.
            if (!isServer) {
                SidebarPinsPort sp = sidebarPins();
                String pin = SidebarPinsPort.FTP_PREFIX + profile.getName();
                boolean pinnedNow = sp.isPinned(pin);
                PopupMenus.show(anchor, menu -> menu.add(context.rss.getString(pinnedNow
                                ? R.string.unpin_from_sidebar : R.string.pin_to_sidebar)), item -> {
                    if (pinnedNow) sp.remove(pin);
                    else sp.add(pin);
                    feedback(item.getTitle());
                    MainActivity main =
                            MainActivity.current();
                    if (main != null && !main.isFinishing()) main.refreshSidebar(main.getSidebarSectionOrder());
                    return true;
                });
            }
        });

        recyclerView.setAdapter(adapter);
    }

    private static SidebarPinsPort sidebarPins() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().sidebarPins();
    }

    private static AppSettingsPrefsPort appSettings() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().appSettingsPrefs();
    }

    private void showEditProfileDialog(boolean allowDelete, FtpProfile profile) {
        showProfileDialog(allowDelete, profile, profile.isServerProfile());
    }

    private void showProfileDialog(boolean allowDelete, FtpProfile profile, boolean isServer) {
        boolean isEdit = profile != null;
        String dialogTitle = context.rss.getString(isEdit ? R.string.edit_profile : R.string.add_profile);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_profile_edit);

        TextInputEditText nameInput = view.findViewById(R.id.profile_name);
        TextInputEditText ipInput = view.findViewById(R.id.profile_ip);
        if(isServer) ipInput.setVisibility(View.GONE);
        TextInputEditText portInput = view.findViewById(R.id.profile_port);
        TextInputEditText userInput = view.findViewById(R.id.profile_user);
        TextInputEditText passInput = view.findViewById(R.id.profile_pass);
        MaterialAutoCompleteTextView profileSecurity = view.findViewById(R.id.profile_security);
        String[] securityOptions = getSecurityOptions();
        profileSecurity.setSimpleItems(securityOptions);

        if (isEdit) {
            nameInput.setText(profile.getName());
            ipInput.setText(profile.getIp());
            portInput.setText(String.valueOf(profile.getPort()));
            userInput.setText(profile.getUsername());
            passInput.setText(profile.getPassword());
            int securityType = profile.getSecurityType();
            if (securityType < 0 || securityType >= securityOptions.length) securityType = 0;
            profileSecurity.setText(securityOptions[securityType], false);
        } else {
            nameInput.setText(context.rss.getString(R.string.add_profile));
            if(!isServer) ipInput.setText(this.ipInput.getText());
            portInput.setText(this.portInput.getText());
            userInput.setText(this.userInput.getText());
            passInput.setText(this.passInput.getText());
            if (this.securityInput != null) {
                profileSecurity.setText(this.securityInput.getText(), false);
            } else {
                profileSecurity.setText(securityOptions[0], false);
            }
        }

        builder.setTitle(dialogTitle)
                .setView(KeyboardUtil.boundedScroll(dialogContext, view))
                .setPositiveButton(context.rss.getString(R.string.save), (dialog, which) -> {
                    String name = nameInput.getText().toString().trim();
                    String ip = ipInput.getText().toString().trim();
                    int port = Integer.parseInt(portInput.getText().toString());
                    String user = userInput.getText().toString().trim();
                    String pass = passInput.getText().toString();
                    int securityType = getSecurityTypeFromText(profileSecurity.getText().toString());

                    FtpProfile newProfile = new FtpProfile(name, ip, port, user, pass, isServer, securityType);

                    if (isEdit) {
                        int i = profileManager.getProfiles().indexOf(profile);
                        profileManager.updateProfile(i, newProfile);
                    } else {
                        profileManager.addProfile(newProfile);
                    }

                    setupProfileSpinner(isServer, newProfile);
                })
                .setNegativeButton(android.R.string.cancel, null);

        if (isEdit) {
            builder.setNeutralButton(context.rss.getString(R.string.delete), allowDelete ? (dialog, which) ->  {
                int i = profileManager.getProfiles().indexOf(profile);
                profileManager.deleteProfile(i);
                AppSettingsPrefsPort settings = appSettings();
                String key = isServer ? "lastSelectedServerProfile" : "lastSelectedClientProfile";
                if(settings.getInt(key, 0) == i) {
                    settings.putInt(key, 0);
                }
                setupProfileSpinner(profile.isServerProfile());
            } : null);
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        KeyboardUtil.resizeForIme(dialog);
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setEnabled(allowDelete);
    }
}
