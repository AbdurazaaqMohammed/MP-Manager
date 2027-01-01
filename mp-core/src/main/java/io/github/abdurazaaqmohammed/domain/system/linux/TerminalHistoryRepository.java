package io.github.abdurazaaqmohammed.domain.system.linux;

import java.util.List;

public interface TerminalHistoryRepository {
    List<String> load();
    void save(List<String> commands);
}
