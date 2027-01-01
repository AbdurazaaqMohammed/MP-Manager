package io.github.abdurazaaqmohammed.domain.tools.shell;

/** Pure value command prepared for execution in a validated working directory. */
public final class ShellCommandSpec {
    public final String inputCommand;
    public final String workingDirectory;
    public final ShellScriptLaunchPlan launchPlan;
    public final String directoryScopedCommand;

    public ShellCommandSpec(String inputCommand, String workingDirectory,
                            ShellScriptLaunchPlan launchPlan, String directoryScopedCommand) {
        this.inputCommand = inputCommand;
        this.workingDirectory = workingDirectory;
        this.launchPlan = launchPlan;
        this.directoryScopedCommand = directoryScopedCommand;
    }
}
