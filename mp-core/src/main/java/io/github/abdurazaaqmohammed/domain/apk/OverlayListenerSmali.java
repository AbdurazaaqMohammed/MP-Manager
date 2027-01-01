package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect.ProtectSpec;

/** Listener smali builder moved out of OverlayInjectorUtil.java (SE.md card 2 rows 11-12). */
public class OverlayListenerSmali {

    /** Moved from OverlayInjectorUtil.java:1081-1095. */
    public static void appendButtonSmali(StringBuilder sb, String text, String url, String setter,
                                          DialogOptions opts, String urlListener, boolean forceHtml, ProtectSpec ps) {
        if (text == null || text.isEmpty()) return;
        sb.append(OverlaySmaliText.loadTextSmali(text, opts.base64, forceHtml || opts.html, 1, 2, ps));
        if (url != null && !url.trim().isEmpty() && urlListener != null) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, url.trim(), 3, 2));
            sb.append("    new-instance v2, ").append(urlListener).append("\n");
            sb.append("    invoke-direct {v2, p0, v3}, ").append(urlListener).append("-><init>(Landroid/content/Context;Ljava/lang/String;)V\n");
        } else {
            sb.append("    const/4 v2, 0x0\n");
        }
        sb.append("    invoke-virtual {v0, v1, v2}, Landroid/app/AlertDialog$Builder;->").append(setter)
                .append("(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;\n");
        sb.append("    move-result-object v0\n");
    }

    /** Moved from OverlayInjectorUtil.java:1097-1130. */
    public static String urlListenerSmali(String listenerType) {
        return urlListenerSmali(listenerType, null);
    }

    /** Moved from OverlayInjectorUtil.java:1097-1130. */
    public static String urlListenerSmali(String listenerType, ProtectSpec ps) {
        return ".class public " + listenerType + "\n"
                + ".super Ljava/lang/Object;\n"
                + (ps == null ? ".source \"mpUrl.java\"\n" : "")
                + ".implements Landroid/content/DialogInterface$OnClickListener;\n"
                + "\n"
                + ".field private ctx:Landroid/content/Context;\n"
                + ".field private url:Ljava/lang/String;\n"
                + "\n"
                + ".method public constructor <init>(Landroid/content/Context;Ljava/lang/String;)V\n"
                + "    .locals 1\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    iput-object p1, p0, " + listenerType + "->ctx:Landroid/content/Context;\n"
                + "    iput-object p2, p0, " + listenerType + "->url:Ljava/lang/String;\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public onClick(Landroid/content/DialogInterface;I)V\n"
                + "    .locals 4\n"
                + "    iget-object v0, p0, " + listenerType + "->ctx:Landroid/content/Context;\n"
                + "    iget-object v1, p0, " + listenerType + "->url:Ljava/lang/String;\n"
                + "    invoke-static {v1}, Landroid/net/Uri;->parse(Ljava/lang/String;)Landroid/net/Uri;\n"
                + "    move-result-object v1\n"
                + OverlaySmaliText.loadStringSmali(ps, "android.intent.action.VIEW", 3, 2)
                + "    new-instance v2, Landroid/content/Intent;\n"
                + "    invoke-direct {v2, v3, v1}, Landroid/content/Intent;-><init>(Ljava/lang/String;Landroid/net/Uri;)V\n"
                + "    invoke-virtual {v0, v2}, Landroid/content/Context;->startActivity(Landroid/content/Intent;)V\n"
                + "    return-void\n"
                + ".end method\n";
    }

    /** Moved from OverlayInjectorUtil.java:1132-1165. */
    public static String urlViewListenerSmali(String listenerType) {
        return urlViewListenerSmali(listenerType, null);
    }

    /** Moved from OverlayInjectorUtil.java:1132-1165. */
    public static String urlViewListenerSmali(String listenerType, ProtectSpec ps) {
        return ".class public " + listenerType + "\n"
                + ".super Ljava/lang/Object;\n"
                + (ps == null ? ".source \"mpUrlView.java\"\n" : "")
                + ".implements Landroid/view/View$OnClickListener;\n"
                + "\n"
                + ".field private ctx:Landroid/content/Context;\n"
                + ".field private url:Ljava/lang/String;\n"
                + "\n"
                + ".method public constructor <init>(Landroid/content/Context;Ljava/lang/String;)V\n"
                + "    .locals 1\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    iput-object p1, p0, " + listenerType + "->ctx:Landroid/content/Context;\n"
                + "    iput-object p2, p0, " + listenerType + "->url:Ljava/lang/String;\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public onClick(Landroid/view/View;)V\n"
                + "    .locals 4\n"
                + "    iget-object v0, p0, " + listenerType + "->ctx:Landroid/content/Context;\n"
                + "    iget-object v1, p0, " + listenerType + "->url:Ljava/lang/String;\n"
                + "    invoke-static {v1}, Landroid/net/Uri;->parse(Ljava/lang/String;)Landroid/net/Uri;\n"
                + "    move-result-object v1\n"
                + OverlaySmaliText.loadStringSmali(ps, "android.intent.action.VIEW", 3, 2)
                + "    new-instance v2, Landroid/content/Intent;\n"
                + "    invoke-direct {v2, v3, v1}, Landroid/content/Intent;-><init>(Ljava/lang/String;Landroid/net/Uri;)V\n"
                + "    invoke-virtual {v0, v2}, Landroid/content/Context;->startActivity(Landroid/content/Intent;)V\n"
                + "    return-void\n"
                + ".end method\n";
    }

    /** Moved from OverlayInjectorUtil.java:1167-1201. */
    public static String noshowListenerSmali(String listenerType) {
        return noshowListenerSmali(listenerType, null);
    }

    /** Moved from OverlayInjectorUtil.java:1167-1201. */
    public static String noshowListenerSmali(String listenerType, ProtectSpec ps) {
        return ".class public " + listenerType + "\n"
                + ".super Ljava/lang/Object;\n"
                + (ps == null ? ".source \"mpNoShow.java\"\n" : "")
                + ".implements Landroid/content/DialogInterface$OnClickListener;\n"
                + "\n"
                + ".field private ctx:Landroid/content/Context;\n"
                + "\n"
                + ".method public constructor <init>(Landroid/content/Context;)V\n"
                + "    .locals 1\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    iput-object p1, p0, " + listenerType + "->ctx:Landroid/content/Context;\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public onClick(Landroid/content/DialogInterface;I)V\n"
                + "    .locals 3\n"
                + "    iget-object v0, p0, " + listenerType + "->ctx:Landroid/content/Context;\n"
                + "    invoke-static {v0}, Landroid/preference/PreferenceManager;->getDefaultSharedPreferences(Landroid/content/Context;)Landroid/content/SharedPreferences;\n"
                + "    move-result-object v0\n"
                + "    invoke-interface {v0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences$Editor;\n"
                + "    move-result-object v0\n"
                + OverlaySmaliText.loadStringSmali(ps, ps != null ? ps.dontShowKey : OverlayOptions.DONTSHOW_KEY, 1, 2)
                + "    const/4 v2, 0x1\n"
                + "    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putBoolean(Ljava/lang/String;Z)Landroid/content/SharedPreferences$Editor;\n"
                + "    move-result-object v0\n"
                + "    invoke-interface {v0}, Landroid/content/SharedPreferences$Editor;->apply()V\n"
                + "    invoke-interface {p1}, Landroid/content/DialogInterface;->dismiss()V\n"
                + "    return-void\n"
                + ".end method\n";
    }

    /** Moved from OverlayInjectorUtil.java:1203-1223. */
    public static String dismissSmali(String listenerType) {
        return ".class public " + listenerType + "\n"
                + ".super Ljava/lang/Object;\n"
                + ".source \"mpDismiss.java\"\n"
                + ".implements Landroid/view/View$OnClickListener;\n"
                + "\n"
                + ".field public static dlg:Landroid/content/DialogInterface;\n"
                + "\n"
                + ".method public constructor <init>()V\n"
                + "    .locals 1\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public onClick(Landroid/view/View;)V\n"
                + "    .locals 1\n"
                + "    sget-object v0, " + listenerType + "->dlg:Landroid/content/DialogInterface;\n"
                + "    invoke-interface {v0}, Landroid/content/DialogInterface;->dismiss()V\n"
                + "    return-void\n"
                + ".end method\n";
    }
}
