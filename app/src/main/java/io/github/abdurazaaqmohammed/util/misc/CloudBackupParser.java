package io.github.abdurazaaqmohammed.util.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Command builder and output parser for triggering an immediate Android backup
 * pass via {@code bmgr backupnow}. Kept free of Android SDK dependencies so
 * behavior can be unit-tested directly on the JVM.
 */
public final class CloudBackupParser {

    public enum Status {
        SUCCESS,
        BACKUP_DISABLED,
        TRANSPORT_REJECTED,
        TRANSPORT_ERROR,
        QUOTA_EXCEEDED,
        NOT_ALLOWED,
        NO_PRIVILEGE,
        FAILED
    }

    public static final class Outcome {
        public final Status status;
        public final String detail;

        public Outcome(Status status, String detail) {
            this.status = status;
            this.detail = detail == null ? "" : detail.trim();
        }

        public static Outcome noPrivilege() {
            return new Outcome(Status.NO_PRIVILEGE, "");
        }
    }

    private CloudBackupParser() {
    }

    public static String buildCommand(String packageName, int userId) {
        String safePkg = ShellQuote.escapeShellArg(packageName == null ? "" : packageName.trim());
        if (userId > 0) {
            return "bmgr --user " + userId + " backupnow " + safePkg;
        }
        return "bmgr backupnow " + safePkg;
    }

    public static Outcome parseBmgrOutput(String packageName, int exitCode, String stdout, String stderr) {
        List<String> lines = new ArrayList<>();
        collectLines(stdout, lines);
        collectLines(stderr, lines);

        String targetPrefix = packageName == null || packageName.trim().isEmpty()
                ? null
                : "package " + packageName.trim().toLowerCase(Locale.ROOT) + " with result:";
        String targetResult = null;
        String finishedResult = null;
        boolean sawOtherPackageLine = false;
        boolean sawUsage = false;

        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) continue;
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.contains("backup manager currently disabled")
                    || lower.contains("backup manager is disabled")) {
                return new Outcome(Status.BACKUP_DISABLED, trimmed);
            }
            if (lower.startsWith("usage: bmgr")) {
                sawUsage = true;
            }
            if (targetPrefix != null && lower.startsWith(targetPrefix)) {
                targetResult = afterColon(trimmed);
            } else if (lower.startsWith("package ") && lower.contains(" with result:")) {
                sawOtherPackageLine = true;
            } else if (lower.startsWith("backup finished with result:")) {
                finishedResult = afterColon(trimmed);
            }
        }

        if (targetResult != null) {
            return classifyResult(targetResult);
        }
        if (finishedResult != null) {
            Outcome finishedOutcome = classifyResult(finishedResult);
            if (!sawOtherPackageLine || finishedOutcome.status != Status.SUCCESS) {
                return finishedOutcome;
            }
        }
        if (sawUsage) {
            return new Outcome(Status.FAILED, "bmgr backupnow is not supported on this Android version");
        }
        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.toLowerCase(Locale.ROOT).contains("backup is not allowed")) {
                return new Outcome(Status.NOT_ALLOWED, trimmed);
            }
        }

        String fallback = firstNonEmpty(stderr);
        if (fallback.isEmpty()) {
            fallback = firstNonEmpty(stdout);
        }
        if (fallback.isEmpty()) {
            fallback = "exit code " + exitCode;
        }
        return new Outcome(Status.FAILED, fallback);
    }

    private static Outcome classifyResult(String resultText) {
        String clean = resultText == null ? "" : resultText.trim();
        String lower = clean.toLowerCase(Locale.ROOT);
        if ("success".equals(lower)) {
            return new Outcome(Status.SUCCESS, clean);
        }
        if (lower.contains("transport rejected")) {
            return new Outcome(Status.TRANSPORT_REJECTED, clean);
        }
        if (lower.contains("transport error")) {
            return new Outcome(Status.TRANSPORT_ERROR, clean);
        }
        if (lower.contains("quota")) {
            return new Outcome(Status.QUOTA_EXCEEDED, clean);
        }
        if (lower.contains("not allowed")) {
            return new Outcome(Status.NOT_ALLOWED, clean);
        }
        if (lower.contains("disabled")) {
            return new Outcome(Status.BACKUP_DISABLED, clean);
        }
        return new Outcome(Status.FAILED, clean);
    }

    private static String afterColon(String line) {
        int colon = line.indexOf(':');
        return colon >= 0 ? line.substring(colon + 1).trim() : "";
    }

    private static void collectLines(String text, List<String> out) {
        if (text == null || text.isEmpty()) return;
        for (String line : text.split("\\r?\\n")) {
            if (!line.trim().isEmpty()) {
                out.add(line);
            }
        }
    }

    private static String firstNonEmpty(String text) {
        if (text == null || text.isEmpty()) return "";
        for (String line : text.split("\\r?\\n")) {
            String t = line.trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }
}
