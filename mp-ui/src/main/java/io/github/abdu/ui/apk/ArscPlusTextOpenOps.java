// ArscEditorPlusActivity opening entries and search hits in text. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class ArscPlusTextOpenOps {

    private ArscPlusTextOpenOps() {
    }

    public static void openTextForEntry(ArscEditorPlusActivity host, ResourceEntry re) {
        if (re == null) return;
        TypeBlock tb = null;
        try {
            Entry e = host.data.defaultEntry(re);
            if (e != null) tb = e.getTypeBlock();
        } catch (Exception ignored) {
        }
        if (tb == null) {
            ArscPlusFeedbackOps.feedback(host, R.string.no_editable_value);
            return;
        }
        String name = null;
        try {
            name = re.getName();
        } catch (Exception ignored) {
        }
        ArscPlusEntryDialogOps.openTextPage(host, tb, name);
    }

    public static void openTextForHit(ArscEditorPlusActivity host, ArscDataPort.SearchHit hit) {
        if (hit == null) return;
        TypeBlock tb = null;
        try {
            if (hit.sample != null) tb = hit.sample.getTypeBlock();
        } catch (Exception ignored) {
        }
        if (tb == null) {
            try {
                Entry e = host.data.defaultEntry(hit.entry);
                if (e != null) tb = e.getTypeBlock();
            } catch (Exception ignored) {
            }
        }
        if (tb == null) {
            ArscPlusFeedbackOps.feedback(host, R.string.no_editable_value);
            return;
        }
        String name = null;
        try {
            name = hit.entry.getName();
        } catch (Exception ignored) {
        }
        ArscPlusEntryDialogOps.openTextPage(host, tb, name);
    }
}
