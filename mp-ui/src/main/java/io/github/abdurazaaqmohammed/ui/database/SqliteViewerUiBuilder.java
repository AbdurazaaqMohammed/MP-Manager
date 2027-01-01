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

/** UI construction for the sqlite viewer (pass 3 part 1). */
final class SqliteViewerUiBuilder {

    private SqliteViewerUiBuilder() {
    }

    static View buildUi(SqliteViewerActivity host) {
        int surface = host.color(com.google.android.material.R.attr.colorSurface, 0xFF1E1E1E);
        int textColor = host.color(android.R.attr.textColorPrimary, Color.WHITE);
        int outline = host.color(com.google.android.material.R.attr.colorOutline, 0x33FFFFFF);

        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);

        host.toolbar = new MaterialToolbar(host);
        host.toolbar.setTitle(SqliteViewerUiBuilder.safeName(host));
        host.toolbar.setSubtitle(SqliteViewerUiBuilder.parentPath(host));
        for (int i = 0; i < host.toolbar.getChildCount(); i++) {
            if (host.toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        host.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        host.toolbar.setNavigationOnClickListener(v -> host.attemptFinish());
        root.addView(host.toolbar, host.matchWrap());

        host.tabLayout = new TabLayout(host);
        host.tabLayout.setTabMode(TabLayout.MODE_FIXED);
        host.tabLayout.setTabGravity(TabLayout.GRAVITY_FILL);
        host.tabLayout.addTab(host.tabLayout.newTab().setText(R.string.sqlite_tab_data));
        host.tabLayout.addTab(host.tabLayout.newTab().setText(R.string.sqlite_tab_structure));
        host.tabLayout.addTab(host.tabLayout.newTab().setText(R.string.sqlite_tab_info));
        applyFontToTabTexts(host.tabLayout);
        host.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                host.showTab(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        root.addView(host.tabLayout, host.matchWrap());

        FrameLayout pages = new FrameLayout(host);
        root.addView(pages, new LinearLayout.LayoutParams(host.match(), 0, 1f));

        host.dataPage = new LinearLayout(host);
        host.dataPage.setOrientation(LinearLayout.VERTICAL);
        pages.addView(host.dataPage, host.matchMatch());

        host.structurePage = buildStructurePage(host);
        host.structurePage.setVisibility(View.GONE);
        pages.addView(host.structurePage, host.matchMatch());

        host.infoPage = SqliteViewerInfoTab.buildInfoPage(host);
        host.infoPage.setVisibility(View.GONE);
        pages.addView(host.infoPage, host.matchMatch());

        LinearLayout controls = new LinearLayout(host);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(host.dp(16), host.dp(10), host.dp(16), host.dp(4));

        LinearLayout pickerRow = new LinearLayout(host);
        pickerRow.setOrientation(LinearLayout.HORIZONTAL);
        pickerRow.setGravity(Gravity.CENTER_VERTICAL);

        boolean narrow = host.getResources().getConfiguration().screenWidthDp < 400;
        LinearLayout iconRow = pickerRow;
        if (narrow) {
            pickerRow.setOrientation(LinearLayout.VERTICAL);
            iconRow = new LinearLayout(host);
            iconRow.setOrientation(LinearLayout.HORIZONTAL);
            iconRow.setGravity(Gravity.END);
        }

        host.tableButton = UiButtons.create(host, host.getString(R.string.sqlite_choose_table),
                R.drawable.ic_database_24px, UiButtons.Variant.TONAL);
        AppFont.applyTo(host.tableButton);
        host.tableButton.setMinHeight(host.dp(48));
        host.tableButton.setMinimumHeight(host.dp(48));
        host.tableButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        host.tableButton.setOnClickListener(v -> SqliteViewerCellOps.showTablePicker(host));
        if (narrow) {
            LinearLayout.LayoutParams tableLp = new LinearLayout.LayoutParams(host.match(), host.wrap());
            tableLp.bottomMargin = host.dp(8);
            pickerRow.addView(host.tableButton, tableLp);
            pickerRow.addView(iconRow, host.matchWrap());
        } else {
            LinearLayout.LayoutParams tableLp = new LinearLayout.LayoutParams(0, host.wrap(), 1f);
            tableLp.rightMargin = host.dp(8);
            pickerRow.addView(host.tableButton, tableLp);
        }

        host.schemaButton = UiButtons.createIcon(host, R.drawable.ic_database_24px, R.string.sqlite_schema);
        host.schemaButton.setOnClickListener(v -> SqliteViewerLaunch.showSchema(host));
        iconRow.addView(host.schemaButton);

        host.consoleButton = UiButtons.createIcon(host, R.drawable.code_24px, R.string.sqlite_sql);
        host.consoleButton.setOnClickListener(v -> SqliteViewerLaunch.openConsole(host));
        LinearLayout.LayoutParams consoleLp = new LinearLayout.LayoutParams(host.wrap(), host.wrap());
        consoleLp.leftMargin = host.dp(8);
        iconRow.addView(host.consoleButton, consoleLp);

        host.toolsButton = UiButtons.createIcon(host, R.drawable.baseline_more_vert_24,
                R.string.sqlite_tools);
        host.toolsButton.setOnClickListener(v -> SqliteViewerTools.showTools(host));
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(host.wrap(), host.wrap());
        toolsLp.leftMargin = host.dp(8);
        iconRow.addView(host.toolsButton, toolsLp);

        controls.addView(pickerRow, host.matchWrap());

        host.searchLayout = MpFields.outlinedText(host,
                host.getString(R.string.sqlite_search_hint), null, false);
        host.searchLayout.setStartIconDrawable(R.drawable.search_24px);
        host.searchLayout.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        host.searchLayout.setEndIconContentDescription(host.getString(R.string.sqlite_search_hint));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(host.match(), host.wrap());
        searchLp.topMargin = host.dp(10);
        controls.addView(host.searchLayout, searchLp);

        host.searchInput = (TextInputEditText) host.searchLayout.getEditText();
        host.searchInput.setSingleLine(true);
        host.searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        host.searchInput.setText(host.restoreFilter);
        host.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                host.scheduleSearch(s.toString());
            }
        });

