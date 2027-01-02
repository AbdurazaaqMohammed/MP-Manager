package io.github.abdu.ui.apk.frida;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import io.github.abdu.re.api.FridaConfig;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.UiButtons;

import io.github.abdurazaaqmohammed.MPManager.R;

// FridaModuleDialog Open-ended key/value module editor dialog. Bodies move verbatim from FridaModuleDialog.
public final class FridaModuleEditorOps {
    private FridaModuleEditorOps() {}

    /** An open-ended key/value map rendered as editable rows. */
    static void showKeyValueEditor(Context context, FridaConfig config,
                                           FridaConfig.Module module, Runnable onChanged) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        JSONObject values = config.getValues(module.valuesKey);
        if (values == null) values = FridaConfig.defaultValues(module.valuesKey);
        if (values == null) values = new JSONObject();
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = values.keys(); it.hasNext(); ) keys.add(it.next());

        LinearLayout rows = new LinearLayout(dialogContext);
        rows.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);

        final List<String[]> pairs = new ArrayList<>();
        for (String k : keys) pairs.add(new String[]{k, values.optString(k)});
        final List<TextInputEditText[]> liveInputs = new ArrayList<>();
        Runnable flushInputs = () -> {
            for (int i = 0; i < liveInputs.size() && i < pairs.size(); i++) {
                TextInputEditText[] kv = liveInputs.get(i);
                if (kv[0] != null && kv[0].getText() != null) {
                    pairs.get(i)[0] = kv[0].getText().toString();
                }
                if (kv[1] != null && kv[1].getText() != null) {
                    pairs.get(i)[1] = kv[1].getText().toString();
                }
            }
        };
        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            rows.removeAllViews();
            liveInputs.clear();
            for (int i = 0; i < pairs.size(); i++) {
                final int index = i;
                LinearLayout row = new LinearLayout(dialogContext);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextInputLayout keyField = MpFields.outlinedText(dialogContext, null,
                        dialogContext.getString(R.string.frida_prop_key), false);
                TextInputEditText keyInput = (TextInputEditText) keyField.getEditText();
                keyInput.setText(pairs.get(i)[0]);
                keyInput.setTextSize(13f);
                keyField.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(keyField);
                TextInputLayout valueField = MpFields.outlinedText(dialogContext, null,
                        dialogContext.getString(R.string.value), false);
                TextInputEditText valueInput = (TextInputEditText) valueField.getEditText();
                valueInput.setText(pairs.get(i)[1]);
                valueInput.setTextSize(13f);
                valueField.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(valueField);
                liveInputs.add(new TextInputEditText[]{keyInput, valueInput});
                ImageButton remove = new ImageButton(dialogContext);
                remove.setImageResource(R.drawable.close_24px);
                remove.setContentDescription(dialogContext.getString(R.string.delete));
                remove.setBackgroundResource(android.R.drawable.list_selector_background);
                remove.setMinimumWidth(UiButtons.dp(dialogContext, 48));
                remove.setMinimumHeight(UiButtons.dp(dialogContext, 48));
                LinearLayout.LayoutParams removeLp = new LinearLayout.LayoutParams(
                        UiButtons.dp(dialogContext, 48), UiButtons.dp(dialogContext, 48));
                removeLp.setMarginStart(pad / 2);
                remove.setLayoutParams(removeLp);
                remove.setOnClickListener(v -> {
                    flushInputs.run();
                    pairs.remove(index);
                    rebuild[0].run();
                });
                row.addView(remove);
                rows.addView(row);
            }
        };
        rebuild[0].run();

        TextView add = new TextView(dialogContext);
        add.setText(dialogContext.getString(R.string.frida_cfg_add_property));
        add.setTextAppearance(dialogContext, com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        AppFont.applyTo(add);
        add.setFocusable(true);
        add.setMinimumHeight(UiButtons.dp(dialogContext, 48));
        add.setGravity(Gravity.CENTER_VERTICAL);
        add.setPadding(0, UiButtons.dp(dialogContext, 12), 0, 0);
        add.setOnClickListener(v -> {
            flushInputs.run();
            pairs.add(new String[]{"", ""});
            rebuild[0].run();
            if (!liveInputs.isEmpty()) {
                TextInputEditText lastKey = liveInputs.get(liveInputs.size() - 1)[0];
                if (lastKey != null) lastKey.requestFocus();
            }
        });
        DialogUtil.formShell(builder, dialogContext.getString(module.titleRes),
                Arrays.asList(rows, add), (d, w) -> {
                    flushInputs.run();
                    JSONObject updated = new JSONObject();
                    for (String[] pair : pairs) {
                        String key = pair[0] == null ? "" : pair[0].trim();
                        if (key.isEmpty()) continue;
                        try {
                            updated.put(key, pair[1] == null ? "" : pair[1].trim());
                        } catch (Exception ignored) {
                        }
                    }
                    config.putValues(module.valuesKey, updated);
                    config.save(context);
                    if (onChanged != null) onChanged.run();
                });
    }
}