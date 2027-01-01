package io.github.abdurazaaqmohammed.ui.apk.privacy;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.color.MaterialColors;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.codehasan.colorpicker.extensions.Extensions;

public final class PrivacyAuditOps {
    private PrivacyAuditOps() {}

    public static void feedback(ReHost activity, CharSequence message) {
        if (activity == null) return;
        android.app.Activity host = (android.app.Activity) activity.context();
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    public static void feedback(ReHost activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.context().getString(resId));
    }

    public static CharSequence createModeSpan(String title, String desc) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(title);
        sb.setSpan(AppFont.boldSpan(), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("\n");
        int descStart = sb.length();
        sb.append(desc);
        sb.setSpan(new RelativeSizeSpan(0.85f), descStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    public static boolean isStaticExcisable(DetectedThreat t) {
        if (t == null || t.requiresRoot) return false;
        // Audit-only findings (e.g. tracker SDK classes) are listed but never selectable.
        if (t.excisionType == DetectedThreat.ExcisionType.AUDIT_ONLY
                || t.excisionType == DetectedThreat.ExcisionType.MANIFEST_STRIP) return false;
        if (t.title == null) return false;
        return t.finding == null || !t.finding.auditOnly;
    }

    public static boolean hasAnyExcisable(List<DetectedThreat> threats) {
        for (DetectedThreat t : threats) {
            if (isStaticExcisable(t)) return true;
        }
        return false;
    }

    public static boolean hasAnySelected(List<DetectedThreat> threats) {
        for (DetectedThreat t : threats) {
            if (isStaticExcisable(t) && t.selectedForExcision) return true;
        }
        return false;
    }

    public static View createDivider(Context context) {
        View v = new View(context);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Extensions.dp2px(context, 1)));
        v.setBackgroundColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutlineVariant, 0x33888888));
        int m = Extensions.dp2px(context, 8);
        ((LinearLayout.LayoutParams) v.getLayoutParams()).setMargins(0, m, 0, m);
        return v;
    }
}