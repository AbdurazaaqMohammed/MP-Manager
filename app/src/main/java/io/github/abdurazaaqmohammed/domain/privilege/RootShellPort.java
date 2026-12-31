package io.github.abdurazaaqmohammed.domain.privilege;

/** Elevated shell execution. The composition root binds the privilege-backed impl. */
public interface RootShellPort {
    ShellRunResult execute(String command, int timeoutSeconds);
    ShellRunResult executeFs(String command, int timeoutSeconds);
}