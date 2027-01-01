package io.github.abdurazaaqmohammed.domain.tools.shell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure value plan for running a script command and any queued interactive options. */
public final class ShellScriptLaunchPlan {
    public final String commandToRun;
    public final ShellScriptMode mode;
    public final List<String> queuedOptions;
    public final boolean hasQueuedOptions;

    public ShellScriptLaunchPlan(String commandToRun, ShellScriptMode mode,
                                 List<String> queuedOptions, boolean hasQueuedOptions) {
        this.commandToRun = commandToRun;
        this.mode = mode != null ? mode : ShellScriptMode.NONE;
        this.queuedOptions = queuedOptions == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(queuedOptions));
        this.hasQueuedOptions = hasQueuedOptions;
    }
}
