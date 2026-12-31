package io.github.abdurazaaqmohammed.domain.apk;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Protect-code decisions and generated helper identity.
 * Moved verbatim from feature/apk/OverlayInjectorUtil.java:370-372 (SE-1a row 8),
 * :374-378 (row 9), :380-425 (row 10), :427-479 (row 11).
 */
public class OverlayProtect {

    public static boolean isProtectCode(OverlayOptions.ToastOptions toast, OverlayOptions.DialogOptions dialog) {
        return (dialog != null && dialog.protectCode) || (toast != null && toast.protectCode);
    }

    public static String resolveHookMethod(OverlayOptions.ToastOptions toast, OverlayOptions.DialogOptions dialog) {
        if (dialog != null && "onResume".equals(dialog.hookMethod)) return "onResume";
        if (toast != null && "onResume".equals(toast.hookMethod)) return "onResume";
        return "onCreate";
    }

    public static final class ProtectShared {
        public final String dontShowKey;
        public final String showOnceKey;
        public final String videoAssetName;
        public final String audioAssetName;
        final java.security.SecureRandom rng = new java.security.SecureRandom();
        private final Set<String> used = new LinkedHashSet<>();
        private int seq;

        private ProtectShared(String dontShowKey, String showOnceKey, String videoAssetName, String audioAssetName) {
            this.dontShowKey = dontShowKey;
            this.showOnceKey = showOnceKey;
            this.videoAssetName = videoAssetName;
            this.audioAssetName = audioAssetName;
        }

        public static ProtectShared create() {
            java.security.SecureRandom r = new java.security.SecureRandom();
            return new ProtectShared("k_" + randIdent(r, 8), "s_" + randIdent(r, 8),
                    randIdent(r, 7) + ".dat", randIdent(r, 7) + ".dat");
        }

        public String nextFontAssetName() {
            return nextIdent(7) + ".dat";
        }

        String nextIdent(int len) {
            for (;;) {
                String s = randIdent(rng, len) + Integer.toString(seq++, 36);
                if (!s.contains("mp") && used.add(s)) return s;
            }
        }

        private static String randIdent(java.security.SecureRandom r, int len) {
            final String alpha = "abcdefghijklmnopqrstuvwxyz";
            final String alnum = "abcdefghijklmnopqrstuvwxyz0123456789";
            StringBuilder sb = new StringBuilder(len);
            sb.append(alpha.charAt(r.nextInt(alpha.length())));
            // Ensure at least one digit so identifier never collides with Java/Dalvik keywords.
            sb.append((char) ('0' + r.nextInt(10)));
            for (int i = 2; i < len; i++) {
                sb.append(alnum.charAt(r.nextInt(alnum.length())));
            }
            return sb.toString();
        }
    }

    public static final class ProtectSpec {
        public final ProtectShared shared;
        public final String packageInternal;
        public final String helperClassDesc;
        public final String helperClassDot;
        public final String entryMethod;
        public final String toastMethod;
        public final String dialogMethod;
        public final String decodeMethod;
        public final String origRename;
        public final String guardField;
        public final String dontShowKey;
        public final String showOnceKey;
        public final String videoAssetName;
        public final String audioAssetName;
        public final String fontWalkDesc;
        public final int wrapperXorKey;

        private ProtectSpec(ProtectShared shared, String pkgInternal, String helperClsName) {
            this.shared = shared;
            this.packageInternal = pkgInternal;
            this.helperClassDesc = "L" + pkgInternal + "/" + helperClsName + ";";
            this.helperClassDot = (pkgInternal + "/" + helperClsName).replace('/', '.');
            this.entryMethod = shared.nextIdent(6);
            this.toastMethod = shared.nextIdent(6);
            this.dialogMethod = shared.nextIdent(6);
            this.decodeMethod = shared.nextIdent(6);
            this.origRename = shared.nextIdent(6);
            this.guardField = shared.nextIdent(6);
            this.dontShowKey = shared.dontShowKey;
            this.showOnceKey = shared.showOnceKey;
            this.videoAssetName = shared.videoAssetName;
            this.audioAssetName = shared.audioAssetName;
            this.fontWalkDesc = nextType();
            this.wrapperXorKey = 0x11 + shared.rng.nextInt(0x6d);
        }

        public static ProtectSpec create(ProtectShared shared) {
            return new ProtectSpec(shared, shared.nextIdent(4) + "/" + shared.nextIdent(5), shared.nextIdent(6));
        }

        public static ProtectSpec createStandalone() {
            return create(ProtectShared.create());
        }

        public String nextType() {
            return "L" + packageInternal + "/" + shared.nextIdent(6) + ";";
        }

        public int nextKey() {
            return 0x11 + shared.rng.nextInt(0x6d);
        }
    }
}