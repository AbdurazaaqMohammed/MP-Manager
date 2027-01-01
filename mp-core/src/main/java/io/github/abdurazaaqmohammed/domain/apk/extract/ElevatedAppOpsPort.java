package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.IOException;

import io.github.abdurazaaqmohammed.domain.privilege.ShellRunResult;

/** Elevated app operations. The composition root binds the privilege-backed impl. */
public interface ElevatedAppOpsPort {
    boolean shizukuGranted();
    ShellRunResult shizukuExec(String command, int timeoutSeconds);
    void clearAppData(String packageName) throws IOException;
    void forceStopApp(String packageName) throws IOException;
    void setAppEnabled(String packageName, boolean enabled) throws IOException;
    void uninstallSilent(String packageName) throws IOException;
}