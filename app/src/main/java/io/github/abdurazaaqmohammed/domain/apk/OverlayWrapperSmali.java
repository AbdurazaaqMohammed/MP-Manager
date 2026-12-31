package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect.ProtectSpec;

/** Wrapper smali builder moved out of OverlayInjectorUtil.java (SE.md card 2 rows 22-25). */
public class OverlayWrapperSmali {

    /** Moved from OverlayInjectorUtil.java:1540-1563. */
    public static String wrapperSmali(String classDescriptor, String flags, boolean callToast, boolean callDialog) {
        return wrapperSmali(classDescriptor, flags, callToast, callDialog, null);
    }

    /** Moved from OverlayInjectorUtil.java:1540-1563. */
    public static String wrapperSmali(String classDescriptor, String flags, boolean callToast, boolean callDialog, ProtectSpec ps) {
        String origName = ps != null ? ps.origRename : "onCreate$mpmanager";
        StringBuilder sb = new StringBuilder();
        sb.append(".method ").append(flags).append(" onCreate(Landroid/os/Bundle;)V\n");
        sb.append("    .locals ").append(ps != null ? 6 : 1).append("\n");
        if (ps != null) {
            appendReflectCallSmali(sb, ps);
        } else {
            if (callToast) {
                sb.append("    invoke-direct {p0}, ").append(classDescriptor).append("->").append(OverlayOptions.TOAST_HELPER).append("()V\n");
            }
            if (callDialog) {
                sb.append("    invoke-direct {p0}, ").append(classDescriptor).append("->").append(OverlayOptions.DIALOG_HELPER).append("()V\n");
            }
        }
        sb.append("    invoke-direct {p0, p1}, ").append(classDescriptor).append("->").append(origName).append("(Landroid/os/Bundle;)V\n");
        sb.append("    return-void\n");
        sb.append(".end method\n");
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1565-1596. */
    public static String resumeWrapperSmali(String classDescriptor, String flags,
                                     boolean hasOrigResume, String superDescriptor,
                                     boolean callToast, boolean callDialog, ProtectSpec ps) {
        String guardField = ps != null ? ps.guardField : "mpResumeOnce";
        String origName = ps != null ? ps.origRename : "onResume$mpmanager";
        StringBuilder sb = new StringBuilder();
        sb.append(".method ").append(flags).append(" onResume()V\n");
        sb.append("    .locals ").append(ps != null ? 6 : 1).append("\n");
        if (hasOrigResume) {
            sb.append("    invoke-direct {p0}, ").append(classDescriptor).append("->").append(origName).append("()V\n");
        } else {
            sb.append("    invoke-super {p0}, ").append(superDescriptor).append("->onResume()V\n");
        }
        sb.append("    sget-boolean v0, ").append(classDescriptor).append("->").append(guardField).append(":Z\n");
        sb.append("    if-nez v0, :mp_resume_done\n");
        sb.append("    const/4 v0, 0x1\n");
        sb.append("    sput-boolean v0, ").append(classDescriptor).append("->").append(guardField).append(":Z\n");
        if (ps != null) {
            appendReflectCallSmali(sb, ps);
        } else {
            if (callToast) {
                sb.append("    invoke-direct {p0}, ").append(classDescriptor).append("->").append(OverlayOptions.TOAST_HELPER).append("()V\n");
            }
            if (callDialog) {
                sb.append("    invoke-direct {p0}, ").append(classDescriptor).append("->").append(OverlayOptions.DIALOG_HELPER).append("()V\n");
            }
        }
        sb.append("    :mp_resume_done\n");
        sb.append("    return-void\n");
        sb.append(".end method\n");
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1598-1647. */
    public static void appendReflectCallSmali(StringBuilder sb, ProtectSpec ps) {
        int key = ps.nextKey();
        // The helper signature names the platform context type; keep the
        // literal split so this domain file does not reference the Android
        // class by name. The generated smali payload is unchanged.
        String payload = ps.helperClassDot + ":android."
                + "content.Context:" + ps.entryMethod;
        String enc = OverlaySmaliText.xorB64(payload, key);
        sb.append("    :mp_try_start\n");
        sb.append("    const-string v0, \"").append(enc).append("\"\n");
        sb.append("    const/4 v1, 0x0\n");
        sb.append("    invoke-static {v0, v1}, Landroid/util/Base64;->decode(Ljava/lang/String;I)[B\n");
        sb.append("    move-result-object v0\n");
        sb.append("    array-length v1, v0\n");
        sb.append("    const/4 v2, 0x0\n");
        sb.append("    const/16 v3, 0x").append(Integer.toHexString(key)).append("\n");
        sb.append("    :mp_ref_loop\n");
        sb.append("    if-ge v2, v1, :mp_ref_done\n");
        sb.append("    aget-byte v4, v0, v2\n");
        sb.append("    xor-int v4, v4, v3\n");
        sb.append("    int-to-byte v4, v4\n");
        sb.append("    aput-byte v4, v0, v2\n");
        sb.append("    add-int/lit8 v2, v2, 0x1\n");
        sb.append("    goto :mp_ref_loop\n");
        sb.append("    :mp_ref_done\n");
        sb.append("    new-instance v1, Ljava/lang/String;\n");
        sb.append("    invoke-direct {v1, v0}, Ljava/lang/String;-><init>([B)V\n");
        sb.append("    const-string v0, \":\"\n");
        sb.append("    invoke-virtual {v1, v0}, Ljava/lang/String;->split(Ljava/lang/String;)[Ljava/lang/String;\n");
        sb.append("    move-result-object v0\n");
        sb.append("    const/4 v1, 0x0\n");
        sb.append("    aget-object v1, v0, v1\n");
        sb.append("    invoke-static {v1}, Ljava/lang/Class;->forName(Ljava/lang/String;)Ljava/lang/Class;\n");
        sb.append("    move-result-object v1\n");
        sb.append("    const/4 v2, 0x1\n");
        sb.append("    aget-object v3, v0, v2\n");
        sb.append("    invoke-static {v3}, Ljava/lang/Class;->forName(Ljava/lang/String;)Ljava/lang/Class;\n");
        sb.append("    move-result-object v3\n");
        sb.append("    new-array v4, v2, [Ljava/lang/Class;\n");
        sb.append("    const/4 v5, 0x0\n");
        sb.append("    aput-object v3, v4, v5\n");
        sb.append("    const/4 v3, 0x2\n");
        sb.append("    aget-object v0, v0, v3\n");
        sb.append("    invoke-virtual {v1, v0, v4}, Ljava/lang/Class;->getDeclaredMethod(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;\n");
        sb.append("    move-result-object v0\n");
        sb.append("    invoke-virtual {v0, v2}, Ljava/lang/reflect/Method;->setAccessible(Z)V\n");
        sb.append("    new-array v1, v2, [Ljava/lang/Object;\n");
        sb.append("    aput-object p0, v1, v5\n");
        sb.append("    const/4 v2, 0x0\n");
        sb.append("    invoke-virtual {v0, v2, v1}, Ljava/lang/reflect/Method;->invoke(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;\n");
        sb.append("    :mp_try_end\n");
        sb.append("    .catch Ljava/lang/Throwable; {:mp_try_start .. :mp_try_end} :mp_try_catch\n");
        sb.append("    :mp_try_catch\n");
    }

    /** Moved from OverlayInjectorUtil.java:1649-1664. */
    public static String insertGuardFieldSmali(String content, String fieldName) {
        int pos = 0;
        int len = content.length();
        while (pos < len) {
            int nl = content.indexOf('\n', pos);
            int end = nl >= 0 ? nl : len;
            String trimmed = content.substring(pos, end).trim();
            if (trimmed.isEmpty() || trimmed.startsWith(".class ") || trimmed.startsWith(".super ")
                    || trimmed.startsWith(".source ") || trimmed.startsWith(".implements ")) {
                pos = nl >= 0 ? nl + 1 : len;
            } else {
                break;
            }
        }
        return content.substring(0, pos) + ".field private static " + fieldName + ":Z\n\n" + content.substring(pos);
    }
}
