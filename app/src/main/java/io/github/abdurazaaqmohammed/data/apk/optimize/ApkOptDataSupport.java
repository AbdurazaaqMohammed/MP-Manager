package io.github.abdurazaaqmohammed.data.apk.optimize;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Package-private reflection and callback plumbing for APK feature delegation. */
final class ApkOptDataSupport {
    private static final String FEATURE_APK_PKG = "io.github.abdurazaaqmohammed.feature.apk.";

    private ApkOptDataSupport() {
    }

    static Class<?> featureClass(String simpleName) throws ClassNotFoundException {
        return Class.forName(FEATURE_APK_PKG + simpleName);
    }

    static Object invokeStatic(Class<?> cls, String name, Class<?>[] paramTypes, Object... args)
            throws Exception {
        Method method = cls.getDeclaredMethod(name, paramTypes);
        method.setAccessible(true);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw unwrap(e.getCause());
        }
    }

    static Object invoke(Object target, String name, Class<?>[] paramTypes, Object... args)
            throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, paramTypes);
        method.setAccessible(true);
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw unwrap(e.getCause());
        }
    }

    private static Exception unwrap(Throwable cause) {
        if (cause instanceof Error) throw (Error) cause;
        if (cause instanceof Exception) return (Exception) cause;
        return new IOException(cause);
    }

    static Object getField(Object target, String fieldName) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(target);
    }

    static Object getStaticField(Class<?> cls, String fieldName) throws Exception {
        Field field = cls.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(null);
    }

    static boolean isCancelled(ApkOptTaskControl control) {
        return control != null && control.isCancelled();
    }

    static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        if (control != null && control.isCancelled()) {
            if (transfer != null) transfer.cancel();
            throw new CancellationException("Operation cancelled");
        }
        if (transfer != null) transfer.checkpoint();
    }

    static APKLogger logger(final ApkOptLogCallback log, final ApkOptProgressCallback progress,
                            final TransferControl transfer, final ApkOptTaskControl control) {
        return new APKLogger() {
            @Override
            public void logMessage(String msg) {
                checkpoint(transfer, control);
                if (log != null && msg != null) log.onLog(msg);
            }

            @Override
            public void logError(String msg, Throwable tr) {
                if (tr != null && (tr instanceof CancellationException
                        || tr instanceof InterruptedException)) {
                    return;
                }
                checkpoint(transfer, control);
                if (log != null) {
                    log.onLog(msg != null ? msg : (tr != null ? String.valueOf(tr.getMessage()) : ""));
                }
            }

            @Override
            public void logVerbose(String msg) {
                checkpoint(transfer, control);
                if (log != null && msg != null) log.onLog(msg);
            }

            @Override
            public void onProgress(int done, int total) {
                checkpoint(transfer, control);
                if (progress != null) progress.onProgress(done, total);
            }

            @Override
            public void checkCancelled() {
                checkpoint(transfer, control);
            }

            @Override
            public boolean isCancelled() {
                return (transfer != null && transfer.isCancelled())
                        || (control != null && control.isCancelled());
            }
        };
    }

    static void copyFile(File source, File destination) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = in.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
    }
}
