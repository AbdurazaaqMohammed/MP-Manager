// CommandShellActivity terminal stdin writers. Bodies move verbatim from CommandShellActivity.
package io.github.abdu.ui.system.shell;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class CommandShellTermStdinOps {
    private CommandShellTermStdinOps() {}

    public static void sendEofToStdin(CommandShellActivity host) {
        CommandShellStdinOps.clearAutoPromptState(host);
        final long runId = host.activeRunId;
        final OutputStream stdin = host.activeStdin;
        if (stdin == null || !host.runState.shouldRun(runId)) return;
        host.stdinExecutor.execute(() -> {
            if (host.activeRunId != runId || !host.runState.shouldRun(runId)) return;
            try {
                stdin.close();
            } catch (Exception ignored) {
            }
        });
    }

    public static void sendRawSequence(CommandShellActivity host, String seq) {
        if (seq == null || seq.isEmpty()) return;
        CommandShellStdinOps.clearAutoPromptState(host);
        final long runId = host.activeRunId;
        OutputStream stdin = host.activeStdin;
        if (stdin == null || !host.runState.shouldRun(runId)) return;
        host.stdinExecutor.execute(() -> {
            if (host.activeRunId != runId || !host.runState.shouldRun(runId)) return;
            try {
                stdin.write(seq.getBytes(StandardCharsets.UTF_8));
                stdin.flush();
            } catch (Exception ignored) {
            }
        });
    }
}
