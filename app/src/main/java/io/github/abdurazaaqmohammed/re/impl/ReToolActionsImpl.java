package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.re.api.ReToolActions;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.re.api.ReHostHolder;
import io.github.abdurazaaqmohammed.ui.apk.signing.JiaguDumpDialog;
import io.github.abdurazaaqmohammed.re.api.FridaConfig;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaModuleDialog;

/**
 * Adapts {@link ReToolActions} to the Frida engine and the Jiagu dumper.
 * Each method delegates to the same engine class the UI called before.
 */
final class ReToolActionsImpl implements ReToolActions {

    /** Wraps the engine configuration that the module dialog edits. */
    private static final class ConfigHandle implements FridaConfigHandle {

        private final FridaConfig config;

        ConfigHandle(FridaConfig config) {
            this.config = config;
        }

        @Override
        public int enabledModuleCount() {
            return config.enabledModuleCount();
        }

        @Override
        public int totalModuleCount() {
            return FridaConfig.MODULES.length;
        }

        @Override
        public void save(Context context) {
            config.save(context);
        }
    }

    @Override
    public FridaConfigHandle loadFridaConfig(Context context) {
        return new ConfigHandle(FridaConfig.load(context));
    }

    @Override
    public void showFridaModuleDialog(android.app.Activity activity, FridaConfigHandle config,
            Runnable onChanged) {
        FridaModuleDialog.show(activity, engineConfig(config), onChanged);
    }

    @Override
    public void ensureFridaInjectReady(android.app.Activity activity, Runnable onReady) {
        ReHost host = ReHostHolder.host();
        if (host != null) host.ensureFridaInject(onReady);
    }

    @Override
    public File fridaAgentScriptFile(Context context) {
        return FridaGadgetPatcher.agentScriptFile(context);
    }

    @Override
    public byte[] plainFridaAgentScript(File agentFile) throws IOException {
        return FridaGadgetPatcher.plainAgentScript(agentFile);
    }

    @Override
    public String buildFridaInitCall(FridaConfigHandle config) {
        return FridaConfig.buildInitCall(engineConfig(config).params());
    }

    @Override
    public File fridaInjectBinary(Context context) {
        return FridaGadgetPatcher.injectBinary(context);
    }

    @Override
    public void showJiaguDumpDialog(androidx.appcompat.app.AppCompatActivity activity) {
        JiaguDumpDialog.show(activity);
    }

    /** Unwraps a handle that this implementation created. */
    private static FridaConfig engineConfig(FridaConfigHandle handle) {
        return ((ConfigHandle) handle).config;
    }
}
