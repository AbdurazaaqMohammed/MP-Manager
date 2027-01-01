package io.github.abdurazaaqmohammed.feature.tools.process;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Debug;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.tools.process.DumpsysComponent;
import io.github.abdurazaaqmohammed.domain.tools.process.MemSummary;
import io.github.abdurazaaqmohammed.domain.tools.process.PrivilegeMode;
import io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry;
import io.github.abdurazaaqmohammed.domain.tools.process.ProcessFilter;
import io.github.abdurazaaqmohammed.domain.tools.process.ProcessMetricsPort;
import io.github.abdurazaaqmohammed.domain.tools.process.ProcessSnapshot;
import io.github.abdurazaaqmohammed.domain.tools.process.RawProcess;
import io.github.abdurazaaqmohammed.feature.system.DumpsysActivityParser;
import io.github.abdurazaaqmohammed.feature.system.ProcessMetricsReader;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/** Process metrics, dumpsys parsing, and force-stop adapter over existing helpers. */
public final class ProcessMetricsPortImpl implements ProcessMetricsPort {

    private final Context appContext;

    public ProcessMetricsPortImpl(android.content.Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    private static MemSummary toDomainMem(ProcessMetricsReader.MemSummary m) {
        if (m == null) return new MemSummary(0L, 0L);
        return new MemSummary(m.totalKb, m.availableKb);
    }

    private static ProcessEntry toDomainEntry(ProcessMetricsReader.ProcessEntry e) {
        return new ProcessEntry(e.pid, e.uid, e.processName, e.packageName, e.displayName,
                e.pssKb, e.vmRssKb, e.javaHeapKb, e.systemProcess);
    }

    private static ProcessMetricsReader.ProcessEntry toReaderEntry(ProcessEntry e) {
        return new ProcessMetricsReader.ProcessEntry(e.pid, e.uid, e.processName, e.packageName,
                e.displayName, e.pssKb, e.vmRssKb, e.javaHeapKb, e.systemProcess);
    }

    @Override
    public MemSummary parseMemInfo(String memInfoText) {
        return toDomainMem(ProcessMetricsReader.parseMemInfo(memInfoText));
    }

    @Override
    public MemSummary readSystemMemInfo() {
        return toDomainMem(ProcessMetricsReader.readSystemMemInfo());
    }

    @Override
    public long parseVmRssKb(String procStatusText) {
        return ProcessMetricsReader.parseVmRssKb(procStatusText);
    }

    @Override
    public int parseUid(String procStatusText) {
        return ProcessMetricsReader.parseUid(procStatusText);
    }

    @Override
    public long parseSmapsPssKb(String smapsRollupText) {
        return ProcessMetricsReader.parseSmapsPssKb(smapsRollupText);
    }

    @Override
    public boolean isSystemUid(int uid) {
        return ProcessMetricsReader.isSystemUid(uid);
    }

    @Override
    public long readProcVmRssKb(int pid) {
        return ProcessMetricsReader.readProcVmRssKb(pid);
    }

    @Override
    public long readProcPssKb(int pid) {
        return ProcessMetricsReader.readProcPssKb(pid);
    }

    @Override
    public List<RawProcess> parsePsOutput(String psOutput) {
        List<ProcessMetricsReader.RawProcess> raw = ProcessMetricsReader.parsePsOutput(psOutput);
        List<RawProcess> out = new ArrayList<>(raw.size());
        for (ProcessMetricsReader.RawProcess r : raw) {
            out.add(new RawProcess(r.pid, r.uid, r.rssKb, r.name));
        }
        return out;
    }

    @Override
    public List<ProcessEntry> filterAndSort(List<ProcessEntry> entries, ProcessFilter filter, String query) {
        List<ProcessMetricsReader.ProcessEntry> mapped = new ArrayList<>();
        if (entries != null) {
            for (ProcessEntry e : entries) {
                if (e != null) mapped.add(toReaderEntry(e));
            }
        }
        ProcessFilter effective = filter == null ? ProcessFilter.ALL : filter;
        List<ProcessMetricsReader.ProcessEntry> filtered = ProcessMetricsReader.filterAndSort(
                mapped, ProcessMetricsReader.ProcessFilter.valueOf(effective.name()), query);
        List<ProcessEntry> out = new ArrayList<>(filtered.size());
        for (ProcessMetricsReader.ProcessEntry e : filtered) {
            out.add(toDomainEntry(e));
        }
        return out;
    }

    @Override
    public String formatKb(long kb) {
        return ProcessMetricsReader.formatKb(kb);
    }

    @Override
    public String formatProcessMetric(long kb) {
        return kb > 0L ? ProcessMetricsReader.formatKb(kb) : "—";
    }

    @Override
    public DumpsysComponent parseDumpsysActivity(String dumpsysOutput) {
        DumpsysActivityParser.Component c = DumpsysActivityParser.parse(dumpsysOutput);
        return c == null ? null : new DumpsysComponent(c.packageName, c.activityName);
    }

    private static PrivilegeMode toDomainMode(PrivilegeManager.Backend backend) {
        if (backend == null) return PrivilegeMode.NONE;
        return PrivilegeMode.valueOf(backend.name());
    }

    @Override
    public PrivilegeMode activePrivilege() {
        return toDomainMode(PrivilegeManager.active(appContext));
    }

    @Override
    public ProcessSnapshot collectSnapshot() {
        PrivilegeManager.Backend backend = PrivilegeManager.active(appContext);
        android.app.ActivityManager am =
                (android.app.ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo sysMem = new android.app.ActivityManager.MemoryInfo();
        if (am != null) {
            try {
                am.getMemoryInfo(sysMem);
            } catch (RuntimeException ignored) {
                // Fall back to proc meminfo below when the service is restricted.
            }
        }
        long totalKb = sysMem.totalMem > 0 ? sysMem.totalMem / 1024L : 0L;
        long availKb = sysMem.availMem > 0 ? sysMem.availMem / 1024L : 0L;
        if (totalKb <= 0L || availKb <= 0L) {
            ProcessMetricsReader.MemSummary procMem = ProcessMetricsReader.readSystemMemInfo();
            if (totalKb <= 0L) totalKb = procMem.totalKb;
            if (availKb <= 0L) availKb = procMem.availableKb;
        }
        MemSummary summary = new MemSummary(totalKb, availKb);
        List<ProcessEntry> collected = collectRunningProcesses(am, backend);
        long appHeapUsedKb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024L;
        long appHeapMaxKb = Runtime.getRuntime().maxMemory() / 1024L;
        return new ProcessSnapshot(toDomainMode(backend), summary, collected, appHeapUsedKb, appHeapMaxKb);
    }

    private List<ProcessEntry> collectRunningProcesses(android.app.ActivityManager am,
                                                        PrivilegeManager.Backend backend) {
        if (backend == PrivilegeManager.Backend.ROOT || backend == PrivilegeManager.Backend.SHIZUKU) {
            List<ProcessEntry> privileged = collectPrivilegedProcesses(backend);
            if (!privileged.isEmpty()) return privileged;
        }
        return collectStandardProcesses(am);
    }

    private String elevatedSuName() {
        try {
            String raw = PrivilegeManager.Root.suBinary(appContext);
            if (raw != null && !raw.trim().isEmpty()) {
                String trimmed = raw.trim();
                int slash = trimmed.lastIndexOf('/');
                return slash >= 0 ? trimmed.substring(slash + 1) : trimmed;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private List<ProcessEntry> collectPrivilegedProcesses(PrivilegeManager.Backend backend) {
        String psOutput = null;
        try {
            String cmd = "ps -A -o PID,UID,RSS,NAME 2>/dev/null";
            if (backend == PrivilegeManager.Backend.ROOT) {
                ShellSession.ShellResult res = PrivilegeManager.Root.execute(appContext, cmd, 10);
                if (res != null && res.isSuccess()) psOutput = res.output();
            } else {
                ShellSession.Result res = PrivilegeManager.shell().exec(cmd, 10L);
                if (res != null && res.success) psOutput = res.stdout;
            }
        } catch (Exception ignored) {
        }
        List<ProcessMetricsReader.RawProcess> rawList = ProcessMetricsReader.parsePsOutput(psOutput);
        if (rawList.isEmpty()) return Collections.emptyList();

        String suName = elevatedSuName();
        Map<String, ApplicationInfo> appCache = new HashMap<>();
        List<ProcessEntry> out = new ArrayList<>(rawList.size());
        for (ProcessMetricsReader.RawProcess raw : rawList) {
            String processName = raw.name;
            if ("ps".equals(processName) || "sh".equals(processName)
                    || (suName != null && suName.equals(processName))) {
                continue;
            }
            int slash = processName.lastIndexOf('/');
            String baseName = slash >= 0 ? processName.substring(slash + 1) : processName;
            int colon = baseName.indexOf(':');
            String pkg = colon >= 0 ? baseName.substring(0, colon) : baseName;
            if (pkg.isEmpty()) continue;

            String label = baseName;
            boolean isSystem = raw.uid >= 0 ? ProcessMetricsReader.isSystemUid(raw.uid) : slash >= 0;
            if (pkg.indexOf('.') >= 0 || "android".equals(pkg)) {
                ApplicationInfo ai;
                if (appCache.containsKey(pkg)) {
                    ai = appCache.get(pkg);
                } else {
                    try {
                        PackageInfo pi = FeaturePortsHolder.get().apkPackageSource()
                                .getInstalledPackageInfo(pkg, 0);
                        ai = pi != null ? pi.applicationInfo : null;
                    } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
                        ai = null;
                    }
                    appCache.put(pkg, ai);
                }
                if (ai != null) {
                    CharSequence cs = FeaturePortsHolder.get().apkPackageSource()
                            .loadApplicationLabel(ai);
                    if (cs != null && cs.length() > 0) label = cs.toString();
                    isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                            || (raw.uid >= 0 && ProcessMetricsReader.isSystemUid(raw.uid));
                }
            }
            long pssKb = ProcessMetricsReader.readProcPssKb(raw.pid);
            out.add(new ProcessEntry(raw.pid, raw.uid, processName, pkg, label,
                    pssKb, raw.rssKb, 0L, isSystem));
        }
        return out;
    }

    private List<ProcessEntry> collectStandardProcesses(android.app.ActivityManager am) {
        if (am == null) return Collections.emptyList();
        List<android.app.ActivityManager.RunningAppProcessInfo> running;
        try {
            running = am.getRunningAppProcesses();
        } catch (RuntimeException ignored) {
            return Collections.emptyList();
        }
        if (running == null || running.isEmpty()) return Collections.emptyList();

        List<android.app.ActivityManager.RunningAppProcessInfo> procs = new ArrayList<>(running.size());
        for (android.app.ActivityManager.RunningAppProcessInfo info : running) {
            if (info != null && info.pid > 0) procs.add(info);
        }
        if (procs.isEmpty()) return Collections.emptyList();

        int[] pids = new int[procs.size()];
        for (int i = 0; i < procs.size(); i++) pids[i] = procs.get(i).pid;
        Debug.MemoryInfo[] memInfos = null;
        try {
            memInfos = am.getProcessMemoryInfo(pids);
        } catch (RuntimeException ignored) {
            // Processes can exit or have restricted memory details during a refresh.
        }

        List<ProcessEntry> out = new ArrayList<>(procs.size());
        for (int i = 0; i < procs.size(); i++) {
            android.app.ActivityManager.RunningAppProcessInfo info = procs.get(i);
            String processName = info.processName != null ? info.processName : "";
            String pkg = (info.pkgList != null && info.pkgList.length > 0) ? info.pkgList[0] : null;
            if (pkg == null || pkg.isEmpty()) {
                int separator = processName.indexOf(':');
                pkg = separator >= 0 ? processName.substring(0, separator) : processName;
            }
            if (pkg.isEmpty()) continue;
            String label = pkg;
            boolean isSystem = ProcessMetricsReader.isSystemUid(info.uid);
            try {
                PackageInfo pi = FeaturePortsHolder.get().apkPackageSource()
                        .getInstalledPackageInfo(pkg, 0);
                ApplicationInfo ai = pi != null ? pi.applicationInfo : null;
                if (ai == null) throw new PackageManager.NameNotFoundException(pkg);
                CharSequence cs = FeaturePortsHolder.get().apkPackageSource()
                        .loadApplicationLabel(ai);
                if (cs != null && cs.length() > 0) label = cs.toString();
                isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        || ProcessMetricsReader.isSystemUid(info.uid);
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            }

            long pssKb = 0L;
            long javaHeapKb = 0L;
            if (memInfos != null && i < memInfos.length && memInfos[i] != null) {
                pssKb = memInfos[i].getTotalPss();
                String javaHeapStat = memInfos[i].getMemoryStat("summary.java-heap");
                if (javaHeapStat != null) {
                    try {
                        javaHeapKb = Long.parseLong(javaHeapStat);
                    } catch (NumberFormatException ignored) {
                    }
                } else {
                    javaHeapKb = memInfos[i].dalvikPss;
                }
            }
            if (pssKb <= 0L) {
                pssKb = ProcessMetricsReader.readProcPssKb(info.pid);
            }
            long vmRssKb = ProcessMetricsReader.readProcVmRssKb(info.pid);
            out.add(new ProcessEntry(info.pid, info.uid, processName, pkg, label,
                    pssKb, vmRssKb, javaHeapKb, isSystem));
        }
        return out;
    }

    @Override
    public boolean forceStopProcess(String packageName, int uid) {
        if (packageName == null || packageName.isEmpty()
                || packageName.equals(appContext.getPackageName())) {
            return false;
        }
        String userArg = uid >= 0 ? ("--user " + (uid / 100000) + " ") : "";
        String cmd = "am force-stop " + userArg + ShellQuote.escapeShellArg(packageName);
        try {
            PrivilegeManager.Backend backend = PrivilegeManager.active(appContext);
            if (backend == PrivilegeManager.Backend.ROOT) {
                ShellSession.ShellResult res = PrivilegeManager.Root.execute(appContext, cmd, 15);
                return res != null && res.isSuccess();
            } else if (backend == PrivilegeManager.Backend.SHIZUKU) {
                ShellSession.Result res = PrivilegeManager.shell().exec(cmd, 15L);
                return res != null && res.success;
            }
        } catch (Exception ignored) {
        }
        return false;
    }
}
