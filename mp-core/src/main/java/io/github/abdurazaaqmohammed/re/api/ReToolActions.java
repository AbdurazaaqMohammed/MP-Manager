package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import java.io.File;
import java.io.IOException;

/**
 * Tool actions that system screens need from the reverse-engineering domain.
 *
 * <p>The actions cover the Frida console (Path C) and the Jiagu dumper.
 * Call sites go through {@link ReToolActionsHolder}. Do not import the
 * engine classes below {@code re.apk} from UI code.</p>
 */
public interface ReToolActions {

    /**
     * Handle to the stored Frida engine configuration. The module dialog
     * edits the same stored state. Create handles only through
     * {@link #loadFridaConfig(Context)}.
     */
    interface FridaConfigHandle {

        /** Number of hook modules currently enabled. */
        int enabledModuleCount();

        /** Total number of engine hook modules. */
        int totalModuleCount();

        /** Persists the configuration. */
        void save(Context context);
    }

    /** Loads the stored Frida engine configuration. */
    FridaConfigHandle loadFridaConfig(Context context);

    /**
     * Shows the module configuration dialog. The dialog edits the given
     * configuration. Runs onChanged after each change.
     */
    void showFridaModuleDialog(android.app.Activity activity, FridaConfigHandle config,
            Runnable onChanged);

    /** Makes sure the frida-inject binary and the agent script are cached. */
    void ensureFridaInjectReady(android.app.Activity activity, Runnable onReady);

    /** Returns the engine's pre-compiled agent script file. */
    File fridaAgentScriptFile(Context context);

    /** Extracts the raw JavaScript from the engine's pre-compiled agent. */
    byte[] plainFridaAgentScript(File agentFile) throws IOException;

    /** Builds the init() call snippet that Path C appends to the agent. */
    String buildFridaInitCall(FridaConfigHandle config);

    /** Returns the downloaded frida-inject binary for this device's ABI. */
    File fridaInjectBinary(Context context);

    /** Shows the root Jiagu dumper dialog. */
    void showJiaguDumpDialog(androidx.appcompat.app.AppCompatActivity activity);
}
