package io.github.abdu.plugins.packs;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import io.github.abdu.util.misc.AddonsDir;

/**
 * Pack catalog: bundled assets/packs.json, optionally refreshed from the
 * release server. Remote refreshes are accepted only with a valid
 * RSA/SHA-256 signature (packs.json.sig); failures silently keep the last
 * good copy. The bundled asset is trusted as shipped inside the signed APK.
 */
public final class PackCatalog {

    /** Remote catalog location; update on release. */
    public static final String REMOTE_URL =
            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/tool-packs-v1/packs.json";

    /** Detached base64 signature of the remote catalog (same release). */
    public static final String REMOTE_SIG_URL = REMOTE_URL + ".sig";


    private PackCatalog() {
    }

    public static List<PackDescriptor> load(Context context) {
        return merge(loadAsset(context), loadFile(cachedFile(context)));
    }

    /** A cached older catalog must not hide packs added by a newer host update. */
    static List<PackDescriptor> merge(List<PackDescriptor> bundled, List<PackDescriptor> cached) {
        Map<String, PackDescriptor> byId = new LinkedHashMap<>();
        for (PackDescriptor pack : bundled) byId.put(pack.id, pack);
        for (PackDescriptor pack : cached) {
            PackDescriptor existing = byId.get(pack.id);
            if (existing == null || pack.version >= existing.version) byId.put(pack.id, pack);
        }
        return new ArrayList<>(byId.values());
    }

    public static List<PackDescriptor> loadAsset(Context context) {
        try (InputStream is = context.getAssets().open("packs.json")) {
            return parse(readAll(is));
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    /** Best-effort refresh on a worker thread; callback runs on that thread. */


    /** RSA/SHA-256 verification of the catalog bytes. Fail closed. */

    public interface RefreshCallback {
        void onDone(List<PackDescriptor> freshOrNull);
    }

    public static PackDescriptor byId(List<PackDescriptor> catalog, String packId) {
        for (PackDescriptor p : catalog) {
            if (p.id.equals(packId)) return p;
        }
        return null;
    }

    public static PackDescriptor packForTool(List<PackDescriptor> catalog, String toolId) {
        for (PackDescriptor p : catalog) {
            if (p.tool(toolId) != null) return p;
        }
        return null;
    }

    private static File cachedFile(Context context) {
        return AddonsDir.catalogFile(context);
    }

    private static List<PackDescriptor> loadFile(File f) {
        try (InputStream is = new FileInputStream(f)) {
            return parse(readAll(is));
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    private static List<PackDescriptor> parse(String body) {
        List<PackDescriptor> out = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(body);
            JSONArray arr = root.optJSONArray("packs");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                try {
                    PackDescriptor p = PackDescriptor.parse(arr.getJSONObject(i));
                    if (!p.id.isEmpty() && !p.entryClass.isEmpty()) out.add(p);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static String readAll(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) {
            sb.append(new String(buf, 0, n, "UTF-8"));
        }
        return sb.toString();
    }

}
