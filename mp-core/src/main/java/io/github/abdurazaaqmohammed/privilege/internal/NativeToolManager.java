package io.github.abdurazaaqmohammed.privilege.internal;

import android.os.Build;

import java.io.File;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/** Small native-side helpers shared by the privilege API. */
public final class NativeToolManager {

    private NativeToolManager() {
    }

    public static String deviceAbi() {
        if(Build.VERSION.SDK_INT < 21) return Build.CPU_ABI;
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis != null) {
            for (String abi : abis) {
                if (abi.startsWith("arm64")) return "arm64-v8a";
                if (abi.startsWith("armeabi")) return "armeabi-v7a";
                if (abi.startsWith("x86_64")) return "x86_64";
                if (abi.startsWith("x86")) return "x86";
            }
            if (abis.length > 0) return abis[0];
        }
        return "arm64-v8a";
    }

    public static boolean setExecutableChecked(File f) {
        try {
            f.setExecutable(true, true);
        } catch (Exception ignored) {
        }
        if (f.canExecute()) return true;
        try {
            Process chmod = new ProcessBuilder("sh", "-c", "chmod 700 " + ShellQuote.quoteForSh(f.getAbsolutePath())).start();
            chmod.waitFor();
        } catch (Exception ignored) {
        }
        return f.canExecute();
    }
}
