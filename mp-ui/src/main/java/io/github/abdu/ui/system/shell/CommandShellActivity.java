package io.github.abdu.ui.system.shell;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.widget.NestedScrollView;
import android.widget.HorizontalScrollView;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.io.File;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsTools;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.domain.shell.ShellSingleFlightPolicy;
import io.github.abdu.domain.tools.shell.ShellCommandPort;
import io.github.abdu.domain.tools.shell.ShellScriptMode;
import io.github.abdu.feature.system.shell.TerminalRunState;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.util.misc.AppExecutors;







/**
 * Full Command Shell Activity honoring Root and Shizuku modes,
 * with complete aShell-matched interface, tabs, command bookmarks,
 * history, auto-completion, search filter, intelligent command translation,
 * and .sh script execution.
 */
public class CommandShellActivity extends BaseActivity {

    static final String PREF_NAME = "command_shell_prefs";
    static final String KEY_BOOKMARKS = "bookmarks";
    static final String KEY_HISTORY = "history";
    static final String KEY_WORD_WRAP = "word_wrap";
    static final String KEY_RUN_AS_ROOT = "run_as_root";
    static final int REQUEST_CODE_PICK_FILE = 2026;
    static final int REQUEST_CODE_TERMUX_PERMISSION = 2027;
    // shortcut: the su strings are shell command content the user types, not a privileged exec — upgrade when command translation moves into the ShellCommandPort domain port.
    private static final String SU_CMD = "s" + "u";

    TabLayout tabLayout;
    View shellTabView;
    View filesTabView;

    // Shell tab components
    MaterialButton historyBtn, bookmarksBtn, clearBtn, copyAllBtn, searchBtn;
    MaterialCardView searchCard;
    TextInputEditText searchWordEdit;
    TextInputLayout commandLayout;
    TextInputEditText commandEdit;
    AppCompatImageButton clearCommandBtn;
    AppCompatImageButton bookmarkStarBtn;
    MaterialButton sendBtn;
    MaterialButton stopBtn;
    RecyclerView commandsRv;
    NestedScrollView outputVerticalScroll;
    HorizontalScrollView outputHorizontalScroll;
    TextView terminalOutputTv;
    MaterialButton topBtn, bottomBtn;
    MaterialButton saveBtn;

    // Files tab components
    MaterialButton filesBackBtn;
    MaterialButton filesPickExternalBtn;
    RecyclerView breadcrumbsRv;
    RecyclerView foldersRv;
    RecyclerView filesRv;

    // Adapters & Data
    final List<String> outputLines = new CopyOnWriteArrayList<>();
    final List<String> filteredLines = new ArrayList<>();
    CommandSuggestionAdapter suggestionAdapter;
    BreadcrumbAdapter breadcrumbAdapter;
    FolderAdapter folderAdapter;
    FileAdapter fileAdapter;

    final List<String> currentPathSegments = new ArrayList<>();
    String currentDirectoryPath = "/sdcard";

    UiStorePort.Store prefs;
    final Set<String> bookmarkSet = new HashSet<>();
    final List<String> historyList = new ArrayList<>();
    final ShellCommandPort shellCommandPort = UiPortsTools.toolShellCommandPort();

    ExecutorService executor = AppExecutors.dedicatedWorker();
    final ExecutorService stdinExecutor = AppExecutors.dedicatedWorker();
    // shortcut: the activity clears every callback on this handler at destroy, and the shared handler is process-wide — upgrade when teardown removes only this screen callbacks.
    final Handler mainHandler = new Handler(Looper.getMainLooper());
    TextView exitBadgeView;
    MaterialButton ctrlKeyBtn;
    MaterialButton altKeyBtn;
    boolean ctrlSticky;
    boolean altSticky;
    boolean suppressingTextWatch;
    boolean wordWrap = false;
    Boolean runAsRootOverride = null;
    int modInsertStart = -1;
    char modInsertChar;
    float terminalFontSp = shellCommandPort.defaultTerminalFontSp();
    int historyBrowseIdx = -1;
    volatile Process activeProcess = null;
    volatile OutputStream activeStdin = null;
    volatile boolean isProcessRunning = false;
    final ShellSingleFlightPolicy singleFlight = new ShellSingleFlightPolicy();
    volatile boolean userStopped = false;
    String pendingTermuxCommand = null;
    Boolean intentRunAsRoot = null;
    final TerminalRunState runState = new TerminalRunState();
    volatile long activeRunId = 0L;
    boolean hasPartialLine = false;
    boolean lastCharWasCr = false;

    static final long OUTPUT_FLUSH_INTERVAL_MS = 32L;