        host.dataPage.addView(controls, host.matchWrap());

        host.progress = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        host.progress.setIndeterminate(true);
        host.progress.setVisibility(View.GONE);
        host.dataPage.addView(host.progress, new LinearLayout.LayoutParams(host.match(), host.dp(3)));

        host.infoView = new TextView(host);
        AppFont.applyTo(host.infoView);
        host.infoView.setPadding(host.dp(16), host.dp(6), host.dp(16), 0);
        host.infoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        host.infoView.setTextColor(textColor);
        host.infoView.setAlpha(0.72f);
        host.dataPage.addView(host.infoView, host.matchWrap());

        host.readonlyView = new TextView(host);
        AppFont.applyTo(host.readonlyView);
        host.readonlyView.setPadding(host.dp(16), host.dp(4), host.dp(16), 0);
        host.readonlyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        host.readonlyView.setText(R.string.sqlite_read_only_notice);
        host.readonlyView.setTextColor(host.color(com.google.android.material.R.attr.colorError, 0xFFB3261E));
        host.readonlyView.setVisibility(View.GONE);
        host.dataPage.addView(host.readonlyView, host.matchWrap());

        MaterialCardView card = new MaterialCardView(host);
        card.setRadius(host.dp(18));
        card.setCardElevation(0f);
        card.setStrokeWidth(host.dp(1));
        card.setStrokeColor(ColorUtils.setAlphaComponent(outline, 90));
        card.setCardBackgroundColor(surface);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(host.match(), 0, 1f);
        cardLp.setMargins(host.dp(16), host.dp(8), host.dp(16), host.dp(4));
        host.dataPage.addView(card, cardLp);

        LinearLayout cardBody = new LinearLayout(host);
        cardBody.setOrientation(LinearLayout.VERTICAL);
        card.addView(cardBody, host.matchMatch());

        host.headerScroll = new HorizontalScrollView(host);
        host.headerScroll.setHorizontalScrollBarEnabled(false);
        host.headerScroll.setFillViewport(false);
        host.headerTable = new TableLayout(host);
        host.headerScroll.addView(host.headerTable, host.wrapWrap());
        cardBody.addView(host.headerScroll, host.matchWrap());

