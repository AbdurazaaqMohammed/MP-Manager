package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.tools.ToastToolTextPort;
import io.github.abdurazaaqmohammed.domain.apk.tools.ToastToolTexts;

/** Formats toast tool log text from injected format strings. */
public final class ToastToolTextPortImpl implements ToastToolTextPort {

    private final ToastToolTexts texts;

    public ToastToolTextPortImpl(Context context, ToastToolTexts texts) {
        this.texts = texts;
    }

    @Override
    public String patching(String entryName) {
        return String.format(texts.patchingFormat(), entryName);
    }

    @Override
    public String savedTo(String fileName) {
        return String.format(texts.savedToFormat(), fileName);
    }

    @Override
    public String injectedToast(String classDescriptor) {
        return String.format(texts.injectedToastFormat(), classDescriptor);
    }

    @Override
    public String removedToast(String smaliFileName) {
        return String.format(texts.removedToastFormat(), smaliFileName);
    }

    @Override
    public String modifiedDex(int count) {
        return String.format(texts.modifiedDexFormat(), count);
    }

    @Override
    public String targetDex(int count) {
        return String.format(texts.targetDexFormat(), count);
    }
}