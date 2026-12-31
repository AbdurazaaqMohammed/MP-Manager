package io.github.abdurazaaqmohammed.domain.plugins;

/**
 * Display text for the plugin hook action manager. The composition root
 * resolves the values from the app string resources; the plugins layer never
 * reads resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record PluginHookTexts(String pluginActionHidden, String pluginActionSlot,
                              String pluginHookActions, String pluginShowAction,
                              String pluginHideAction, String pluginMoveUp,
                              String pluginMoveDown) {
}
