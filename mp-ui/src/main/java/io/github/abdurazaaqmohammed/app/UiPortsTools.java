package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsTools {
    private UiPortsTools() {}
    public static io.github.abdurazaaqmohammed.domain.tools.registry.ToolCatalogPort toolCatalog() { return ServiceLocator.get().toolCatalog(); }
    public static io.github.abdurazaaqmohammed.domain.tools.registry.SidebarToolSelectionPort toolCatalogSidebarSelection() { return ServiceLocator.get().toolCatalogSidebarSelection(); }
    public static io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort toolAppOpsPort() { return ServiceLocator.get().toolAppOpsPort(); }
    public static io.github.abdurazaaqmohammed.domain.tools.shell.ShellCommandPort toolShellCommandPort() { return ServiceLocator.get().toolShellCommandPort(); }
    public static io.github.abdurazaaqmohammed.domain.tools.ocr.OcrModelsPort toolOcrModels() { return ServiceLocator.get().toolOcrModels(); }
    public static io.github.abdurazaaqmohammed.domain.tools.storage.StorageStatsPort toolStorageStats() { return ServiceLocator.get().toolStorageStats(); }
    public static io.github.abdurazaaqmohammed.domain.tools.storage.CacheCleanerPort toolStorageCacheCleaner() { return ServiceLocator.get().toolStorageCacheCleaner(); }
    public static io.github.abdurazaaqmohammed.domain.tools.process.ProcessMetricsPort toolProcessMetrics() { return ServiceLocator.get().toolProcessMetrics(); }
    public static io.github.abdurazaaqmohammed.domain.tools.process.ForegroundTrackerPort toolProcessForegroundTracker() { return ServiceLocator.get().toolProcessForegroundTracker(); }
    public static io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatPort toolLogcatPort() { return ServiceLocator.get().toolLogcatPort(); }
}
