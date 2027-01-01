package io.github.abdurazaaqmohammed.ui.database;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules;
import io.github.abdurazaaqmohammed.feature.database.DatabaseBackups;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.CsvCodec;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Page;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteFormat;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries;
import io.github.abdurazaaqmohammed.domain.database.SqlQueryRules;

/** Info tab rendering for the sqlite viewer. */
final class SqliteViewerInfoTab {

    private SqliteViewerInfoTab() {
    }

    static ScrollView buildInfoPage(SqliteViewerActivity host) {
        ScrollView scroll = new ScrollView(host);
        host.infoBody = new LinearLayout(host);
        host.infoBody.setOrientation(LinearLayout.VERTICAL);
        host.infoBody.setPadding(host.dp(16), host.dp(12), host.dp(16), host.dp(24));
        scroll.addView(host.infoBody, host.matchWrap());
        return scroll;
    }
    static void renderInfo(SqliteViewerActivity host) {
        if (host.infoBody == null) return;
        SqliteEditor active = host.editor;
        if (active == null) {
            host.infoBody.removeAllViews();
            host.infoBody.addView(host.emptyNote(R.string.sqlite_info_empty));
            return;
        }
        host.infoBody.removeAllViews();
        int textColor = host.color(android.R.attr.textColorPrimary, Color.WHITE);
        int muted = ColorUtils.setAlphaComponent(textColor, 170);

        addInfoRow(host, host.getString(R.string.sqlite_info_file), host.originalPath == null ? host.dbPath : host.originalPath,
                textColor, muted);
        File disk = new File(host.originalPath == null ? host.dbPath : host.originalPath);
        addInfoRow(host, host.getString(R.string.sqlite_info_size),
                SqliteSqlUtils.formatBytes(disk.length()), textColor, muted);
        addInfoRow(host, host.getString(R.string.sqlite_info_tables),
                Integer.toString(host.editor == null ? 0 : host.tableCount), textColor, muted);
        if (host.originalFingerprint != null) {
            addInfoRow(host, host.getString(R.string.sqlite_info_fingerprint),
                    shortFingerprint(host.originalFingerprint), textColor, muted);
        }

        final long token = ++host.infoToken;
        AppExecutors.io().execute(() -> {
            Map<String, String> values;
            try {
                values = active.databaseInfo();
            } catch (Exception e) {
                values = new LinkedHashMap<>();
                values.put("Error", Exceptions.briefMessage(e));
            }
            final Map<String, String> loaded = values;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (token != host.infoToken || host.infoBody == null) return;
                for (Map.Entry<String, String> entry : loaded.entrySet()) {
                    addInfoRow(host, entry.getKey(), entry.getValue(), textColor, muted);
                }
            });
        });
    }

    private static void addInfoRow(SqliteViewerActivity host, String label, String value, int textColor, int muted) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, host.dp(8), 0, host.dp(8));
        TextView name = new TextView(host);
        AppFont.applyTo(name);
        name.setText(label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTextColor(muted);
        row.addView(name, host.matchWrap());
        TextView content = new TextView(host);
        AppFont.applyTo(content);
        content.setText(value);
        content.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        content.setTextColor(textColor);
        content.setTextIsSelectable(true);
        row.addView(content, host.matchWrap());
        host.infoBody.addView(row, host.matchWrap());
        View divider = new View(host);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 24));
        host.infoBody.addView(divider, new LinearLayout.LayoutParams(host.match(), host.dp(1)));
    }

    private static String shortFingerprint(String encoded) {
        int bar = encoded.lastIndexOf('|');
        String digest = bar < 0 ? encoded : encoded.substring(bar + 1);
        return digest.length() > 16 ? digest.substring(0, 16) + "\u2026" : digest;
    }

}
