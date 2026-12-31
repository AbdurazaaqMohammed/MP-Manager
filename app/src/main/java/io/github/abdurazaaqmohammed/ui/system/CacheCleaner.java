package io.github.abdurazaaqmohammed.ui.system;
import io.github.abdurazaaqmohammed.domain.system.CacheClearDriverPort;
import io.github.abdurazaaqmohammed.domain.system.CacheClearWorkflow;

import android.accessibilityservice.AccessibilityService;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class CacheCleaner implements CacheClearDriverPort {
    public static class QueueItem implements CacheClearWorkflow.Item {
        public final String packageName;
        public final String label;

        public QueueItem(String packageName, String label) {
            this.packageName = packageName;
            this.label = label == null ? packageName : label;
        }

        @Override
        public String packageName() {
            return packageName;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public interface Listener extends CacheClearWorkflow.Listener {
    }

    private static final String[] STORAGE_WORDS = new String[]{
            "storage", "almacenamiento", "stockage", "speicher", "armazenamento",
            "archiviazione", "spazio", "хранилище", "память", "depolama", "saklama",
            "kullanım", "تخزين", "مساحة", "存储", "儲存", "저장", "ストレージ", "ที่เก็บ", "penyimpanan"
    };
    private static final String[] CLEAR_WORDS = new String[]{
            "clear", "borrar", "vaciar", "vider", "effacer", "supprimer", "leeren",
            "löschen", "limpar", "apagar", "cancella", "svuota", "elimina",
            "очистить", "стереть", "temizle", "sil", "مسح", "清除", "清理",
            "지우기", "삭제", "消去", "クリア", "ล้าง", "xóa", "hapus"
    };
    private static final String[] CACHE_WORDS = new String[]{
            "cach", "кеш", "кэш", "önbellek", "缓存", "快取", "캐시", "キャッシュ", "แคช", "đệm"
    };
    private static final String[] KEEP_WORDS = new String[]{
            "stor", "data", "datos", "données", "donnee", "daten", "dados", "dati",
            "данн", "veril", "datum", "dữ liệu", "数据", "資料", "데이터", "データ", "ข้อมูล"
    };

    private static volatile Context appContext;
    private static final Handler handler = AppExecutors.mainHandler();
    private static final CacheCleaner DRIVER = new CacheCleaner();
    private static final CacheClearWorkflow WORKFLOW =
            new CacheClearWorkflow(DRIVER, System::currentTimeMillis);

    public static boolean isServiceEnabled(Context context) {
        try {
            String flat = new ComponentName(context.getPackageName(), CacheCleanerService.class.getName()).flattenToString();
            String active = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(active)) return false;
            for (String part : active.split(":")) {
                if (flat.equalsIgnoreCase(part.trim())) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static void openAccessibilitySettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            if (!(context instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    public static boolean isRunning() {
        return WORKFLOW.isRunning();
    }

    public static boolean start(Context context, List<QueueItem> items, Listener callback) {
        if (WORKFLOW.isRunning()) return false;
        if (items == null || items.isEmpty()) return false;
        if (!isServiceEnabled(context)) return false;
        appContext = context.getApplicationContext();
        return WORKFLOW.start(new ArrayList<>(items), callback);
    }

    public static void stop() {
        WORKFLOW.stopWithFinish();
    }

    public static void stopQuiet() {
        WORKFLOW.stopQuiet();
    }

    public static void onEvent(AccessibilityService service, AccessibilityEvent event) {
        if (!WORKFLOW.isRunning() || service == null) return;
        try {
            CharSequence pkg = event == null ? null : event.getPackageName();
            if (pkg != null && appContext != null && pkg.toString().equals(appContext.getPackageName())) return;
        } catch (Exception ignored) {
        }
        int type = event == null ? -1 : event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return;
        WORKFLOW.drive();
    }

    @Override
    public boolean openAppDetails(String packageName) {
        if (appContext == null || packageName == null) return false;
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appContext.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean clickClearCache() {
        return clickFirst(findClearCache(getRoot()));
    }

    @Override
    public boolean clickStorage() {
        return clickFirst(findStorage(getRoot()));
    }

    private static AccessibilityNodeInfo getRoot() {
        AccessibilityService svc = activeService;
        if (svc == null) return null;
        try {
            return svc.getRootInActiveWindow();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean clickFirst(AccessibilityNodeInfo node) {
        if (node == null) return false;
        try {
            return clickNode(node);
        } catch (Exception ignored) {
            return false;
        } finally {
            try {
                node.recycle();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void performBack() {
        try {
            AccessibilityService svc = activeService;
            if (svc != null) svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void schedule(Runnable action, long delayMillis) {
        handler.postDelayed(action, delayMillis);
    }

    private static volatile AccessibilityService activeService;

    public static void setActiveService(AccessibilityService service) {
        activeService = service;
    }

    private static AccessibilityNodeInfo findStorage(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        collectTextNodes(root, all);
        for (AccessibilityNodeInfo node : all) {
            String text = nodeText(node).toLowerCase(Locale.ROOT);
            if (text.isEmpty()) continue;
            if (containsAny(text, CLEAR_WORDS) && containsAny(text, CACHE_WORDS)) continue;
            if (!containsAny(text, STORAGE_WORDS)) continue;
            AccessibilityNodeInfo clickable = clickableAncestor(node);
            if (clickable != null) return clickable;
        }
        return null;
    }

    private static AccessibilityNodeInfo findClearCache(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        collectTextNodes(root, all);
        for (AccessibilityNodeInfo node : all) {
            String text = nodeText(node).toLowerCase(Locale.ROOT);
            if (text.isEmpty()) continue;
            if (!containsAny(text, CLEAR_WORDS)) continue;
            if (!containsAny(text, CACHE_WORDS)) continue;
            if (containsAny(text, KEEP_WORDS)) continue;
            AccessibilityNodeInfo clickable = clickableAncestor(node);
            if (clickable == null) continue;
            try {
                if (!clickable.isEnabled()) continue;
            } catch (Exception ignored) {
            }
            return clickable;
        }
        return null;
    }

    private static void collectTextNodes(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        try {
            CharSequence t = node.getText();
            if (t != null && t.length() > 0) out.add(node);
            int kids = node.getChildCount();
            for (int i = 0; i < kids; i++) {
                AccessibilityNodeInfo kid = null;
                try {
                    kid = node.getChild(i);
                } catch (Exception ignored) {
                }
                if (kid != null) collectTextNodes(kid, out);
            }
        } catch (Exception ignored) {
        }
    }

    private static String nodeText(AccessibilityNodeInfo node) {
        try {
            CharSequence t = node.getText();
            if (t != null && t.length() > 0) return t.toString();
            CharSequence d = node.getContentDescription();
            if (d != null && d.length() > 0) return d.toString();
        } catch (Exception ignored) {
        }
        return "";
    }

    private static AccessibilityNodeInfo clickableAncestor(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        while (current != null) {
            try {
                if (current.isClickable()) return current;
            } catch (Exception e) {
                return null;
            }
            AccessibilityNodeInfo parent;
            try {
                parent = current.getParent();
            } catch (Exception e) {
                return null;
            }
            if (parent == null) return null;
            if (current != node) {
                try {
                    current.recycle();
                } catch (Exception ignored) {
                }
            }
            current = parent;
        }
        return null;
    }

    private static boolean clickNode(AccessibilityNodeInfo node) {
        try {
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean containsAny(String text, String[] words) {
        for (String w : words) {
            if (text.contains(w)) return true;
        }
        return false;
    }
}
