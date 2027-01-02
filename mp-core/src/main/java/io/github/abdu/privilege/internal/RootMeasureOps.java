package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.text.ShellQuote;

import java.util.ArrayList;
import java.util.List;

// RootManager size and entry count measurement of root paths. Bodies move verbatim from RootManager.
public final class RootMeasureOps {

    private RootMeasureOps() {
    }

    /**
     * Number of directories under {@code paths}, which is the unit
     * {@link #deleteTree} reports in.
     */
    public static int countDirs(RootManager host, List<String> paths) {
        if (paths == null || paths.isEmpty()) return 0;
        StringBuilder cmd = new StringBuilder("echo @@MPDIRS $(");
        cmd.append("find");
        // Same alias {@link #deleteTree} walks, so the dialog is sized by the
        // same tree the delete actually sees.
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(RootFsInfoOps.emulatedAlias(host, p)));
        cmd.append(" -type d 2>/dev/null | wc -l)");
        ShellResult r = RootExecOps.executeFs(host, cmd.toString(), Math.max(30, paths.size() * 20));
        return ShellMarkerOps.parseCountMarker(r, "@@MPDIRS");
    }

    /**
     * Counts files and totals bytes across {@code paths} using the root shell,
     * because the app process cannot list them.
     *
     * <p>{@code du -sk} is used rather than {@code -sb}: every Android toolbox
     * ships {@code -s} and {@code -k}, while {@code -b} is not universal, and a
     * progress denominator does not need byte-exact disk usage.
     */
    public static FileUtils.Measure measure(RootManager host, List<String> paths) {
        return measureSet(host, paths).total;
    }

    /**
     * Same as {@link #measure} but also returns one entry per input path, so a
     * batch copy can attribute a known share of the work to each item.
     *
     * <p>The per-path lines cost one extra {@code du} + {@code find} each, all
     * inside the single shell process that already had to be spawned.
     */
    public static FileUtils.MeasureSet measureSet(RootManager host, List<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return new FileUtils.MeasureSet(new FileUtils.Measure(1, 0L), new ArrayList<>());
        }
        StringBuilder cmd = new StringBuilder("echo @@MPM $(");
        cmd.append("du -sk");
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(p));
        cmd.append(" 2>/dev/null | awk '{s+=$1} END {print s*1024+0}') $(");
        cmd.append("find");
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(p));
        cmd.append(" -type f 2>/dev/null | wc -l)\n");
        for (int i = 0; i < paths.size(); i++) {
            String a = ShellQuote.escapeShellArg(paths.get(i));
            cmd.append("echo @@MPI ").append(i)
                    .append(" $(du -sk ").append(a).append(" 2>/dev/null | awk '{print $1*1024+0}')")
                    .append(" $(find ").append(a).append(" -type f 2>/dev/null | wc -l)\n");
        }
        ShellResult r = RootExecOps.executeFs(host, cmd.toString(), Math.max(30, paths.size() * 20));
        FileUtils.MeasureSet parsed = ShellMarkerOps.parseMeasureSet(r, paths.size());
        return parsed != null
                ? parsed
                : new FileUtils.MeasureSet(new FileUtils.Measure(1, 0L), new ArrayList<>());
    }
}
