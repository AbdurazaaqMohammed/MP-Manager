package io.github.abdurazaaqmohammed.feature.system.shell;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Parses shell script invocations with trailing menu/option tokens (e.g. {@code sh menu.sh 1rt}
 * or {@code sh menu.sh 1 y}) and inspects script input behavior plus live terminal output so
 * interactive options are fed strictly after the script finishes loading and prompts for input.
 */
public final class ShellScriptOptionHelper {

    public enum ScriptMode {
        NONE,
        CLI_ARGS,
        INTERACTIVE_ONLY,
        FALLBACK_PROMPT_ONLY
    }

    public static final class LaunchPlan {
        public final String commandToRun;
        public final ScriptMode mode;
        public final List<String> queuedOptions;

        public LaunchPlan(String commandToRun, ScriptMode mode, List<String> queuedOptions) {
            this.commandToRun = commandToRun;
            this.mode = mode;
            this.queuedOptions = queuedOptions == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(queuedOptions));
        }

        public boolean hasQueuedOptions() {
            return !queuedOptions.isEmpty();
        }
    }

    static final class Token {
        final String value;
        final String raw;
        final boolean quoted;

        Token(String value, String raw, boolean quoted) {
            this.value = value;
            this.raw = raw;
            this.quoted = quoted;
        }
    }

    private static final Set<String> SHELL_RUNNERS = new HashSet<>(Arrays.asList(
            "sh", "bash", "ash", "mksh", "zsh", "dash"
    ));

    private static final Set<String> FILE_ARG_EXTS = new HashSet<>(Arrays.asList(
            ".apk", ".apks", ".xapk", ".zip", ".jar", ".so", ".dex", ".arsc",
            ".xml", ".json", ".txt", ".log", ".tar", ".gz", ".xz", ".zst", ".img", ".bin"
    ));

    private static final Pattern ANSI_ESCAPE = Pattern.compile("\\u001B\\[[0-9;?]*[ -/]*[@-~]");
    private static final Pattern POSITIONAL_ARG_PATTERN = Pattern.compile(
            "(\\$[1-9@*#]|\\$\\{[1-9@*#]|\\bgetopts\\b|\\bshift\\b)"
    );
    private static final Pattern INTERACTIVE_READ_PATTERN = Pattern.compile(
            "(^|[;|&\\s])(read|select)\\b"
    );
    private static final Pattern ENV_ASSIGNMENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*=.*");
    private static final Pattern PROMPT_KEYWORD_LINE = Pattern.compile(
            "(?i).*\\b(choose|select|enter|option|choice|reply|confirm|continue|press|pick|input|y/n|yes/no|default)\\b.*[:?\\]>)]?\\s*$"
    );
    private static final Pattern MENU_ITEM_LINE = Pattern.compile("^\\s*\\[?\\d+\\s*[\\)\\].:-]\\s+\\S.*");
    private static final Pattern BOX_DIVIDER = Pattern.compile("^[=+\\-*_~#|\\s]+$");

    private static final int MAX_INSPECT_BYTES = 32768;

    private ShellScriptOptionHelper() {
    }

    /** Builds a {@link LaunchPlan} for a device shell command, reading the target script if accessible. */
    public static LaunchPlan planCommand(String nativeCommand) {
        return planCommand(nativeCommand, null);
    }

    /** Testable overload allowing script contents to be supplied directly when {@code overrideContent} is non-null. */
    public static LaunchPlan planCommand(String nativeCommand, String overrideContent) {
        if (nativeCommand == null) {
            return new LaunchPlan("", ScriptMode.NONE, Collections.emptyList());
        }
        String trimmed = nativeCommand.trim();
        if (trimmed.isEmpty() || containsCompoundOperator(trimmed)) {
            return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
        }

        List<Token> tokens = tokenize(trimmed);
        if (tokens == null || tokens.size() < 2) {
            return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
        }

        int idx = 0;
        while (idx < tokens.size() && ENV_ASSIGNMENT.matcher(tokens.get(idx).value).matches()) {
            idx++;
        }
        if (idx >= tokens.size()) {
            return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
        }

        List<Token> runnerTokens = new ArrayList<>();
        String firstBase = baseName(tokens.get(idx).value);
        int scriptIdx = idx;
        if (SHELL_RUNNERS.contains(firstBase)) {
            runnerTokens.add(tokens.get(idx));
            idx++;
            while (idx < tokens.size() && tokens.get(idx).value.startsWith("-")) {
                String flag = tokens.get(idx).value;
                if (flag.equals("-c") || flag.startsWith("-c")) {
                    return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
                }
                runnerTokens.add(tokens.get(idx));
                idx++;
                if (flag.equals("--")) break;
            }
            scriptIdx = idx;
        }

        if (scriptIdx >= tokens.size() - 1) {
            return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
        }

        String scriptPath = tokens.get(scriptIdx).value;
        if (!looksLikeScriptPath(scriptPath, !runnerTokens.isEmpty())) {
            return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
        }

        List<String> trailingOpts = new ArrayList<>();
        for (int i = scriptIdx + 1; i < tokens.size(); i++) {
            String opt = tokens.get(i).value;
            if (!isPlausibleInteractiveOption(opt)) {
                return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
            }
            trailingOpts.add(opt);
        }
        if (trailingOpts.isEmpty()) {
            return new LaunchPlan(trimmed, ScriptMode.NONE, Collections.emptyList());
        }

        String content = overrideContent != null ? overrideContent : readFileHeadQuietly(scriptPath);
        if (content != null) {
            ScriptMode analyzed = classifyScriptContent(content);
            if (analyzed == ScriptMode.CLI_ARGS) {
                return new LaunchPlan(trimmed, ScriptMode.CLI_ARGS, Collections.emptyList());
            }
            if (analyzed == ScriptMode.INTERACTIVE_ONLY) {
                String cleanCmd = rebuildWithoutOptions(tokens, scriptIdx);
                return new LaunchPlan(cleanCmd, ScriptMode.INTERACTIVE_ONLY, trailingOpts);
            }
        }

        return new LaunchPlan(trimmed, ScriptMode.FALLBACK_PROMPT_ONLY, trailingOpts);
    }

    public static ScriptMode classifyScriptContent(String scriptContent) {
        if (scriptContent == null || scriptContent.isEmpty()) {
            return ScriptMode.FALLBACK_PROMPT_ONLY;
        }
        String stripped = stripShellComments(scriptContent);
        if (POSITIONAL_ARG_PATTERN.matcher(stripped).find()) {
            return ScriptMode.CLI_ARGS;
        }
        if (INTERACTIVE_READ_PATTERN.matcher(stripped).find()) {
            return ScriptMode.INTERACTIVE_ONLY;
        }
        return ScriptMode.FALLBACK_PROMPT_ONLY;
    }

    /**
     * Evaluates the rolling terminal output buffer and returns the debounce delay in milliseconds
     * before dispatching the next queued option, or {@code -1} when the script still appears to be
     * loading or running non-interactive work.
     */
    public static long computePromptDelayMs(String recentOutput, ScriptMode mode) {
        if (recentOutput == null || recentOutput.isEmpty() || mode == ScriptMode.NONE || mode == ScriptMode.CLI_ARGS) {
            return -1L;
        }
        String clean = stripAnsi(recentOutput);
        if (clean.trim().isEmpty()) {
            return -1L;
        }

        int lastNl = clean.lastIndexOf('\n');
        String partialLine = (lastNl >= 0 ? clean.substring(lastNl + 1) : clean).trim();

        // Incomplete line (e.g. printf "Enter option: " or read -p "Choice> ")
        if (!partialLine.isEmpty()) {
            if (partialLine.endsWith("...") || partialLine.endsWith("..")
                    || BOX_DIVIDER.matcher(partialLine).matches()) {
                return -1L;
            }
            String lower = partialLine.toLowerCase(Locale.ROOT);
            if (lower.endsWith("http:") || lower.endsWith("https:")) {
                return -1L;
            }
            char last = partialLine.charAt(partialLine.length() - 1);
            if (last == ':' || last == '?' || last == '>') {
                if (partialLine.matches("^\\[?\\d+:\\d+.*")) {
                    return -1L;
                }
                if (mode == ScriptMode.INTERACTIVE_ONLY || PROMPT_KEYWORD_LINE.matcher(partialLine).matches()
                        || last == '?') {
                    return mode == ScriptMode.INTERACTIVE_ONLY ? 250L : 400L;
                }
                if (partialLine.length() <= 80 && !looksLikeUrlOrHtml(partialLine)) {
                    return 350L;
                }
            } else if ((last == ']' || last == '=' || last == ')')
                    && (PROMPT_KEYWORD_LINE.matcher(partialLine).matches()
                    || lower.contains("y/n") || lower.contains("yes/no") || lower.contains("[default"))) {
                return mode == ScriptMode.INTERACTIVE_ONLY ? 250L : 400L;
            }
            return -1L;
        }

        // Complete line(s) ending with newline (e.g. echo "Choose option:\n" followed by bare `read`)
        String[] lines = clean.split("\n");
        String lastNonEmpty = "";
        int menuLines = 0;
        for (int i = lines.length - 1; i >= 0; i--) {
            String l = lines[i].trim();
            if (l.isEmpty() || BOX_DIVIDER.matcher(l).matches()) continue;
            if (lastNonEmpty.isEmpty()) lastNonEmpty = l;
            if (MENU_ITEM_LINE.matcher(l).matches()) {
                menuLines++;
            } else if (menuLines > 0) {
                break;
            }
        }
        if (lastNonEmpty.isEmpty()) {
            return -1L;
        }
        if (lastNonEmpty.endsWith("?") || PROMPT_KEYWORD_LINE.matcher(lastNonEmpty).matches()) {
            return mode == ScriptMode.INTERACTIVE_ONLY ? 450L : 600L;
        }
        if (mode == ScriptMode.INTERACTIVE_ONLY && menuLines >= 2) {
            return 550L;
        }
        return -1L;
    }

    public static String stripAnsi(String text) {
        if (text == null || text.isEmpty()) return "";
        String noAnsi = ANSI_ESCAPE.matcher(text).replaceAll("");
        return noAnsi.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String stripShellComments(String content) {
        StringBuilder sb = new StringBuilder(content.length());
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        boolean skippingComment = false;
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (skippingComment) {
                if (c == '\n') {
                    skippingComment = false;
                    sb.append('\n');
                }
                continue;
            }
            if (c == '\n') {
                escaped = false;
                sb.append('\n');
                continue;
            }
            if (escaped) {
                escaped = false;
                sb.append(c);
                continue;
            }
            if (c == '\\' && !inSingle) {
                escaped = true;
                sb.append(c);
                continue;
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (!inSingle && !inDouble && c == '#') {
                char prev = i > 0 ? content.charAt(i - 1) : '\n';
                if (prev == '\n' || Character.isWhitespace(prev) || prev == ';' || prev == '&' || prev == '|') {
                    skippingComment = true;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String rebuildWithoutOptions(List<Token> tokens, int scriptIdx) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= scriptIdx; i++) {
            if (i > 0) sb.append(' ');
            sb.append(tokens.get(i).raw);
        }
        return sb.toString();
    }

    private static boolean looksLikeScriptPath(String path, boolean hasShellRunner) {
        if (path == null || path.isEmpty() || path.startsWith("-")) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".sh") || lower.endsWith(".bash")) return true;
        if (hasShellRunner && (path.contains("/") || new File(path).isFile())) {
            return true;
        }
        return path.contains("/") && isReadableScriptFile(path);
    }

    private static boolean isPlausibleInteractiveOption(String opt) {
        if (opt == null || opt.isEmpty() || opt.startsWith("-")) return false;
        if (opt.contains("/")) return false;
        String lower = opt.toLowerCase(Locale.ROOT);
        for (String ext : FILE_ARG_EXTS) {
            if (lower.endsWith(ext)) return false;
        }
        return true;
    }

    private static boolean looksLikeUrlOrHtml(String s) {
        return s.contains("://") || (s.startsWith("<") && s.endsWith(">"));
    }

    private static boolean isReadableScriptFile(String path) {
        String head = readFileHeadQuietly(path);
        return head != null && (head.startsWith("#!") || INTERACTIVE_READ_PATTERN.matcher(head).find());
    }

    private static String readFileHeadQuietly(String path) {
        File f = new File(path);
        if (!f.isFile() || !f.canRead()) return null;
        byte[] buf = new byte[(int) Math.min(f.length(), MAX_INSPECT_BYTES)];
        if (buf.length == 0) return "";
        try (FileInputStream fis = new FileInputStream(f)) {
            int total = 0;
            while (total < buf.length) {
                int r = fis.read(buf, total, buf.length - total);
                if (r < 0) break;
                total += r;
            }
            return new String(buf, 0, total, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String baseName(String token) {
        int slash = token.lastIndexOf('/');
        String b = slash >= 0 ? token.substring(slash + 1) : token;
        return b.toLowerCase(Locale.ROOT);
    }

    private static boolean containsCompoundOperator(String cmd) {
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        for (int i = 0; i < cmd.length(); i++) {
            char c = cmd.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && !inSingle) {
                escaped = true;
                continue;
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (!inSingle && !inDouble) {
                if (c == '|' || c == ';' || c == '&' || c == '<' || c == '>'
                        || c == '`' || c == '\n' || c == '\r') {
                    return true;
                }
                if (c == '$' && i + 1 < cmd.length() && cmd.charAt(i + 1) == '(') {
                    return true;
                }
            } else if (inDouble && (c == '`' || (c == '$' && i + 1 < cmd.length() && cmd.charAt(i + 1) == '('))) {
                return true;
            }
        }
        return inSingle || inDouble;
    }

    static List<Token> tokenize(String cmd) {
        List<Token> out = new ArrayList<>();
        StringBuilder val = new StringBuilder();
        StringBuilder raw = new StringBuilder();
        boolean inToken = false;
        boolean inSingle = false;
        boolean inDouble = false;
        boolean tokenQuoted = false;
        boolean escaped = false;

        for (int i = 0; i < cmd.length(); i++) {
            char c = cmd.charAt(i);
            if (escaped) {
                val.append(c);
                raw.append(c);
                escaped = false;
                inToken = true;
                continue;
            }
            if (c == '\\' && !inSingle) {
                raw.append(c);
                escaped = true;
                inToken = true;
                continue;
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                tokenQuoted = true;
                raw.append(c);
                inToken = true;
                continue;
            }
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
                tokenQuoted = true;
                raw.append(c);
                inToken = true;
                continue;
            }
            if (!inSingle && !inDouble && Character.isWhitespace(c)) {
                if (inToken) {
                    out.add(new Token(val.toString(), raw.toString(), tokenQuoted));
                    val.setLength(0);
                    raw.setLength(0);
                    inToken = false;
                    tokenQuoted = false;
                }
                continue;
            }
            val.append(c);
            raw.append(c);
            inToken = true;
        }
        if (inSingle || inDouble || escaped) return null;
        if (inToken) {
            out.add(new Token(val.toString(), raw.toString(), tokenQuoted));
        }
        return out;
    }
}
