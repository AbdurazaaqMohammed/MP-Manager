package io.github.abdurazaaqmohammed.domain.tools.shell;

/**
 * Pure command construction, script option planning, static command audit, and terminal key mapping.
 * Never exposes process handles or terminal view types; terminal rendering stays with the caller.
 */
public interface ShellCommandPort {

    String quoteShellArg(String arg);

    String quoteForShell(String value);

    /** Wraps a command so it runs inside {@code cwd}; throws IllegalArgumentException for invalid cwd. */
    String inDirectory(String command, String cwd);

    /** Plans a script invocation, reads an accessible script header, and wraps it in {@code cwd}. */
    ShellCommandSpec prepareCommand(String command, String cwd) throws IllegalArgumentException;

    ShellScriptLaunchPlan planCommand(String nativeCommand);

    /** Testable planning overload when script contents are supplied directly. */
    ShellScriptLaunchPlan planCommand(String nativeCommand, String overrideScriptContent);

    ShellScriptMode classifyScriptContent(String scriptContent);

    long computePromptDelayMs(String recentOutput, ShellScriptMode mode);

    String stripAnsi(String text);

    ShellAuditResult auditCommand(String script);

    ShellAuditResult auditCommand(String script, String initialCwd);

    int auditCountdownSeconds();

    String escapeSequenceFor(TerminalKey key);

    String escapeSequenceFor(TerminalKey key, boolean ctrl, boolean alt);

    String applyModifiers(char ch, boolean ctrl, boolean alt);

    String applyCtrl(char ch);

    String applyAlt(String input);

    float clampFontSizeSp(float sp);

    float minTerminalFontSp();

    float maxTerminalFontSp();

    float defaultTerminalFontSp();

    String formatExitBadge(int exitCode);

    String[] buildTermuxArguments(String command);

    String localTmpDirectory();

    String termuxPackageName();

    String termuxRunCommandAction();

    String termuxRunCommandService();

    String termuxBashPath();
}
