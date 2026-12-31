package io.github.abdurazaaqmohammed.util.misc;

import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.TransactionTooLargeException;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.widget.TextView;


import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.FileNotFoundException;
import java.io.InterruptedIOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;
import java.util.zip.DataFormatException;
import java.util.zip.ZipException;

import javax.net.ssl.SSLException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

public class ErrorUtil {

    /** Error texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<ErrorTexts> texts =
            () -> { throw new IllegalStateException("ErrorTexts not bound"); };

    /** Binds the error texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<ErrorTexts> supplier) { texts = supplier; }
    private static final int MAX_CLIPBOARD_CHARS = 65536;
    private static final int MAX_CAUSE_DEPTH = 16;
    private static final int MAX_TECHNICAL_CHARS = 32_000;
    private static final String TRUNCATION_MARKER = "\n... [truncated]";

    // TODO(migration): move these environment labels into string resources.
    // Keep the literals until then. Do not translate them in place.
    private static final String ENV_VERSION_FALLBACK = "1.0";
    private static final String ENV_MODE_UNKNOWN = "Unknown";
    private static final String ENV_APP_PREFIX = "MP Manager v";
    private static final String ENV_ANDROID_PREFIX = "Android ";
    private static final String ENV_SDK_OPEN = " (SDK ";
    private static final String ENV_SDK_CLOSE = ")\n";
    private static final String ENV_DEVICE_PREFIX = "Device: ";
    private static final String ENV_MODE_PREFIX = "Mode: ";
    private static final String ENV_STORAGE_PREFIX = "Storage permission granted: ";

    /** Mode label source; the composition root binds the prefs-backed supplier. */
    private static volatile Supplier<String> modeLabelSupplier = () -> ENV_MODE_UNKNOWN;

    /** Binds the mode label supplier at the composition root. Null resets the default. */
    public static void setModeLabelSupplier(Supplier<String> supplier) {
        modeLabelSupplier = supplier != null ? supplier : () -> ENV_MODE_UNKNOWN;
    }

    private enum ErrorKind {
        PERMISSION,
        NO_SPACE,
        NOT_FOUND,
        PATH_ISSUE,
        ARCHIVE_FORMAT,
        NETWORK,
        MEMORY,
        NO_APP,
        CANCELLED,
        GENERIC;

        /** Resolves the display title from the bound error texts. */
        String title(ErrorTexts t) {
            return switch (this) {
                case PERMISSION -> t.errTitlePermission();
                case NO_SPACE -> t.errTitleNoSpace();
                case NOT_FOUND -> t.errTitleNotFound();
                case PATH_ISSUE -> t.errTitlePathIssue();
                case ARCHIVE_FORMAT -> t.errTitleArchiveFormat();
                case NETWORK -> t.errTitleNetwork();
                case MEMORY -> t.errTitleMemory();
                case NO_APP -> t.errTitleNoApp();
                case CANCELLED -> t.errTitleCancelled();
                case GENERIC -> t.errTitleGeneric();
            };
        }

        /** Resolves the display summary from the bound error texts. */
        String summary(ErrorTexts t) {
            return switch (this) {
                case PERMISSION -> t.errSummaryPermission();
                case NO_SPACE -> t.errSummaryNoSpace();
                case NOT_FOUND -> t.errSummaryNotFound();
                case PATH_ISSUE -> t.errSummaryPathIssue();
                case ARCHIVE_FORMAT -> t.errSummaryArchiveFormat();
                case NETWORK -> t.errSummaryNetwork();
                case MEMORY -> t.errSummaryMemory();
                case NO_APP -> t.errSummaryNoApp();
                case CANCELLED -> t.errSummaryCancelled();
                case GENERIC -> t.errSummaryGeneric();
            };
        }
    }

    private final Activity context;

    public ErrorUtil(Activity c) {
        this.context = c;
    }

