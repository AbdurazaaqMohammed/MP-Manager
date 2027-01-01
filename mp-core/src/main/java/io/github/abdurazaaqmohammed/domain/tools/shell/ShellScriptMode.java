package io.github.abdurazaaqmohammed.domain.tools.shell;

/** How a script invocation handles trailing tokens (CLI arguments vs queued interactive input). */
public enum ShellScriptMode {
    NONE,
    CLI_ARGS,
    INTERACTIVE_ONLY,
    FALLBACK_PROMPT_ONLY
}
