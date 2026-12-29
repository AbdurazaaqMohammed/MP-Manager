package io.github.abdurazaaqmohammed.domain.editor.dex;

public final class DexToolsRules {
    public static final DexToolsRules defaultInstance = new DexToolsRules();

    private DexToolsRules() {}

    public boolean isExplicitSplitApkName(String lowerSimpleName) {
        return lowerSimpleName.startsWith("split_")
                || lowerSimpleName.startsWith("split.")
                || lowerSimpleName.startsWith("split-")
                || lowerSimpleName.startsWith("config.")
                || lowerSimpleName.startsWith("config_")
                || lowerSimpleName.startsWith("config-")
                || lowerSimpleName.startsWith("base-")
                || lowerSimpleName.startsWith("base_")
                || lowerSimpleName.contains(".config.")
                || lowerSimpleName.contains("-config.")
                || lowerSimpleName.contains("_config.");
    }

    public boolean isExplicitBaseApkName(String lowerSimpleName) {
        return "base.apk".equals(lowerSimpleName)
                || "base-master.apk".equals(lowerSimpleName)
                || "base_master.apk".equals(lowerSimpleName)
                || "master.apk".equals(lowerSimpleName)
                || "main.apk".equals(lowerSimpleName)
                || "standalone.apk".equals(lowerSimpleName);
    }
}