    private void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }


    private void copyText(CharSequence text) {
        if (text == null) return;
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) {
                feedback(texts.get().failed());
                return;
            }
            CharSequence toCopy = text;
            if (text.length() > MAX_CLIPBOARD_CHARS) {
                toCopy = text.subSequence(0, MAX_CLIPBOARD_CHARS) + TRUNCATION_MARKER;
            }
            cm.setPrimaryClip(ClipData.newPlainText("log", toCopy));
            feedback(texts.get().copied());
        } catch (RuntimeException ignored) {
            try {
                feedback(texts.get().failed());
            } catch (RuntimeException ignored2) {
            }
        }
    }

    public void showError(String s) {
        if (s == null || s.trim().isEmpty()) {
            StringBuilder tech = new StringBuilder();
            appendEnvironment(tech);
            showFormattedDialog(ErrorKind.GENERIC, tech.toString());
            return;
        }
        ErrorKind kind = classifyText(s);
        if (kind != null || looksTechnical(s)) {
            StringBuilder tech = new StringBuilder(s.trim()).append("\n\n");
            appendEnvironment(tech);
            showFormattedDialog(kind != null ? kind : ErrorKind.GENERIC, tech.toString());
            return;
        }
        showDialog(texts.get().error(), s);
    }

    public void showError(Throwable e) {
        // Cheap classification stays synchronous; the crash-log write and the
        // stack-trace rendering (both heavy, and the latter can OOM) move to
        // the io pool, and this method must never throw to its caller.
        ErrorKind kind;
        try {
            kind = e == null ? ErrorKind.GENERIC : classify(e);
        } catch (Throwable ignored) {
            kind = ErrorKind.GENERIC;
        }
        final ErrorKind finalKind = kind;
        try {
            AppExecutors.io().execute(() -> {
                String technicalDetails;
                try {
                    if (e != null && finalKind != ErrorKind.NO_APP) {
                        try {
                            AppLogs.writeCrash(e, context);
                        } catch (Throwable ignored) {
                        }
                    }
                    technicalDetails = buildTechnicalDetails(e);
                } catch (Throwable t) {
                    technicalDetails = capTechnicalText(fallbackTechnicalDetails(e));
                }
                final String details = technicalDetails;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    try {
                        showFormattedDialog(finalKind, details);
                    } catch (Throwable ignored) {
                    }
                });
            });
        } catch (Throwable ignored) {
            try {
                showFormattedDialog(ErrorKind.GENERIC, capTechnicalText(fallbackTechnicalDetails(e)));
            } catch (Throwable ignored2) {
            }
        }
    }

    private static String fallbackTechnicalDetails(Throwable e) {
        if (e == null) return "Exception: <null>\n";
        try {
            String msg = e.getMessage();
            return e.getClass().getName() + (msg == null || msg.isEmpty() ? "" : ": " + msg) + "\n";
        } catch (Throwable ignored) {
            return "Exception: <failed to render details>\n";
        }
    }

    private static String capTechnicalText(String text) {
        if (text == null) return "";
        if (text.length() <= MAX_TECHNICAL_CHARS) return text;
        int keep = Math.max(0, MAX_TECHNICAL_CHARS - TRUNCATION_MARKER.length());
        return text.substring(0, keep) + TRUNCATION_MARKER;
    }

    private void showFormattedDialog(ErrorKind kind, String technicalDetails) {
        String body = kind.summary(texts.get())
                + "\n\n"
                + technicalDetails;
        showDialog(kind.title(texts.get()), body);
    }

    private void showDialog(String title, String body) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(context)
                .setTitle(title)
                .setMessage(body)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(texts.get().copyLog(), (dialog, which) -> copyText(body));
        AppExecutors.runOnUiIfAlive(context, () -> applyDialogChrome(DialogUtil.showStyled(b)));
    }

    // shortcut: local copy of DialogUtil.applyAppFont. util/misc must not
    // import the ui layer. Upgrade path: move selectable-message support
    // into DialogUtil and delete this copy.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) message.setTextIsSelectable(true);
        AppFont.applyTo(message);
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private String buildTechnicalDetails(Throwable e) {
        StringBuilder sb = new StringBuilder();
        if (e == null) {
            sb.append("Exception: <null>\n");
        } else {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            e.printStackTrace(pw);
            pw.flush();
            sb.append(sw);
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append('\n');
            }
        }
        sb.append('\n');
        appendEnvironment(sb);
        return capTechnicalText(sb.toString());
    }

    private void appendEnvironment(StringBuilder sb) {
        String currentVer = ENV_VERSION_FALLBACK;
        try {
            String name = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            if (name != null) currentVer = name;
        } catch (Throwable ignored) {
        }
        String modeLabel = ENV_MODE_UNKNOWN;
        try {
            modeLabel = modeLabelSupplier.get();
        } catch (Throwable ignored) {
        }
        sb.append(ENV_APP_PREFIX).append(currentVer).append('\n')
                .append(ENV_ANDROID_PREFIX).append(Build.VERSION.RELEASE)
                .append(ENV_SDK_OPEN).append(Build.VERSION.SDK_INT).append(ENV_SDK_CLOSE)
                .append(ENV_DEVICE_PREFIX).append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                .append(ENV_MODE_PREFIX).append(modeLabel).append('\n')
                .append(ENV_STORAGE_PREFIX).append(!doesNotHaveStoragePerm(context));
    }

    private static ErrorKind classify(Throwable root) {
        List<Throwable> chain = collectChain(root);
        if (chain.isEmpty()) return ErrorKind.GENERIC;
        List<String> lowers = new ArrayList<>(chain.size());
        for (Throwable t : chain) lowers.add(lowerMessage(t));

        // Phases run over the whole chain (causes + suppressed), deepest first
        // within a phase so wrappers do not mask specific failures. Message
        // substrings run only after every type/errno match has been ruled out,
        // so e.g. a FileNotFoundException whose path contains "corrupt" or
        // "login" still classifies as NOT_FOUND, not ARCHIVE/NETWORK. Errno
        // runs before the NOT_FOUND type check because Android wraps
        // EACCES/EROFS/ENOSPC/ENOENT inside FileNotFoundException on open().
        // 1. Type mappings.
        for (int i = chain.size() - 1; i >= 0; i--) {
            ErrorKind kind = classifyByType(chain.get(i), lowers.get(i));
            if (kind != null) return kind;
        }
        // 2. Errno.
        for (int i = chain.size() - 1; i >= 0; i--) {
            Throwable t = chain.get(i);
            int errno = (t instanceof ErrnoException) ? ((ErrnoException) t).errno : extractErrno(lowers.get(i));
            ErrorKind kind = classifyErrno(errno);
            if (kind != null) return kind;
        }
        // 3. NOT_FOUND type.
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isNotFoundType(chain.get(i))) return ErrorKind.NOT_FOUND;
        }
        // 4. Message substrings, in order: NOT_FOUND, PERMISSION, NO_SPACE,
        //    PATH, ARCHIVE, NETWORK (network last).
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isNotFoundMessage(lowers.get(i))) return ErrorKind.NOT_FOUND;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isPermissionMessage(lowers.get(i))) return ErrorKind.PERMISSION;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isNoSpaceMessage(lowers.get(i))) return ErrorKind.NO_SPACE;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isPathIssueMessage(lowers.get(i))) return ErrorKind.PATH_ISSUE;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isArchiveMessage(lowers.get(i))) return ErrorKind.ARCHIVE_FORMAT;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (isNetworkMessage(lowers.get(i))) return ErrorKind.NETWORK;
        }
        return ErrorKind.GENERIC;
    }

    private static List<Throwable> collectChain(Throwable root) {
        List<Throwable> chain = new ArrayList<>();
        if (root == null) return chain;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable cur = root;
        while (cur != null && chain.size() < MAX_CAUSE_DEPTH && seen.add(cur)) {
            chain.add(cur);
            addSuppressed(cur, 1, chain, seen);
            Throwable cause;
            try {
                cause = cur.getCause();
            } catch (Throwable ignored) {
                break;
            }
            cur = cause;
        }
        return chain;
    }

    private static void addSuppressed(Throwable t, int depth, List<Throwable> chain, Set<Throwable> seen) {
        if (t == null || depth > 2) return;
        Throwable[] suppressed;
        try {
            suppressed = t.getSuppressed();
        } catch (Throwable ignored) {
            return;
        }
        if (suppressed == null) return;
        for (Throwable s : suppressed) {
            Throwable cur = s;
            while (cur != null && chain.size() < MAX_CAUSE_DEPTH * 4 && seen.add(cur)) {
                chain.add(cur);
                if (depth < 2) {
                    addSuppressed(cur, depth + 1, chain, seen);
                }
                Throwable cause;
                try {
                    cause = cur.getCause();
                } catch (Throwable ignored) {
                    break;
                }
                cur = cause;
            }
        }
    }

    private static String lowerMessage(Throwable t) {
        try {
            String msg = t.getMessage();
            return msg == null ? "" : msg.toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static ErrorKind classifyByType(Throwable t, String lower) {
        if (t instanceof OutOfMemoryError || t instanceof TransactionTooLargeException || t instanceof NegativeArraySizeException) {
            return ErrorKind.MEMORY;
        }
        String clsName = t.getClass().getName();

        if (t instanceof ActivityNotFoundException
                || "android.os.FileUriExposedException".equals(clsName)
                || lower.contains("failed to find configured root")) {
            return ErrorKind.NO_APP;
        }

        if (t instanceof SecurityException || "java.nio.file.AccessDeniedException".equals(clsName)) {
            return ErrorKind.PERMISSION;
        }

        // Check network types before InterruptedIOException since SocketTimeoutException extends it.
        if (t instanceof UnknownHostException
                || t instanceof ConnectException
                || t instanceof SocketTimeoutException
                || t instanceof SocketException
                || t instanceof SSLException
                || clsName.endsWith(".EZFtpNoInitException")) {
            return ErrorKind.NETWORK;
        }

        if (t instanceof TransferCancelledException
                || t instanceof CancellationException
                || t instanceof InterruptedException
                || t instanceof InterruptedIOException) {
            return ErrorKind.CANCELLED;
        }

        if (t instanceof ZipException
                || t instanceof DataFormatException
                || t instanceof GeneralSecurityException
                || clsName.endsWith(".CertException")
                || clsName.endsWith(".CertParseError")
                || clsName.endsWith(".ParsingException")) {
            return ErrorKind.ARCHIVE_FORMAT;
        }

        return null;
    }

    private static boolean isNotFoundType(Throwable t) {
        return t instanceof FileNotFoundException
                || "java.nio.file.NoSuchFileException".equals(t.getClass().getName());
    }

    private static ErrorKind classifyText(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        ErrorKind errnoKind = classifyErrno(extractErrno(lower));
        if (errnoKind != null) return errnoKind;

        if (lower.contains("outofmemoryerror") || lower.contains("transactiontoolargeexception")) {
            return ErrorKind.MEMORY;
        }
        if (lower.contains("failed to find configured root")
                || lower.contains("activitynotfoundexception")
                || lower.contains("fileuriexposedexception")) {
            return ErrorKind.NO_APP;
        }
        // Same substring order as classify(Throwable): network last.
        if (isNotFoundMessage(lower)) return ErrorKind.NOT_FOUND;
        if (isPermissionMessage(lower)) return ErrorKind.PERMISSION;
        if (isNoSpaceMessage(lower)) return ErrorKind.NO_SPACE;
        if (isPathIssueMessage(lower)) return ErrorKind.PATH_ISSUE;
        if (isArchiveMessage(lower)) return ErrorKind.ARCHIVE_FORMAT;
        if (isNetworkMessage(lower)) return ErrorKind.NETWORK;
        return null;
    }

    private static boolean looksTechnical(String s) {
        return s.contains("Exception")
                || s.contains("Error:")
                || s.contains("errno=")
                || s.contains("\tat ")
                || s.contains("Caused by:");
    }

    private static int extractErrno(String lowerMsg) {
        int idx = lowerMsg.indexOf("errno=");
        if (idx < 0) return -1;
        int i = idx + 6;
        int val = 0;
        boolean hasDigit = false;
        while (i < lowerMsg.length()) {
            char ch = lowerMsg.charAt(i);
            if (ch < '0' || ch > '9') break;
            hasDigit = true;
            val = val * 10 + (ch - '0');
            if (val > 10000) return -1;
            i++;
        }
        return hasDigit ? val : -1;
    }

    private static ErrorKind classifyErrno(int errno) {
        if (errno <= 0) return null;
        if (errno == OsConstants.EACCES || errno == OsConstants.EPERM || errno == OsConstants.EROFS) {
            return ErrorKind.PERMISSION;
        }
        if (errno == OsConstants.ENOSPC || errno == OsConstants.EDQUOT) {
            return ErrorKind.NO_SPACE;
        }
        if (errno == OsConstants.ELOOP
                || errno == OsConstants.ENAMETOOLONG
                || errno == OsConstants.EINVAL
                || errno == OsConstants.EBUSY
                || errno == OsConstants.EXDEV
                || errno == OsConstants.ENOTEMPTY
                || errno == OsConstants.EISDIR
                || errno == OsConstants.ENOTDIR) {
            return ErrorKind.PATH_ISSUE;
        }
        if (errno == OsConstants.ENOENT) {
            return ErrorKind.NOT_FOUND;
        }
        return null;
    }

    private static boolean isPermissionMessage(String lower) {
        return lower.contains("permission denied")
                || lower.contains("operation not permitted")
                || lower.contains("access denied")
                || lower.contains("read-only file system")
                || lower.contains("eacces")
                || lower.contains("eperm")
                || lower.contains("erofs");
    }

    private static boolean isNoSpaceMessage(String lower) {
        return lower.contains("no space left")
                || lower.contains("enospc")
                || lower.contains("disk quota exceeded")
                || lower.contains("not enough space");
    }

    private static boolean isNetworkMessage(String lower) {
        return lower.contains("timed out")
                || lower.contains("connection refused")
                || lower.contains("connection reset")
                || lower.contains("unable to resolve host")
                || lower.contains("authentication failed")
                || lower.contains("auth fail")
                || lower.contains("login failed");
    }

    private static boolean isArchiveMessage(String lower) {
        return lower.contains("wrong password")
                || lower.contains("bad decrypt")
                || lower.contains("not a zip")
                || lower.contains("unexpected end of zlib")
                || lower.contains("invalid cen")
                || lower.contains("invalid loc")
                || lower.contains("corrupt");
    }

    private static boolean isPathIssueMessage(String lower) {
        return lower.contains("too many levels of symbolic links")
                || lower.contains("eloop")
                || lower.contains("file name too long")
                || lower.contains("directory not empty")
                || lower.contains("device or resource busy")
                || lower.contains("is a directory")
                || lower.contains("not a directory");
    }

    private static boolean isNotFoundMessage(String lower) {
        return lower.contains("no such file")
                || lower.contains("enoent")
                || lower.contains("does not exist");
    }
}
