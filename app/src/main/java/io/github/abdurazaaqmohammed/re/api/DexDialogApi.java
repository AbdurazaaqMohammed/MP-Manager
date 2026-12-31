package io.github.abdurazaaqmohammed.re.api;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

/** UI boundary port for dex tools dialogs. */
public interface DexDialogApi {

    /** Shows the styled dialog the caller built. */
    void showDialog(MaterialAlertDialogBuilder builder);

    /** Shows the multi-dex picker for the staged dex names. */
    void showMultiDexPicker(List<String> names, boolean[] selectedItems,
                            Runnable onDismiss, Consumer<boolean[]> onConfirm);

    /** Shows the string replace dialog for one dex file. */
    void showStringReplace(File dexFile, File zipFileOrNull);

    /** Shows the string decrypt dialog for one dex file. */
    void showStringDecrypt(File dexFile, File zipFileOrNull);

    /** Shows the anti-confuse dialog for one dex file. */
    void showAntiConfuse(File dexFile, File zipFileOrNull);

    /** Shows the dex properties result dialog. */
    void showDexPropertiesResult(String title, String info);
}