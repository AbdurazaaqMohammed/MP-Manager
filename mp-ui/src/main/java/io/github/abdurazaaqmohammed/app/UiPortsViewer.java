package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsViewer {
    private UiPortsViewer() {}
    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort webPreviewPort() { return ServiceBridge.services().webPreviewPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewViewportPort webPreviewViewportPort() { return ServiceBridge.services().webPreviewViewportPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewConsolePort webPreviewConsolePort() { return ServiceBridge.services().webPreviewConsolePort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort viewerReBytecodePort() { return ServiceBridge.services().viewerReBytecodePort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort viewerReNativeInspectPort() { return ServiceBridge.services().viewerReNativeInspectPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort viewerReDexBrowsePort() { return ServiceBridge.services().viewerReDexBrowsePort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerPort imageViewerPort() { return ServiceBridge.services().imageViewerPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.rive.RiveViewerPort riveViewerPort() { return ServiceBridge.services().riveViewerPort(); }
}
