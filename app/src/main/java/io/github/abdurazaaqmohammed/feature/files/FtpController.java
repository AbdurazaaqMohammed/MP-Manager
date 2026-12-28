package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.SystemClock;
import android.text.ClipboardManager;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerConfig;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerService;
import io.github.abdurazaaqmohammed.feature.ftp.FtpProfile;
import io.github.abdurazaaqmohammed.feature.ftp.ProfileManager;
import com.lilincpp.github.libezftp.EZFtpClient;
import com.lilincpp.github.libezftp.EZFtpFile;
import com.lilincpp.github.libezftp.EZFtpServer;
import com.lilincpp.github.libezftp.user.EZFtpUser;
import com.lilincpp.github.libezftp.user.EZFtpUserPermission;
import com.lilincpp.github.libezftp.IEZFtpClient;
import com.lilincpp.github.libezftp.IEZFtpServer;
import com.lilincpp.github.libezftp.callback.OnEZFtpCallBack;
import com.lilincpp.github.libezftp.EZFtpServer.Builder;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.feature.ftp.FtpForegroundService;
import io.github.abdurazaaqmohammed.feature.ftp.FtpsCertificateUtil;
import io.github.abdurazaaqmohammed.feature.ftp.ProfileHelper;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteSpace;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * FTP server/client dialogs + pane loading extracted from MainActivity.
 */
public class FtpController {

    private final MainActivity activity;
    private IEZFtpClient ftpClient;
    private MaterialAutoCompleteTextView profileSpinner;
    private ImageButton profileManageButton;
    private final ConcurrentHashMap<String, RemoteSpace.Report> spaceReports = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<IEZFtpClient, FtpProfile> sessionProfiles = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<IEZFtpClient, Long> spaceCheckTimes = new ConcurrentHashMap<>();
    private final Set<IEZFtpClient> clients = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    public static IEZFtpServer ftpServer;