        View divider = new View(host);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(outline, 120));
        cardBody.addView(divider, new LinearLayout.LayoutParams(host.match(), host.dp(1)));

        FrameLayout frame = new FrameLayout(host);
        cardBody.addView(frame, new LinearLayout.LayoutParams(host.match(), 0, 1f));

        host.dataScroll = new HorizontalScrollView(host);
        host.dataScroll.setHorizontalScrollBarEnabled(false);
        host.dataScroll.setFillViewport(false);
        host.dataVertical = new ScrollView(host);
        host.dataVertical.setFillViewport(false);
        host.dataTable = new TableLayout(host);
        host.dataVertical.addView(host.dataTable, host.wrapWrap());
        host.dataScroll.addView(host.dataVertical, new FrameLayout.LayoutParams(host.wrap(), host.match()));
        frame.addView(host.dataScroll, host.matchMatch());

        host.emptyView = new TextView(host);
        AppFont.applyTo(host.emptyView);
        host.emptyView.setGravity(Gravity.CENTER);
        host.emptyView.setPadding(host.dp(24), host.dp(24), host.dp(24), host.dp(24));
        host.emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        host.emptyView.setTextColor(textColor);
        host.emptyView.setAlpha(0.7f);
        host.emptyView.setVisibility(View.GONE);
        frame.addView(host.emptyView, host.matchMatch());

        wireScrollSync(host);

        LinearLayout bottom = new LinearLayout(host);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(host.dp(12), host.dp(6), host.dp(12), host.dp(6));

        host.previousButton = UiButtons.createIcon(host, R.drawable.keyboard_double_arrow_left_24px,
                R.string.previous);
        host.previousButton.setOnClickListener(v -> {
            if (!host.busy && host.page != null && host.pageIndex > 0) {
                host.pageIndex--;
                SqliteViewerPageOps.loadPage(host);
            }
        });
        bottom.addView(host.previousButton);

        host.pageView = new TextView(host);
        host.pageView.setGravity(Gravity.CENTER);
        host.pageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        host.pageView.setTypeface(Typeface.MONOSPACE);
        host.pageView.setMinimumHeight(host.dp(48));
        host.pageView.setText(host.getString(R.string.sqlite_page_info, 0, 0));
        host.pageView.setClickable(true);
        host.pageView.setOnClickListener(v -> SqliteViewerTools.choosePageSize(host));
        host.pageView.setContentDescription(host.getString(R.string.sqlite_page_size_title));
        bottom.addView(host.pageView, new LinearLayout.LayoutParams(host.dp(64), host.wrap()));

        host.nextButton = UiButtons.createIcon(host, R.drawable.keyboard_double_arrow_right_24px,
                R.string.next);
        host.nextButton.setOnClickListener(v -> {
            if (!host.busy && host.page != null && host.pageIndex + 1 < host.page.pageCount) {
                host.pageIndex++;
                SqliteViewerPageOps.loadPage(host);
            }
        });
        bottom.addView(host.nextButton);

        View spacer = new View(host);
        bottom.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        host.addButton = UiButtons.createIcon(host, R.drawable.add_24px, R.string.sqlite_add_row);
        host.addButton.setOnClickListener(v -> host.showRowForm(null, null, null));
        bottom.addView(host.addButton);

        host.saveButton = UiButtons.create(host, host.getString(R.string.save),
                R.drawable.save_24px, UiButtons.Variant.PRIMARY);
        AppFont.applyTo(host.saveButton);
        host.saveButton.setMinHeight(host.dp(48));
        host.saveButton.setMinimumHeight(host.dp(48));
        if (narrow) {
            host.saveButton.setText(null);
            host.saveButton.setContentDescription(host.getString(R.string.save));
            host.saveButton.setIconPadding(0);
        }
        host.saveButton.setOnClickListener(v -> SqliteViewerSaveFlow.saveDatabase(host, false));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(host.wrap(), host.wrap());
        saveLp.leftMargin = host.dp(8);
        bottom.addView(host.saveButton, saveLp);

        host.dataPage.addView(bottom, host.matchWrap());

        host.updateSaveState();
        return root;
    }

    static void applyFontToTabTexts(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView text) AppFont.applyTo(text);
            if (child instanceof ViewGroup group) applyFontToTabTexts(group);
        }
    }

    AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        return DialogUtil.showStyled(builder);
    }

    /** Data / Structure / Info switch; only one page is attached at a time. */
    static ScrollView buildStructurePage(SqliteViewerActivity host) {
        ScrollView scroll = new ScrollView(host);
        host.structureBody = new LinearLayout(host);
        host.structureBody.setOrientation(LinearLayout.VERTICAL);
        host.structureBody.setPadding(host.dp(16), host.dp(12), host.dp(16), host.dp(24));
        scroll.addView(host.structureBody, host.matchWrap());
        return scroll;
    }

    static void wireScrollSync(SqliteViewerActivity host) {
        host.headerScroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (host.syncingScroll) return;
            host.syncingScroll = true;
            host.dataScroll.scrollTo(x, 0);
            host.syncingScroll = false;
        });
        host.dataScroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (host.syncingScroll) return;
            host.syncingScroll = true;
            host.headerScroll.scrollTo(x, 0);
            host.syncingScroll = false;
        });
    }

    // --------------------------------------------------------------- loading

    static Field field(Context context, String hint, String value, boolean multiline) {
        Field field = new Field();
        field.layout = MpFields.outlinedText(context,
                hint.isEmpty() ? null : hint, null, multiline);
        field.input = (TextInputEditText) field.layout.getEditText();
        field.input.setText(value);
        field.input.setSingleLine(!multiline);
        if (multiline) field.input.setMinLines(2);
        return field;
    }

    static String safeName(SqliteViewerActivity host) {
        String path = host.originalPath != null ? host.originalPath : host.dbPath;
        if (path == null) return "database";
        String name = new File(path).getName();
        return name.isEmpty() ? path : name;
    }

    static String parentPath(SqliteViewerActivity host) {
        String path = host.originalPath != null ? host.originalPath : host.dbPath;
        if (path == null) return "";
        File parent = new File(path).getParentFile();
        return parent == null ? path : parent.getAbsolutePath();
    }

    static final class Field {
        TextInputLayout layout;
        TextInputEditText input;
    }

    static final class FormField {
        final SqliteEditor.Column column;
        final Field field;
        final MaterialCheckBox nullBox;
        final boolean blob;

        FormField(SqliteEditor.Column column, Field field, MaterialCheckBox nullBox, boolean blob) {
            this.column = column;
            this.field = field;
            this.nullBox = nullBox;
            this.blob = blob;
        }
    }
}
