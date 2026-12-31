package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.tools.ToastToolTextPort;

/** Resolves toast tool log text from the app string resources. */
public final class ToastToolTextPortImpl implements ToastToolTextPort {

    private final Context appContext;

    public ToastToolTextPortImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public String patching(String entryName) {
        return appContext.getString(R.string.logger_patching, entryName);
    }

    @Override
    public String savedTo(String fileName) {
        return appContext.getString(R.string.logger_saved_to, fileName);
    }

    @Override
    public String injectedToast(String classDescriptor) {
        return appContext.getString(R.string.logger_injected_toast, classDescriptor);
    }

    @Override
    public String removedToast(String smaliFileName) {
        return appContext.getString(R.string.logger_removed_toast, smaliFileName);
    }

    @Override
    public String modifiedDex(int count) {
        return appContext.getString(R.string.logger_modified_dex, count);
    }

    @Override
    public String targetDex(int count) {
        return appContext.getString(R.string.logger_target_dex, count);
    }
}
