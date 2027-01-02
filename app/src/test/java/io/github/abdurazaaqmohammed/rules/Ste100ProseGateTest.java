package io.github.abdurazaaqmohammed.rules;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-JVM port of tools/check-ste100.py so STE100 prose is enforced by
 * unit test (AGENTS.md verification rule), not by prose alone.
 */
public class Ste100ProseGateTest {

    private static final int LIMIT = 20;
    private static final Pattern WORD =
            Pattern.compile("[A-Za-z0-9]+(?:[-'][A-Za-z0-9]+)*");
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[.!?])\\s+");
    private static final List<String> TARGETS = List.of(
            "AGENTS.md",
            "docs/UI_STANDARD.md",
            "docs/THREE_LAYER_ARCHITECTURE.md",
            "docs/UI_OPERATIONAL_REGRESSION.md",
            "docs/PUBLIC_APIS.md",
            "docs/DEVELOPER_INTERFACE_GUIDE.md",
            "docs/INTERFACE_STYLE.md");

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("tools/check-ste100.py").toFile().exists()) return p;
        }
        throw new IllegalStateException("repo root with tools/check-ste100.py not found");
    }

    private static List<String[]> proseLines(String text) {
        List<String[]> out = new ArrayList<>();
        boolean inFence = false;
        StringBuilder buf = new StringBuilder();
        int start = 0;
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            int number = i + 1;
            String line = lines[i].trim();
            if (line.startsWith("```")) {
                if (buf.length() > 0) {
                    out.add(new String[]{String.valueOf(start), buf.toString()});
                    buf.setLength(0);
                }
                inFence = !inFence;
                continue;
            }
            if (inFence || line.isEmpty() || line.startsWith("#") || line.startsWith("|")
                    || line.startsWith("---")) {
                if (buf.length() > 0) {
                    out.add(new String[]{String.valueOf(start), buf.toString()});
                    buf.setLength(0);
                }
                continue;
            }
            if (line.matches("^(\\d+\\.|[-*+])\\s+.*") && buf.length() > 0) {
                out.add(new String[]{String.valueOf(start), buf.toString()});
                buf.setLength(0);
                start = number;
            }
            line = line.replaceAll("^\\d+\\.\\s+", "").replaceAll("^[-*+]\\s+", "");
            line = line.replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1");
            if (buf.length() == 0) start = number;
            if (buf.length() > 0) buf.append(' ');
            buf.append(line);
        }
        if (buf.length() > 0) {
            out.add(new String[]{String.valueOf(start), buf.toString()});
        }
        return out;
    }

    @Test
    public void mandatedDocsStayWithinTwentyWordsPerSentence() throws IOException {
        Path root = repoRoot();
        List<String> failures = new ArrayList<>();
        for (String rel : TARGETS) {
            String text = new String(Files.readAllBytes(root.resolve(rel)), StandardCharsets.UTF_8);
            for (String[] para : proseLines(text)) {
                for (String sentence : SENTENCE_SPLIT.split(para[1])) {
                    Matcher m = WORD.matcher(sentence);
                    int words = 0;
                    while (m.find()) words++;
                    if (words > LIMIT) {
                        failures.add(rel + ":" + para[0] + ": " + words + " words: " + sentence);
                    }
                }
            }
        }
        assertTrue("STE100 sentences exceed 20 words (run tools/check-ste100.py):\n"
                + String.join("\n", failures), failures.isEmpty());
    }
}