    public FtpController(MainActivity activity) {
        this.activity = activity;
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    public void showFtpServerDialog() {
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_ftp_server, null);
        FrameLayout container = view.findViewById(R.id.container);
        View header = LayoutInflater.from(activity).inflate(R.layout.dialog_ftp_server_header, container, false);
        container.addView(header, 0);

        WifiManager wifiManager = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        android.net.wifi.WifiInfo wifiInfo = wifiManager != null ? wifiManager.getConnectionInfo() : null;
        int ipAddress = wifiInfo != null ? wifiInfo.getIpAddress() : 0;
        String ipString = Formatter.formatIpAddress(ipAddress);
        TextView ipTv = view.findViewById(R.id.ip);
        ipTv.setText(activity.rss.getString(R.string.ip, ipString));
        ipTv.setOnLongClickListener(v -> {
            ((ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE)).setText(ipString);
            feedback(activity.rss.getString(R.string.copied));
            return false;
        });
        view.findViewById(R.id.copy).setOnClickListener(v -> {
            ((ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE)).setText(ipString);
            feedback(activity.rss.getString(R.string.copied));
        });
        view.findViewById(R.id.share).setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, ipString).setType("text/plain"));
            } catch (Exception e) {
                new ErrorUtil(activity).showError(e);
            }
        });
        EditText portInput = view.findViewById(R.id.portInput);
        EditText userInput = view.findViewById(R.id.userInput);
        EditText passInput = view.findViewById(R.id.passInput);
        MaterialAutoCompleteTextView securityInput = view.findViewById(R.id.securityInput);
        String[] securityOptions = activity.rss.getStringArray(R.array.ftp_security_options);
        securityInput.setSimpleItems(securityOptions);
        securityInput.setText(securityOptions[0], false);
        String sftpOption = activity.rss.getString(R.string.ftp_security_sftp);
        profileSpinner = header.findViewById(R.id.profile_spinner);
        profileManageButton = header.findViewById(R.id.manage_profiles);
        new ProfileHelper(activity, null, portInput, userInput, passInput, securityInput, profileSpinner, profileManageButton).setupProfileSpinner(true);

        // When the embedded SFTP server is already running, present its live settings; a
        // saved profile may have prefilled the fields with FTP values just before this.
        if (SftpServerService.isActive()) {
            securityInput.setText(sftpOption, false);
            portInput.setText(String.valueOf(SftpServerService.getActivePort()));
            userInput.setText(SftpServerService.getActiveUsername());
            passInput.setText("");
        }

        View pl = header.findViewById(R.id.profile_layout);
        boolean serverNotStarted = ftpServer == null && !SftpServerService.isActive();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)) {
            feedback(activity.getString(R.string.ftp_notifications_hint));
            activity.permissionLauncher().launch(Manifest.permission.POST_NOTIFICATIONS);
        }

        // This is very important to have notification so user remember that the FTP server is running and can stop it easily and should be shown always not just if dialog or app closed
        Intent serviceIntent = new Intent(activity, FtpForegroundService.class);
        serviceIntent.putExtra("io.github.abdurazaaqmohammed.MPManager.ip", ipString);

        String start = activity.rss.getString(R.string.start);
        String stop = activity.rss.getString(R.string.stop);
        AlertDialog ad = activity.dialogUtil.getDialogBuilder()
                .setTitle(activity.rss.getString(R.string.ftp_server))
                .setView(view)
                .setOnDismissListener(null)
                .setPositiveButton(serverNotStarted ? start : stop, null)
                .show();
        KeyboardUtil.resizeForIme(ad);
        applyChrome(ad);

        TextView toggleButton = ad.getButton(DialogInterface.BUTTON_POSITIVE);

        // The button and editable fields always reflect the selected security type, so a
        // running FTP server does not lock the SFTP form and vice versa. Polling also
        // reconciles external state changes, such as stopping the server from its
        // notification while the dialog is open.
        Runnable refresh = () -> {
            boolean sftpSelected = sftpOption.contentEquals(securityInput.getText());
            boolean running = sftpSelected ? SftpServerService.isActive() : ftpServer != null;
            toggleButton.setText(running ? stop : start);
            portInput.setEnabled(!running);
            userInput.setEnabled(!running);
            passInput.setEnabled(!running);
            pl.setEnabled(!running);
        };
        securityInput.setOnItemClickListener((parent, itemView, position, id) -> refresh.run());
        Handler refreshHandler = AppExecutors.mainHandler();
        Runnable refreshPoll = new Runnable() {
            @Override public void run() {
                refresh.run();
                refreshHandler.postDelayed(this, 1200);
            }
        };
        refreshHandler.postDelayed(refreshPoll, 1200);
        ad.setOnDismissListener(dialog -> refreshHandler.removeCallbacks(refreshPoll));
        refresh.run();

        toggleButton.setOnClickListener(v -> {
            TextView tv = (TextView) v;
            if (sftpOption.contentEquals(securityInput.getText())) {
                if (stop.equals(tv.getText().toString())) {
                    activity.stopService(new Intent(activity, SftpServerService.class));
                    feedback(activity.rss.getString(R.string.sftp_server_stopped_toast));
                } else {
                    startSftpFromDialog(portInput, userInput, passInput, tv);
                }
                return;
            }
            boolean wasStarted = stop.equals(tv.getText().toString());
            tv.setText(wasStarted ? start : stop);
            portInput.setEnabled(wasStarted);
            userInput.setEnabled(wasStarted);
            passInput.setEnabled(wasStarted);
            pl.setEnabled(wasStarted);
            if (wasStarted) {
                if (ftpServer != null) ftpServer.stop();
                ftpServer = null;
                activity.stopService(serviceIntent);
                feedback(activity.rss.getString(R.string.ftp_server_stopped));
            } else {
                String user = userInput.getText().toString();
                String pass = passInput.getText().toString();
                int securityType = getSecurityTypeIndex(securityInput.getText().toString());

                try {
                    int port = Integer.parseInt(portInput.getText().toString().trim());
                    Builder builder = new EZFtpServer.Builder()
                            .setListenPort(port)
                            .addUser(new EZFtpUser(user, pass, Environment.getExternalStorageDirectory().getPath(), EZFtpUserPermission.WRITE));
                    if (securityType > 0) {
                        boolean implicit = securityType == 2;
                        File keystoreFile = FtpsCertificateUtil.ensureKeystore(new File(activity.getCacheDir(), "ftps-keystore.jks"));
                        builder.setFtps(keystoreFile, FtpsCertificateUtil.getPasswordString(), implicit);
                    }
                    ftpServer = builder.create();
                    ftpServer.start();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        activity.startForegroundService(serviceIntent);
                    } else {
                        activity.startService(serviceIntent);
                    }
                    feedback(activity.rss.getString(R.string.ftp_server_started, port));
                } catch (Exception e) {
                    activity.stopService(serviceIntent);
                    portInput.setEnabled(true);
                    userInput.setEnabled(true);
                    passInput.setEnabled(true);
                    pl.setEnabled(true);
                    if (ftpServer != null) ftpServer.stop();
                    tv.setText(activity.rss.getString(R.string.start));
                    e.printStackTrace();
                    Snackbar sb = Snackbar.make(activity.findViewById(R.id.bottomBar), activity.rss.getString(R.string.failed_to_start_ftp_server, e.getMessage()), Snackbar.LENGTH_LONG);
                    sb.setAction(R.string.error, v1 -> new ErrorUtil(activity).showError(e));
                    sb.show();
                }
                BroadcastReceiver ftpStopReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        if (ad.isShowing()) {
                            tv.setText(activity.rss.getString(R.string.start));
                            portInput.setEnabled(true);
                            userInput.setEnabled(true);
                            passInput.setEnabled(true);
                            header.setEnabled(true);
                        }
                        activity.unregisterReceiver(this);
                    }
                };
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    activity.registerReceiver(ftpStopReceiver, new IntentFilter("io.github.abdurazaaqmohammed.FTP_STOPPED"), Context.RECEIVER_NOT_EXPORTED);
                } else activity.registerReceiver(ftpStopReceiver, new IntentFilter("io.github.abdurazaaqmohammed.FTP_STOPPED"));
            }
        });
    }

    /** Starts the embedded SFTP server from the FTP server dialog form. */
    private void startSftpFromDialog(EditText portInput, EditText userInput, EditText passInput, TextView toggleButton) {
        int port;
        try {
            port = Integer.parseInt(portInput.getText().toString().trim());
        } catch (NumberFormatException e) {
            port = -1;
        }
        if (port < 1024 || port > 65535) {
            portInput.setError(activity.rss.getString(R.string.sftp_server_port_invalid));
            portInput.requestFocus();
            return;
        }
        String username = userInput.getText().toString().trim();
        if (!SftpServerConfig.isValidUsername(username)) {
            userInput.setError(activity.rss.getString(R.string.sftp_server_username_invalid));
            userInput.requestFocus();
            return;
        }
        String password = passInput.getText().toString();
        if (!SftpServerConfig.isValidPassword(password)) {
            passInput.setError(activity.rss.getString(R.string.sftp_server_password_invalid));
            passInput.requestFocus();
            return;
        }
        // The FTP server in this dialog shares device storage, so SFTP exposes the same root.
        File root = Environment.getExternalStorageDirectory();
        if (!SftpServerConfig.isValidRoot(root)) {
            feedback(activity.rss.getString(R.string.sftp_server_root_invalid));
            return;
        }
        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(activity,
                Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            activity.permissionLauncher().launch(Manifest.permission.ACCESS_LOCAL_NETWORK);
        }
        final SftpServerConfig config;
        try {
            config = new SftpServerConfig(port, username, password, root);
        } catch (IllegalArgumentException e) {
            feedback(Exceptions.briefMessage(e));
            return;
        }
        if (SftpServerService.needsSharedRootConfirmation(activity, config.root)) {
            applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.sftp_server_share_all_title)
                    .setMessage(R.string.sftp_server_share_all_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.sftp_server_continue, (dialog, which) -> {
                        SftpServerService.markSharedRootConfirmed(activity, config.root);
                        startSftp(config, toggleButton);
                    })));
            return;
        }
        startSftp(config, toggleButton);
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

    private void startSftp(SftpServerConfig config, TextView toggleButton) {
        ContextCompat.startForegroundService(activity, SftpServerService.startIntent(activity, config));
        // Startup is asynchronous: the button and fields reconcile through refreshPoll
        // once the service reports active, and failures flip back to Start.
        toggleButton.setText(activity.rss.getString(R.string.stop));
        feedback(activity.rss.getString(R.string.sftp_server_status_starting));
    }

    public void showFtpClientDialog() {
        activity.getNetwork().showConnectionDialog("ftp");
    }

    public List<FtpProfile> clientProfiles() {
        List<FtpProfile> clients = new ArrayList<>();
        for (FtpProfile profile : new ProfileManager(activity).getProfiles())
            if (!profile.isServerProfile()) clients.add(profile);
        return clients;
    }

    public void saveClientProfile(FtpProfile profile, String previousName, boolean pin) {
        ProfileManager store = new ProfileManager(activity);
        List<FtpProfile> profiles = store.getProfiles();
        int index = -1;
        for (int i = 0; i < profiles.size(); i++) {
            FtpProfile p = profiles.get(i);
            if (!p.isServerProfile() && (p.getName().equals(previousName) || p.getName().equals(profile.getName()))) {
                index = i;
                if (p.getName().equals(previousName)) break;
            }
        }
        if (index >= 0) store.updateProfile(index, profile);
        else store.addProfile(profile);
        String id = SidebarPinsPort.FTP_PREFIX + profile.getName();
        spaceReports.remove(profile.getName());
        if (previousName != null) spaceReports.remove(previousName);
        if (pin) sidebarPins().add(id);
        else sidebarPins().remove(id);
        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
    }

    private static SidebarPinsPort sidebarPins() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().sidebarPins();
    }

    /** Evicts cached free-space reports when profile details change through the port. */
    public void evictSpaceReports(String name, String previousName) {
        if (name != null) spaceReports.remove(name);
        if (previousName != null) spaceReports.remove(previousName);
    }

    public void deleteClientProfile(String name) {
        ProfileManager store = new ProfileManager(activity);
        List<FtpProfile> profiles = store.getProfiles();
        for (int i = 0; i < profiles.size(); i++) {
            FtpProfile p = profiles.get(i);
            if (!p.isServerProfile() && p.getName().equals(name)) { store.deleteProfile(i); break; }
        }
        spaceReports.remove(name);
        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
    }

    private static String storageIdentity(FtpProfile profile) {
        return profile.getSecurityType() + "\u0000" + profile.getIp() + "\u0000" + profile.getPort() + "\u0000" + profile.getUsername();
    }
    public RemoteSpace spaceForProfile(FtpProfile profile) {
        RemoteSpace.Report report = spaceReports.get(profile.getName());
        return report != null && report.identity().equals(storageIdentity(profile)) ? report.space() : null;
    }
    public boolean hasCheckedSpace(FtpProfile profile) {
        RemoteSpace.Report report = spaceReports.get(profile.getName());
        return report != null && report.identity().equals(storageIdentity(profile));
    }

    public void connect(FtpProfile profile, boolean pane1) {
        String address;
        try { address = new URI("ftp", null, profile.getIp(), profile.getPort(), "/", null, null).toString(); }
        catch (Exception e) { new ErrorUtil(activity).showError(e); return; }
        activity.getNetwork().withPermissionForAddress(address, () -> connectReady(profile, pane1));
    }

    /**
     * Connects a saved client profile by name and opens its root in the
     * current pane - the sidebar pin entry point.
     */
    public void connectProfile(String name, boolean pane1) {
        FtpProfile profile = null;
        try {
            for (FtpProfile p : new ProfileManager(activity).getProfiles()) {
                if (!p.isServerProfile() && name.equals(p.getName())) {
                    profile = p;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        if (profile == null) {
            feedback(activity.rss.getString(R.string.ftp_connect_failed, name));
            return;
        }
        connect(profile, pane1);
    }

    private void connectReady(FtpProfile profile, boolean pane1) {
        feedback(activity.rss.getString(R.string.connecting_to, profile.getName()));
        if (closed) return;
        IEZFtpClient client = new EZFtpClient();
        ftpClient = client;
        clients.add(client);
        sessionProfiles.put(client, profile);
        client.connect(profile.getIp(), profile.getPort(), profile.getUsername(),
                profile.getPassword(), profile.getSecurityType(), new OnEZFtpCallBack<>() {
                    @Override
                    public void onSuccess(Void response) {
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            if (closed || activity.isDestroyed()) { client.release(); return; }
                            feedback(activity.rss.getString(R.string.connected_to_ftp));
                            String scheme = profile.getSecurityType() == 0 ? "ftp" : "ftps";
                            String address;
                            try { address = new URI(scheme, null, profile.getIp(), profile.getPort(), null, null, null).toString(); }
                            catch (Exception e) { address = scheme + "://" + profile.getIp(); }
                            fetchFtpDirAndLoad(client, File.separator, address, pane1, true);
                            refreshSpace(client);
                        });
                    }

                    @Override
                    public void onFail(int code, String msg) {
                        client.release();
                        clients.remove(client);
                        sessionProfiles.remove(client);
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            if (!closed && !activity.isDestroyed()) feedback(activity.rss.getString(R.string.ftp_connect_failed, msg));
                        });
                    }
                });
    }

    private void refreshSpace(IEZFtpClient client) {
        FtpProfile profile = sessionProfiles.get(client);
        if (closed || profile == null) return;
        long now = SystemClock.elapsedRealtime();
        Long previous = spaceCheckTimes.putIfAbsent(client, now);
        if (previous != null && (now - previous < 60_000 || !spaceCheckTimes.replace(client, previous, now))) return;
        String identity = storageIdentity(profile);
        client.getAvailableSpace(new OnEZFtpCallBack<>() {
            @Override public void onSuccess(Long free) {
                if (closed) return;
                spaceReports.put(profile.getName(), new RemoteSpace.Report(identity,
                        free != null && free >= 0 ? RemoteSpace.available(free) : null));
                if (!activity.isDestroyed()) activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
            }
            @Override public void onFail(int code, String message) { /* Optional server extension. */ }
        });
    }

    private int getSecurityTypeIndex(String text) {
        String[] options = activity.rss.getStringArray(R.array.ftp_security_options);
        for (int i = 0; i < options.length; i++) {
            if (options[i].equals(text)) {
                return i;
            }
        }
        return 0;
    }

    public void fetchFtpDirAndLoad(String path, boolean pane1) {
        File folder = activity.paneFolder(pane1);
        FTPFileWrapper ftp = folder instanceof FTPFileWrapper ? (FTPFileWrapper) folder : null;
        activity.guardPaneArchiveExit(pane1, null, () ->
                fetchFtpDirAndLoad(ftp != null && ftp.client != null ? ftp.client : ftpClient,
                        path, ftp != null ? ftp.connectionAddress() : "ftp://", pane1, false));
    }

    private void fetchFtpDirAndLoad(IEZFtpClient client, String path, String address, boolean pane1, boolean history) {
        if (closed || client == null || !client.isConnected()) return;
        long generation = activity.beginNetworkPaneLoad(pane1);
        client.getDirectoryFileList(path, new OnEZFtpCallBack<>() {
            @Override public void onSuccess(List<EZFtpFile> response) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (closed || !activity.isNetworkPaneLoadCurrent(pane1, generation)) return;
                    List<FTPFileWrapper> children = new ArrayList<>();
                    if (response != null) for (EZFtpFile f : response) {
                        if (f.getName().equals(".") || f.getName().equals("..")) continue;
                        FTPFileWrapper file = new FTPFileWrapper(path, f, client, address);
                        if (activity.isNotHidden(file)) children.add(file);
                    }
                    FTPFileWrapper[] files = children.toArray(new FTPFileWrapper[0]);
                    FTPFileWrapper folder = FTPFileWrapper.folder(path, client, address);
                    activity.sortFiles(files, folder.displayPath());
                    activity.bindFtpFolder(folder, files, pane1, history);
                    refreshSpace(client);
                });
            }
            @Override public void onFail(int code, String message) {
                if (!closed && activity.isNetworkPaneLoadCurrent(pane1, generation))
                    feedback(activity.getString(R.string.ftp_connect_failed, message));
            }
        });
    }

    /** Go to the parent of the current FTP directory (back-press / up flows). */
    public void ftpParent(boolean pane1) {
        File current = activity.paneFolder(pane1);
        if (!(current instanceof FTPFileWrapper folder)) return;
        File parent = folder.getParentFile();
        if (parent instanceof FTPFileWrapper ftp) loadFtpFolderInPane(ftp, pane1);
        else activity.loadFolderInPane(Environment.getExternalStorageDirectory(), pane1, true);
    }

    public void loadFtpFolderInPane(FTPFileWrapper folder, boolean pane1) {
        loadFtpFolderInPane(folder, pane1, true);
    }

    public void loadFtpFolderInPane(FTPFileWrapper folder, boolean pane1, boolean history) {
        if (folder.getName().equals("..")) {
            ftpParent(pane1);
        } else if (folder.isDirectory()) {
            activity.guardPaneArchiveExit(pane1, null, () ->
                    fetchFtpDirAndLoad(folder.client != null ? folder.client : ftpClient,
                            folder.remotePath(), folder.connectionAddress(), pane1, history));
        } else {
            feedback(activity.getString(R.string.ftp_download_coming_soon));
        }
    }

    public void close() {
        closed = true;
        for (IEZFtpClient client : clients) client.release();
        clients.clear();
        sessionProfiles.clear();
        spaceCheckTimes.clear();
    }
}
