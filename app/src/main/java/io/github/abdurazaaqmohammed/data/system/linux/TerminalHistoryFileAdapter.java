package io.github.abdurazaaqmohammed.data.system.linux;

import io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistory;
import io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistoryRepository;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Preserves the terminal's UTF-8, one-command-per-line history format. */
public final class TerminalHistoryFileAdapter implements TerminalHistoryRepository {
    private final File file;

    public TerminalHistoryFileAdapter(File filesDir) {
        file = new File(filesDir, "cortex_terminal_history");
    }

    @Override public List<String> load() {
        List<String> result = new ArrayList<>();
        if (!file.isFile()) return result;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isEmpty()) result.add(line);
                if (result.size() > TerminalHistory.MAX_HISTORY) result.remove(0);
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // Keep the terminal usable when history storage fails.
        }
        return result;
    }

    @Override public void save(List<String> commands) {
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(file), StandardCharsets.UTF_8))) {
            for (String line : commands) {
                if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) continue;
                writer.write(line);
                writer.newLine();
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // Keep the terminal usable when history storage fails.
        }
    }
}
