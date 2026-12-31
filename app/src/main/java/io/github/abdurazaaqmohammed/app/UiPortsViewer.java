package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsViewer {
    private UiPortsViewer() {}
    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort webPreviewPort() { return ServiceLocator.get().webPreviewPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewViewportPort webPreviewViewportPort() { return ServiceLocator.get().webPreviewViewportPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewConsolePort webPreviewConsolePort() { return ServiceLocator.get().webPreviewConsolePort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort viewerReBytecodePort() { return ServiceLocator.get().viewerReBytecodePort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort viewerReNativeInspectPort() { return ServiceLocator.get().viewerReNativeInspectPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort viewerReDexBrowsePort() { return ServiceLocator.get().viewerReDexBrowsePort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerPort imageViewerPort() { return ServiceLocator.get().imageViewerPort(); }
    public static io.github.abdurazaaqmohammed.domain.viewer.rive.RiveViewerPort riveViewerPort() { return ServiceLocator.get().riveViewerPort(); }
}
