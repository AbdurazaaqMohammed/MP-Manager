package io.github.abdurazaaqmohammed.util.misc;


import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;


import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Environment;
import android.os.Process;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class AppLogs {

    private static Context appContext;

    /** Captured once at process start so log paths can resolve the app dir pref. */
    public static void init(Context context) {
        if (context != null) {
            // attachBaseContext() runs before the Application instance is
            // registered, so getApplicationContext() is null there. The base
            // context is process-lifetime too; holding it keeps the pref
            // readable and getLogsDir() honors the custom working directory.
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
        }
    }

    /** Resolves the settings port from the composition root. Returns null before ServiceLocator.init runs. */
    private static AppSettingsPrefsPort portOrNull() {
        try {
            return ServiceLocator.get().appSettingsPrefs();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    public static File getLogsDir() {
        String externalDefault = new File(Environment.getExternalStorageDirectory(), "MP Manager").getPath();
        String defaultDir = new File(externalDefault, "logs").getPath();
        AppSettingsPrefsPort prefs = portOrNull();
        if (prefs != null) {
            defaultDir = prefs.logsDir(new File(prefs.appPathDir(externalDefault), "logs").getPath());
        }
        File dir = new File(defaultDir);
        dir.mkdirs();
        return dir;
    }

    public static File newLogFile(String prefix) {
        return new File(getLogsDir(), prefix + "_" + System.currentTimeMillis() + ".txt");
    }

    public static File writeCrash(Throwable e, Context context) {
        if (e == null) return null;
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
            String timestamp = LocalDateTime.now().format(formatter);
            File out = new File(getLogsDir(), "crash_" + timestamp + ".txt");

            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            e.printStackTrace(pw);
            pw.flush();

            try (FileWriter fw = new FileWriter(out, false)) {
                fw.write("MP Manager ");
                fw.write(getVersionName(context));
                fw.write("\nSDK ");
                fw.write(String.valueOf(Build.VERSION.SDK_INT));
                fw.write("\nDevice ");
                fw.write(Build.MANUFACTURER);
                fw.write(" ");
                fw.write(Build.MODEL);
                fw.write("\nAndroid ");
                fw.write(Build.VERSION.RELEASE);
                if (context != null) {
                    try {
                        fw.write("\nMode ");
                        fw.write(ServiceLocator.get().appSettingsPrefs().workingModeLabel());
                    } catch (Exception ignored) {
                    }
                }
                fw.write("\n");
                fw.write(sw.toString());
            }
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static File writeCrash(Throwable e) {
        return writeCrash(e, null);
    }

    private static String getVersionName(Context context) {
        if (context != null) {
            try {
                PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                if (pi.versionName != null) return "v" + pi.versionName;
            } catch (Exception ignored) {
            }
        }
        return "v1.0";
    }

    public static void install(Context context) {
        init(context);
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                writeCrash(e, context);
            } catch (Exception ignored) {
            }
            if (prev != null && prev != Thread.getDefaultUncaughtExceptionHandler()) {
                try {
                    prev.uncaughtException(thread, e);
                    return;
                } catch (Exception ignored) {
                }
            }
            try {
                Process.killProcess(Process.myPid());
            } catch (Exception ignored) {
            }
            try {
                System.exit(2);
            } catch (Exception ignored) {
            }
        });
    }
}
