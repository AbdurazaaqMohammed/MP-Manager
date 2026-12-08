package io.github.abdurazaaqmohammed.feature.system.shell;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.CountDownTimer;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Syscall Script Sandboxing & Sentinel Guard for shell script execution.
 *
 * <h3>Android Security Model &amp; Sandboxing Notes</h3>
 * <ul>
 *   <li>Unprivileged Android apps already run inside Zygote's {@code seccomp-bpf} + {@code PR_SET_NO_NEW_PRIVS}
 *       sandbox and SELinux {@code untrusted_app} domain, which forbids attaching {@code ptrace} to
 *       cross-UID/root ({@code su}) processes.</li>
 *   <li>Accordingly, this sentinel combines:
 *     <ol>
 *       <li>Runtime {@code /proc/self/status} Seccomp/NoNewPrivs inspection;</li>
 *       <li>Static &amp; trace-line auditing of dangerous syscalls/wrappers ({@code mount},
 *           {@code umount2}, {@code init_module}, {@code finit_module}, {@code kexec_load},
 *           {@code reboot}, {@code ptrace}, {@code bpf}, {@code setenforce}, raw {@code /dev/block/*}
 *           writes, and {@code /proc/sysrq-trigger});</li>
 *       <li>Hardened sandbox environment prelude ({@code ulimit -c 0; umask 077}) for non-privileged runs;</li>
 *       <li>Integration with Dead Man settings ({@code dead_man_protection_enabled} /
 *           {@code dead_man_script_audit_enabled}) and a 5-second confirmation gate.</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public final class SyscallSentinel {

    public static final String PREF_DEAD_MAN_ENABLED = "dead_man_protection_enabled";
    public static final String PREF_SCRIPT_AUDIT_ENABLED = "dead_man_script_audit_enabled";
    public static final int COUNTDOWN_SECONDS = 5;

    public enum Severity {
        SAFE,
        HIGH,
        CRITICAL
    }

    public static final class SyscallFinding {
        @NonNull public final String syscall;
        @NonNull public final Severity severity;
        @NonNull public final String reason;

        public SyscallFinding(@NonNull String syscall, @NonNull Severity severity, @NonNull String reason) {
            this.syscall = syscall;
            this.severity = severity;
            this.reason = reason;
        }
    }

    public static final class SentinelReport {
        @NonNull public final Severity maxSeverity;
        @NonNull public final List<SyscallFinding> findings;

        public SentinelReport(@NonNull Severity maxSeverity, @NonNull List<SyscallFinding> findings) {
            this.maxSeverity = maxSeverity;
            this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
        }

        public boolean requiresConfirmation() {
            return maxSeverity != Severity.SAFE && !findings.isEmpty();
        }
    }

    public static final class SandboxStatus {
        public final int seccompMode;
        public final boolean noNewPrivs;

        public SandboxStatus(int seccompMode, boolean noNewPrivs) {
            this.seccompMode = seccompMode;
            this.noNewPrivs = noNewPrivs;
        }

        public boolean isSeccompFilterActive() {
            return seccompMode == 2;
        }
    }

    private static final Map<Pattern, SyscallFinding> RULES = new LinkedHashMap<>();

    static {
        RULES.put(Pattern.compile("\\b(insmod|modprobe|init_module|finit_module|rmmod|delete_module)\\b"),
                new SyscallFinding("init_module/delete_module", Severity.CRITICAL,
                        "Loads or unloads kernel modules."));
        RULES.put(Pattern.compile("\\b(kexec_load|kexec_file_load|kexec)\\b"),
                new SyscallFinding("kexec_load", Severity.CRITICAL,
                        "Attempts to replace the running kernel image."));
        RULES.put(Pattern.compile("\\b(reboot|poweroff|halt)\\b|\\bLINU[X_]?REBOOT\\b"),
                new SyscallFinding("reboot", Severity.CRITICAL,
                        "Triggers an immediate system reboot or poweroff."));
        RULES.put(Pattern.compile("\\b(ptrace|process_vm_writev|process_vm_readv)\\b"),
                new SyscallFinding("ptrace", Severity.HIGH,
                        "Inspects or injects into another process's memory."));
        RULES.put(Pattern.compile("\\bbpf\\s*\\(|\\bbpftool\\b"),
                new SyscallFinding("bpf", Severity.HIGH,
                        "Manipulates kernel eBPF programs or maps."));
        RULES.put(Pattern.compile("\\b(mount|umount|umount2)\\b.*(/system|/vendor|/product|/odm|/apex|/dev/block|/)\\b"),
                new SyscallFinding("mount/umount2", Severity.CRITICAL,
                        "Mounts or remounts protected system or block partitions."));
        RULES.put(Pattern.compile("/proc/sysrq-trigger"),
                new SyscallFinding("openat(/proc/sysrq-trigger)", Severity.CRITICAL,
                        "Writes directly to kernel SysRq emergency trigger."));
        RULES.put(Pattern.compile("/sys/fs/selinux/enforce|\\bsetenforce\\s+0\\b"),
                new SyscallFinding("selinux_enforce", Severity.CRITICAL,
                        "Attempts to disable SELinux enforcing mode."));
        RULES.put(Pattern.compile("\\b(dd|mkfs\\.[a-z0-9]+|wipefs|blkdiscard|flash_image)\\b.*(/dev/block/|/dev/mmcblk)"),
                new SyscallFinding("raw_block_write", Severity.CRITICAL,
                        "Performs raw block-device I/O or formatting."));
        RULES.put(Pattern.compile("\\b(swapon|swapoff|pivot_root|chroot)\\b"),
                new SyscallFinding("pivot_root/chroot", Severity.HIGH,
                        "Alters root filesystem namespace or swap state."));
    }

    private SyscallSentinel() {
    }

    @NonNull
    public static SentinelReport inspectScript(@Nullable String script) {
        if (script == null || script.trim().isEmpty()) {
            return new SentinelReport(Severity.SAFE, Collections.emptyList());
        }
        List<SyscallFinding> findings = new ArrayList<>();
        Severity max = Severity.SAFE;
        String[] lines = script.replace("\r\n", "\n").split("\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            for (Map.Entry<Pattern, SyscallFinding> entry : RULES.entrySet()) {
                Matcher m = entry.getKey().matcher(line);
                if (m.find()) {
                    SyscallFinding f = entry.getValue();
                    if (!containsSyscall(findings, f.syscall)) {
                        findings.add(f);
                    }
                    if (f.severity == Severity.CRITICAL) {
                        max = Severity.CRITICAL;
                    } else if (f.severity == Severity.HIGH && max == Severity.SAFE) {
                        max = Severity.HIGH;
                    }
                }
            }
        }
        return new SentinelReport(max, findings);
    }

    private static boolean containsSyscall(@NonNull List<SyscallFinding> list, @NonNull String syscall) {
        for (SyscallFinding f : list) {
            if (f.syscall.equals(syscall)) return true;
        }
        return false;
    }

    @NonNull
    public static SandboxStatus parseProcSelfStatus(@Nullable String procStatus) {
        if (procStatus == null || procStatus.isEmpty()) {
            return new SandboxStatus(-1, false);
        }
        int seccomp = -1;
        boolean noNewPrivs = false;
        for (String line : procStatus.split("\n")) {
            if (line.startsWith("Seccomp:")) {
                try {
                    seccomp = Integer.parseInt(line.substring(8).trim());
                } catch (NumberFormatException ignored) {
                }
            } else if (line.startsWith("NoNewPrivs:")) {
                noNewPrivs = "1".equals(line.substring(11).trim());
            }
        }
        return new SandboxStatus(seccomp, noNewPrivs);
    }

    @NonNull
    public static SandboxStatus readSelfSandboxStatus() {
        File status = new File("/proc/self/status");
        if (!status.isFile() || !status.canRead()) {
            return new SandboxStatus(-1, false);
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(status))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Exception ignored) {
        }
        return parseProcSelfStatus(sb.toString());
    }

    /**
     * Wraps a non-root shell command with safe POSIX sandbox defaults ({@code ulimit -c 0},
     * {@code umask 077}) so core dumps and world-writable files are prevented.
     */
    @NonNull
    public static String wrapSandboxedCommand(@NonNull String command) {
        String trimmed = command.trim();
        if (trimmed.isEmpty()) return "";
        return "ulimit -c 0 2>/dev/null; umask 077; " + trimmed;
    }

    public static boolean isEnabled(@NonNull Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean(PREF_DEAD_MAN_ENABLED, true)
                && prefs.getBoolean(PREF_SCRIPT_AUDIT_ENABLED, true);
    }

    public static void guardExecution(@Nullable Activity activity,
                                      @Nullable String commandOrScript,
                                      @NonNull Runnable onProceed) {
        if (activity == null || !AppExecutors.isActivityAlive(activity)) {
            return;
        }
        if (!isEnabled(activity)) {
            AppExecutors.runOnUiIfAlive(activity, onProceed);
            return;
        }
        SentinelReport report = inspectScript(commandOrScript);
        if (!report.requiresConfirmation()) {
            AppExecutors.runOnUiIfAlive(activity, onProceed);
            return;
        }
        AppExecutors.runOnUiIfAlive(activity, () -> showSentinelDialog(activity, report, onProceed));
    }

    private static void showSentinelDialog(@NonNull Activity activity,
                                           @NonNull SentinelReport report,
                                           @NonNull Runnable onProceed) {
        if (!AppExecutors.isActivityAlive(activity)) return;
        SandboxStatus status = readSelfSandboxStatus();
        StringBuilder msg = new StringBuilder();
        msg.append(activity.getString(R.string.syscall_sentinel_intro)).append("\n\n");
        for (SyscallFinding f : report.findings) {
            msg.append("• [").append(f.severity.name()).append("] ")
                    .append(f.syscall).append(": ").append(f.reason).append('\n');
        }
        msg.append('\n').append(String.format(Locale.US,
                "Sandbox: Seccomp=%d, NoNewPrivs=%s",
                status.seccompMode, status.noNewPrivs));

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(report.maxSeverity == Severity.CRITICAL
                        ? R.string.syscall_sentinel_title_critical
                        : R.string.syscall_sentinel_title)
                .setMessage(msg.toString())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(activity.getString(R.string.syscall_sentinel_wait, COUNTDOWN_SECONDS),
                        (d, w) -> onProceed.run())
                .create();

        dialog.setOnShowListener(d -> {
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos == null) return;
            pos.setEnabled(false);
            pos.setAlpha(0.55f);
            CountDownTimer timer = new CountDownTimer(COUNTDOWN_SECONDS * 1000L, 1000L) {
                @Override
                public void onTick(long millisUntilFinished) {
                    if (!dialog.isShowing()) return;
                    int secs = Math.max(1, (int) Math.ceil(millisUntilFinished / 1000.0));
                    pos.setText(activity.getString(R.string.syscall_sentinel_wait, secs));
                }

                @Override
                public void onFinish() {
                    if (!dialog.isShowing()) return;
                    pos.setText(R.string.syscall_sentinel_allow);
                    pos.setAlpha(1.0f);
                    pos.setEnabled(true);
                }
            };
            dialog.setOnDismissListener(dlg -> timer.cancel());
            timer.start();
        });
        dialog.show();
    }
}