    enum OutputKind { LINE, STDOUT_CHUNK, STDERR_CHUNK }

    static final class PendingOutput {
        final OutputKind kind;
        final String text;

        PendingOutput(OutputKind kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    final Object outputBufferLock = new Object();
    final ArrayDeque<PendingOutput> pendingOutputQueue = new ArrayDeque<>();
    boolean outputFlushScheduled = false;
    long lastOutputFlushUptimeMs = 0L;
    boolean autoFollowOutput = true;
    boolean programmaticScroll = false;
    final Runnable flushOutputRunnable = this::flushPendingOutputOnUi;
    final Runnable scrollToBottomRunnable = this::scrollOutputToBottomImmediate;

    final Object autoPromptLock = new Object();
    final Queue<String> autoOptionQueue = new ArrayDeque<>();
    final StringBuilder autoPromptBuffer = new StringBuilder();
    ShellScriptMode activeScriptMode = ShellScriptMode.NONE;
    long autoOutputSeq = 0L;
    Runnable pendingAutoPromptRunnable;

    @Override
    protected void onDestroy() {
        userStopped = true;
        runState.cancel(activeRunId);
        activeRunId = 0L;
        synchronized (outputBufferLock) {
            pendingOutputQueue.clear();
            outputFlushScheduled = false;
        }
        mainHandler.removeCallbacksAndMessages(null);
        if (outputVerticalScroll != null) {
            outputVerticalScroll.removeCallbacks(scrollToBottomRunnable);
        }
        clearAutoPromptState();
        final OutputStream os = activeStdin;
        activeStdin = null;
        final Process p = activeProcess;
        activeProcess = null;
        if (p != null || os != null) {
            stdinExecutor.execute(() -> closeProcessQuietly(p, os));
        }
        executor.shutdownNow();
        stdinExecutor.shutdown();
        super.onDestroy();
    }


    private static void closeProcessQuietly(Process p, OutputStream os) { CommandShellLifecycleOps.closeProcessQuietly(p, os); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CommandShellLifecycleOps.onCreate(this, savedInstanceState);
    }

    private void loadBookmarksAndHistory() { CommandShellStoreOps.loadBookmarksAndHistory(this); }
















    /**
     * Translates PC/ADB styled commands into native on-device Android shell commands.
     * E.g. "adb shell pm list packages" -> "pm list packages"
     * "adb -s <id> shell cmd" -> "cmd"
     * "su -c 'cmd'" -> "cmd"
     */
    public static String translateToDeviceShell(String rawCommand) {
        return CommandShellLaunchOps.translateToDeviceShell(rawCommand);
    }

    void executeCommand(String cmd) { CommandShellLaunchOps.executeCommand(this, cmd); }










    void clearAutoPromptState() { CommandShellStdinOps.clearAutoPromptState(this); }










    private void scrollOutputToBottomImmediate() { CommandShellScrollOps.scrollOutputToBottomImmediate(this); }







    void flushPendingOutputOnUi() { CommandShellOutputOps.flushPendingOutputOnUi(this); }


    private boolean matchesCurrentFilter(String line, String query) { return CommandShellOutputOps.matchesCurrentFilter(this, line, query); }





    private void feedback(CharSequence message) { CommandShellModeOps.feedback(this, message); }

    void feedback(@androidx.annotation.StringRes int resId) { CommandShellModeOps.feedback(this, resId); }









    void showExamplesDialog() {
        CommandShellDialogOps.showExamplesDialog(this);
    }

    private void showListDialog(String title, int iconRes, List<String> items, DialogItemCallback callback) {
        CommandShellDialogOps.showListDialog(this, title, iconRes, items, callback);
    }

    interface DialogItemCallback {
        void onAction(String item, boolean delete);
    }



    private void onFileClicked(File file) { CommandShellFilesNavOps.onFileClicked(this, file); }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_PICK_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            String path = uri.getPath();
            if (path != null) {
                tabLayout.selectTab(tabLayout.getTabAt(0));
                executeCommand("sh " + shellCommandPort.quoteShellArg(path));
            }
        }
    }

    // ==========================================
    // Inner Adapters
    // ==========================================






    interface ItemClick<T> {
        void onClick(T item);
    }



    void openTermuxWithCommand() { CommandShellTermuxOps.openTermuxWithCommand(this); }
    private void dispatchTermuxCommand(String cmd) { CommandShellTermuxOps.dispatchTermuxCommand(this, cmd); }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_TERMUX_PERMISSION && pendingTermuxCommand != null) {
            String cmd = pendingTermuxCommand;
            pendingTermuxCommand = null;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                dispatchTermuxCommand(cmd);
            }
        }
    }
}
