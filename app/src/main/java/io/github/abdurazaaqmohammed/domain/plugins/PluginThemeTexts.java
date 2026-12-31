package io.github.abdurazaaqmohammed.domain.plugins;

/**
 * Display text for the plugin theme request dialog. The composition root
 * resolves the values from the app string resources; the plugins layer never
 * reads resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record PluginThemeTexts(String applyTheme, String applyThemeMessage,
                               String applyThemeFailed) {
}
