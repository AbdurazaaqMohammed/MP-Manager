package io.github.abdu.re.impl;

import io.github.abdu.re.api.ApkToolsDialogApi;
import io.github.abdu.re.api.DexResourceResolveApi;
import io.github.abdu.re.api.ReGateway;
import io.github.abdu.re.api.ReNativeDetail;
import io.github.abdu.re.api.ReToolActions;
import io.github.abdu.re.api.RepackOptimizeBridge;
import io.github.abdu.re.api.UtilToolBridge;

/**
 * Single public factory for the re/impl package.
 * The composition root and the tests call these methods.
 * All other consumers bind through the re/api holders.
 * Keep each method body to one constructor call.
 */
public final class ReBinder {

    private ReBinder() {}

    /** Returns the default re gateway. */
    public static ReGateway newGateway() {
        return new DefaultReGateway();
    }

    /** Returns the default utility tool bridge. */
    public static UtilToolBridge newUtilToolBridge() {
        return new UtilToolBridgeImpl();
    }

    /** Returns the default re tool actions. */
    public static ReToolActions newReToolActions() {
        return new ReToolActionsImpl();
    }

    /** Returns the default native detail port. */
    public static ReNativeDetail newReNativeDetail() {
        return new ReNativeDetailImpl();
    }

    /** Returns the default apk tools dialog api. */
    public static ApkToolsDialogApi newApkToolsDialogApi() {
        return new ApkToolsDialogApiImpl();
    }

    /** Returns the default repack optimize bridge. */
    public static RepackOptimizeBridge newRepackOptimizeBridge() {
        return new RepackOptimizeBridgeImpl();
    }

    /** Returns the default dex resource resolve api. */
    public static DexResourceResolveApi newDexResourceResolveApi() {
        return new DexResourceResolveApiImpl();
    }
}
