package io.github.abdurazaaqmohammed.feature.tools.shell;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.tools.shell.ShellAuditCategory;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellAuditFinding;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellAuditResult;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellCommandPort;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellCommandSpec;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellScriptLaunchPlan;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellScriptMode;
import io.github.abdurazaaqmohammed.domain.tools.shell.TerminalKey;
import io.github.abdurazaaqmohammed.feature.system.shell.ShellExecutionCommand;
import io.github.abdurazaaqmohammed.feature.system.shell.ShellScriptOptionHelper;
import io.github.abdurazaaqmohammed.feature.system.shell.TerminalKeyMapper;
import io.github.abdurazaaqmohammed.privilege.api.ShellCommandAuditor;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/** Pure command adapter delegating to shell option planning, key mapping, and command audit helpers. */
public final class ShellCommandPortImpl implements ShellCommandPort {

    public ShellCommandPortImpl() {
    }

    @Override
    public String quoteShellArg(String arg) {
        return ShellQuote.escapeShellArg(arg);
    }

    @Override
    public String quoteForShell(String value) {
        return ShellQuote.quoteForSh(value);
    }

    @Override
    public String inDirectory(String command, String cwd) {
        return ShellExecutionCommand.inDirectory(command, cwd);
    }

    @Override
    public ShellCommandSpec prepareCommand(String command, String cwd) throws IllegalArgumentException {
        ShellScriptLaunchPlan plan = planCommand(command);
        String scoped = inDirectory(plan.commandToRun, cwd);
        return new ShellCommandSpec(command, cwd, plan, scoped);
    }

    @Override
    public ShellScriptLaunchPlan planCommand(String nativeCommand) {
        return toDomainPlan(ShellScriptOptionHelper.planCommand(nativeCommand));
    }

    @Override
    public ShellScriptLaunchPlan planCommand(String nativeCommand, String overrideScriptContent) {
        return toDomainPlan(ShellScriptOptionHelper.planCommand(nativeCommand, overrideScriptContent));
    }

    @Override
    public ShellScriptMode classifyScriptContent(String scriptContent) {
        return ShellScriptMode.valueOf(ShellScriptOptionHelper.classifyScriptContent(scriptContent).name());
    }

    @Override
    public long computePromptDelayMs(String recentOutput, ShellScriptMode mode) {
        ShellScriptOptionHelper.ScriptMode helperMode = mode == null
                ? ShellScriptOptionHelper.ScriptMode.NONE
                : ShellScriptOptionHelper.ScriptMode.valueOf(mode.name());
        return ShellScriptOptionHelper.computePromptDelayMs(recentOutput, helperMode);
    }

    @Override
    public String stripAnsi(String text) {
        return ShellScriptOptionHelper.stripAnsi(text);
    }

    @Override
    public ShellAuditResult auditCommand(String script) {
        return toDomainAudit(ShellCommandAuditor.audit(script));
    }

    @Override
    public ShellAuditResult auditCommand(String script, String initialCwd) {
        return toDomainAudit(ShellCommandAuditor.audit(script, initialCwd));
    }

    @Override
    public int auditCountdownSeconds() {
        return ShellCommandAuditor.COUNTDOWN_SECONDS;
    }

    @Override
    public String escapeSequenceFor(TerminalKey key) {
        return TerminalKeyMapper.escapeSequenceFor(toMapperKey(key));
    }

    @Override
    public String escapeSequenceFor(TerminalKey key, boolean ctrl, boolean alt) {
        return TerminalKeyMapper.escapeSequenceFor(toMapperKey(key), ctrl, alt);
    }

    @Override
    public String applyModifiers(char ch, boolean ctrl, boolean alt) {
        return TerminalKeyMapper.applyModifiers(ch, ctrl, alt);
    }

    @Override
    public String applyCtrl(char ch) {
        return TerminalKeyMapper.applyCtrl(ch);
    }

    @Override
    public String applyAlt(String input) {
        return TerminalKeyMapper.applyAlt(input);
    }

    @Override
    public float clampFontSizeSp(float sp) {
        return TerminalKeyMapper.clampFontSizeSp(sp);
    }

    @Override
    public float minTerminalFontSp() {
        return TerminalKeyMapper.MIN_FONT_SP;
    }

    @Override
    public float maxTerminalFontSp() {
        return TerminalKeyMapper.MAX_FONT_SP;
    }

    @Override
    public float defaultTerminalFontSp() {
        return TerminalKeyMapper.DEFAULT_FONT_SP;
    }

    @Override
    public String formatExitBadge(int exitCode) {
        return TerminalKeyMapper.formatExitBadge(exitCode);
    }

    @Override
    public String[] buildTermuxArguments(String command) {
        return TerminalKeyMapper.buildTermuxArguments(command);
    }

    @Override
    public String localTmpDirectory() {
        return TerminalKeyMapper.LOCAL_TMP_DIR;
    }

    @Override
    public String termuxPackageName() {
        return TerminalKeyMapper.TERMUX_PACKAGE;
    }

    @Override
    public String termuxRunCommandAction() {
        return TerminalKeyMapper.TERMUX_RUN_COMMAND_ACTION;
    }

    @Override
    public String termuxRunCommandService() {
        return TerminalKeyMapper.TERMUX_RUN_COMMAND_SERVICE;
    }

    @Override
    public String termuxBashPath() {
        return TerminalKeyMapper.TERMUX_BASH_PATH;
    }

    private static ShellScriptLaunchPlan toDomainPlan(ShellScriptOptionHelper.LaunchPlan plan) {
        ShellScriptMode mode = ShellScriptMode.valueOf(plan.mode.name());
        return new ShellScriptLaunchPlan(plan.commandToRun, mode, plan.queuedOptions,
                plan.hasQueuedOptions());
    }

    private static TerminalKeyMapper.Key toMapperKey(TerminalKey key) {
        if (key == null) throw new IllegalArgumentException("key is required");
        return TerminalKeyMapper.Key.valueOf(key.name());
    }

    private static ShellAuditResult toDomainAudit(ShellCommandAuditor.AuditResult result) {
        List<ShellAuditFinding> findings = new ArrayList<>();
        for (ShellCommandAuditor.Finding f : result.findings) {
            findings.add(new ShellAuditFinding(ShellAuditCategory.valueOf(f.category.name()),
                    f.line, f.dfrootCritical, f.description, f.snippet));
        }
        return new ShellAuditResult(findings, result.hasHighRiskFindings(),
                result.hasDfrootCritical(), result.getDescriptions(), result.getSnippets());
    }
}
