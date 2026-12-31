package io.github.abdurazaaqmohammed.app;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.privilege.StartupPrivilegeTexts;
import io.github.abdurazaaqmohammed.privilege.internal.StartupPrivileges;

/**
 * Composition-root bindings for the privilege-side RB text records: resolves
 * the app string resources once at init and hands them to the consumers.
 * The re-side binds delegate to re.api.RbTextBindings.
 */
public final class RbTextBindings {

    private RbTextBindings() {
    }

    /** Called only from ServiceLocator.init. Never from a consumer class. */
    public static void bind(Context context) {
        StartupPrivileges.setTexts(() -> new StartupPrivilegeTexts(
                context.getString(R.string.root_detected_enabled)));
        io.github.abdurazaaqmohammed.re.api.RbTextBindings.bind(context);
    }
}
