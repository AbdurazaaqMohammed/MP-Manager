package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsTools {
    private UiPortsTools() {}
    public static io.github.abdurazaaqmohammed.domain.tools.registry.ToolCatalogPort toolCatalog() { return ServiceBridge.services().toolCatalog(); }
    public static io.github.abdurazaaqmohammed.domain.tools.registry.SidebarToolSelectionPort toolCatalogSidebarSelection() { return ServiceBridge.services().toolCatalogSidebarSelection(); }
    public static io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort toolAppOpsPort() { return ServiceBridge.services().toolAppOpsPort(); }
    public static io.github.abdurazaaqmohammed.domain.tools.shell.ShellCommandPort toolShellCommandPort() { return ServiceBridge.services().toolShellCommandPort(); }
    public static io.github.abdurazaaqmohammed.domain.tools.ocr.OcrModelsPort toolOcrModels() { return ServiceBridge.services().toolOcrModels(); }
    public static io.github.abdurazaaqmohammed.domain.tools.storage.StorageStatsPort toolStorageStats() { return ServiceBridge.services().toolStorageStats(); }
    public static io.github.abdurazaaqmohammed.domain.tools.storage.CacheCleanerPort toolStorageCacheCleaner() { return ServiceBridge.services().toolStorageCacheCleaner(); }
    public static io.github.abdurazaaqmohammed.domain.tools.process.ProcessMetricsPort toolProcessMetrics() { return ServiceBridge.services().toolProcessMetrics(); }
    public static io.github.abdurazaaqmohammed.domain.tools.process.ForegroundTrackerPort toolProcessForegroundTracker() { return ServiceBridge.services().toolProcessForegroundTracker(); }
    public static io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatPort toolLogcatPort() { return ServiceBridge.services().toolLogcatPort(); }
}
