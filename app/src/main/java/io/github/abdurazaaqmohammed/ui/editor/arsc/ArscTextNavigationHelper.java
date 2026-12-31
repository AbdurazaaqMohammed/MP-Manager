package io.github.abdurazaaqmohammed.ui.editor.arsc;

import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.model.ResourceEntry;

import java.util.Iterator;
import java.util.function.BiConsumer;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.rosemoe.sora.widget.CodeEditor;

/** Resource-name parsing, entry lookup, and in-text navigation for ARSC text editing. */
final class ArscTextNavigationHelper {

    private ArscTextNavigationHelper() {
    }

    static String normalizeArscName(String sel) {
        if (sel == null) return null;
        String name = sel.trim();
        if (name.length() > 1 && name.startsWith("\"") && name.endsWith("\"")) {
            name = name.substring(1, name.length() - 1).trim();
        }
        if (name.isEmpty() || name.length() > 64 || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) return null;
        return name;
    }

    static ResourceEntry resolveArscEntry(ArscDataPort data, TypeBlock block, String sel) {
        String name = normalizeArscName(sel);
        if (name == null || data == null || block == null) return null;
        final String resName = name;
        ResourceEntry found = null;
        String blockType = null;
        try {
            blockType = block.getTypeName();
        } catch (Exception ignored) {
        }
        try {
            Iterator<ResourceEntry> it = data.table().getResources();
            while (it.hasNext()) {
                ResourceEntry re;
                try {
                    re = it.next();
                } catch (Exception e) {
                    continue;
                }
                if (re == null) continue;
                String rn;
                try {
                    rn = re.getName();
                } catch (Exception e) {
                    continue;
                }
                if (!resName.equals(rn)) continue;
                if (found == null) found = re;
                try {
                    if (blockType != null && blockType.equals(re.getType())) {
                        found = re;
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return found;
    }

    static void gotoConfig(ResourceEntry entry, String resName, ArscDataPort.ConfigValue cv,
                           TypeBlock currentBlock, UnifiedEditorFragment fragment,
                           BiConsumer<TypeBlock, String> openBlock) {
        if (entry == null || cv == null || resName == null) return;
        TypeBlock target = null;
        try {
            if (cv.entry != null) target = cv.entry.getTypeBlock();
        } catch (Exception ignored) {
        }
        if (target != null && sameBlock(target, currentBlock)) {
            jumpToNameInText(fragment, resName);
            return;
        }
        if (target != null) {
            openBlock.accept(target, resName);
            return;
        }
        jumpToNameInText(fragment, resName);
    }

    static boolean sameBlock(TypeBlock a, TypeBlock b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        try {
            if (!ServiceLocator.get().arscDataLoader().configLabel(a).equals(ServiceLocator.get().arscDataLoader().configLabel(b))) return false;
            String pa = "";
            String pb = "";
            try {
                if (a.getPackageBlock() != null) pa = a.getPackageBlock().getName();
            } catch (Exception ignored) {
            }
            try {
                if (b.getPackageBlock() != null) pb = b.getPackageBlock().getName();
            } catch (Exception ignored) {
            }
            return pa.equals(pb);
        } catch (Exception e) {
            return false;
        }
    }

    static void jumpToNameInText(UnifiedEditorFragment fragment, String resName) {
        if (fragment == null || resName == null) return;
        CodeEditor ed;
        try {
            ed = fragment.getEditor();
        } catch (Exception e) {
            return;
        }
        if (ed == null) return;
        String text;
        try {
            text = ed.getText().toString();
        } catch (Exception e) {
            return;
        }
        if (text == null) return;
        String key = "\"" + resName + "\"";
        int idx = text.indexOf(key);
        if (idx < 0) return;
        int line = 0;
        for (int i = 0; i < idx; i++) {
            if (text.charAt(i) == '\n') line++;
        }
        int lineStart = text.lastIndexOf('\n', idx) + 1;
        try {
            fragment.navigateTo(line, idx - lineStart, key);
        } catch (Exception ignored) {
        }
    }
}
