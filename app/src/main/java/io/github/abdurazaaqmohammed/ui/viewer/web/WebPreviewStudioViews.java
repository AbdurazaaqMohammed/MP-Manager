package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.color.MaterialColors;

import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Programmatic view builders for the Web Preview Studio header.
 *
 * <p>The activity binds a {@code ListPageScaffold} and no longer inflates an
 * XML page layout. These builders own the dashboard chrome above the library
 * list: the intro hint, the section headers, and the 2x2 studio tool grid.
 * Every member is static and works only on its parameters.</p>
 */
final class WebPreviewStudioViews {

    /** Per tool: icon drawable, title string, subtitle string, card id. */
    private static final int[][] TOOLS = {
            {R.drawable.ic_refresh, R.string.tool_web_live_reload_title,
                    R.string.tool_web_live_reload_subtitle, R.id.card_tool_live_reload},
            {R.drawable.ic_web_devices_24, R.string.tool_web_responsive_title,
                    R.string.tool_web_responsive_subtitle, R.id.card_tool_responsive},
            {R.drawable.terminal_24px, R.string.tool_web_console_title,
                    R.string.tool_web_console_subtitle, R.id.card_tool_js_console},
            {R.drawable.ic_globe_transparent_interior, R.string.tool_web_project_preview_title,
                    R.string.tool_web_project_preview_subtitle, R.id.card_tool_project_preview},
    };
    private static final WebPreviewManager.ToolTarget[] TOOL_TARGETS = {
            WebPreviewManager.ToolTarget.LIVE_RELOAD,
            WebPreviewManager.ToolTarget.RESPONSIVE_INSPECTOR,
            WebPreviewManager.ToolTarget.JS_CONSOLE,
            WebPreviewManager.ToolTarget.PROJECT_PREVIEW,
    };

    private WebPreviewStudioViews() {
    }

    /** Full-width, wrap-height layout params for header children. */
    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** The intro paragraph under the toolbar. */
    static TextView hint(Context context) {
        TextView hint = new TextView(context);
        hint.setText(R.string.web_preview_studio_hint);
        TextViewCompat.setTextAppearance(hint, R.style.TextAppearance_MPManager_BodyMedium);
        hint.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF000000));
        int pad = UiButtons.dp(context, 20);
        hint.setPaddingRelative(pad, 0, pad, UiButtons.dp(context, 12));
        return hint;
    }

    /** A colored section label such as "Studio Tools" or "Recent Previews". */
    static TextView sectionHeader(Context context, @StringRes int textRes) {
        TextView tv = new TextView(context);
        tv.setText(textRes);
        TextViewCompat.setTextAppearance(tv, R.style.TextAppearance_MPManager_SectionHeader);
        tv.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32));
        int pad = UiButtons.dimen(context, R.dimen.mp_space_md);
        tv.setPaddingRelative(pad, pad, pad, UiButtons.dimen(context, R.dimen.mp_space_xs));
        return tv;
    }

    /**
     * Builds the 2x2 tool grid in the header. The caller binds the globe badge
     * afterwards by icon id. Each click runs the launcher, which resolves the
     * initial project at click time, exactly like the old card listeners.
     */
    static void addToolGrid(LinearLayout header, Context context,
            Consumer<WebPreviewManager.ToolTarget> launcher) {
        LayoutInflater inflater = LayoutInflater.from(context);
        int rowPad = UiButtons.dp(context, 10);
        LinearLayout row = null;
        for (int i = 0; i < TOOLS.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPaddingRelative(rowPad, 0, rowPad, 0);
                header.addView(row, matchWrap());
            }
            View card = inflater.inflate(R.layout.item_tool_grid, row, false);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
            lp.width = 0;
            lp.weight = 1f;
            card.setLayoutParams(lp);
            card.setId(TOOLS[i][3]);
            ImageView icon = card.findViewById(R.id.tool_icon);
            icon.setImageResource(TOOLS[i][0]);
            ((TextView) card.findViewById(R.id.tool_title)).setText(TOOLS[i][1]);
            ((TextView) card.findViewById(R.id.tool_subtitle)).setText(TOOLS[i][2]);
            final WebPreviewManager.ToolTarget target = TOOL_TARGETS[i];
            card.setOnClickListener(v -> launcher.accept(target));
            row.addView(card);
            if (i == 3) {
                icon.setId(R.id.icon_tool_project_preview);
            }
        }
    }
}