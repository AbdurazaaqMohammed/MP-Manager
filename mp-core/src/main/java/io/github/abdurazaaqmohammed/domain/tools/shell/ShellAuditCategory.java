package io.github.abdurazaaqmohammed.domain.tools.shell;

/** Risk category reported by static shell command auditing. */
public enum ShellAuditCategory {
    MOUNT_SYSTEM,
    RAW_BLOCK_WRITE,
    FORMAT_OR_WIPE,
    SYSTEM_DESTRUCTIVE,
    POWER_OR_KERNEL,
    NETWORK_PIPE_EXEC
}
