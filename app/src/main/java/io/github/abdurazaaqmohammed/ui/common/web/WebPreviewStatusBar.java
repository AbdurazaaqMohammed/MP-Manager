package io.github.abdurazaaqmohammed.ui.common.web;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Shows load failures without blocking the rendered page. It keeps a short
 * summary of failed resources and offers one retry action.
 */
public final class WebPreviewStatusBar {

    private static final int MAX_HOSTS = 4;

    private final Context context;
    private final LinearLayout row;
    private final TextView message;
    private final Set<String> failedHosts = new LinkedHashSet<>();
    private int failedResources;
    private boolean mainFrameFailed;
    private String mainFrameReason;
    private boolean sslFailed;

    public WebPreviewStatusBar(Context context, Runnable retryAction) {
        this.context = context;
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = context.getResources().getDimensionPixelSize(R.dimen.mp_space_sm);
        row.setPadding(pad, pad, pad, pad);
        row.setBackgroundColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurfaceContainer, 0xFFEEEEEE));
        message = new TextView(context);
        message.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        message.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, 0xFF000000));
        message.setTextSize(13f);
        message.setMaxLines(3);
        message.setEllipsize(TextUtils.TruncateAt.END);
        AppFont.applyTo(message);
        row.addView(message);
        MaterialButton retry = UiButtons.create(context, R.string.tool_retry,
                UiButtons.Variant.TEXT);
        retry.setOnClickListener(v -> {
            reset();
            if (retryAction != null) retryAction.run();
        });
        row.addView(retry);
        row.setVisibility(View.GONE);
    }

    public View getView() {
        return row;
    }

    public void reset() {
        failedResources = 0;
        failedHosts.clear();
        mainFrameFailed = false;
        mainFrameReason = null;
        sslFailed = false;
        row.setVisibility(View.GONE);
    }

    public void recordResourceError(String url, String reason, boolean mainFrame) {
        if (mainFrame) {
            mainFrameFailed = true;
            mainFrameReason = reason;
        } else {
            failedResources++;
            String host = hostOf(url);
            if (host != null && failedHosts.size() < MAX_HOSTS) failedHosts.add(host);
        }
        update();
    }

    public void recordHttpError(int statusCode, String url, boolean mainFrame) {
        if (statusCode < 400) return;
        if (mainFrame) {
            mainFrameFailed = true;
            mainFrameReason = "HTTP " + statusCode;
        } else {
            failedResources++;
            String host = hostOf(url);
            if (host != null && failedHosts.size() < MAX_HOSTS) failedHosts.add(host);
        }
        update();
    }

    public void recordSslError(String url, boolean mainFrame) {
        sslFailed = true;
        if (mainFrame) {
            mainFrameFailed = true;
            mainFrameReason = context.getString(R.string.web_ssl_error);
        } else {
            failedResources++;
        }
        update();
    }

    private void update() {
        if (mainFrameFailed) {
            String detail = mainFrameReason == null || mainFrameReason.trim().isEmpty()
                    ? "" : ": " + mainFrameReason.trim();
            message.setText(context.getString(R.string.cannot_open_item) + detail
                    + "\n" + context.getString(R.string.web_retry_hint));
        } else if (failedResources > 0) {
            String text = context.getString(R.string.web_resources_load_failed, failedResources);
            if (!failedHosts.isEmpty()) {
                text += " (" + TextUtils.join(", ", failedHosts) + ")";
            }
            if (sslFailed) text += "\n" + context.getString(R.string.web_ssl_error);
            message.setText(text);
        } else {
            row.setVisibility(View.GONE);
            return;
        }
        row.setVisibility(View.VISIBLE);
    }

    private static String hostOf(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            String host = URI.create(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            return null;
        }
    }
}
