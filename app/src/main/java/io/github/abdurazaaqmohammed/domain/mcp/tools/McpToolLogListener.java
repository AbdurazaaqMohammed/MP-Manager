package io.github.abdurazaaqmohammed.domain.mcp.tools;

/** Streaming log callback for long-running MCP tool operations. */
public interface McpToolLogListener {
    void onLog(String line);
}
