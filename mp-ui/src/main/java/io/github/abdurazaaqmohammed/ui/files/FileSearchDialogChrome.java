package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Parcelable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.views.DialogScrollView;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.files.ContentHit;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.NameMatchMode;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SearchCriteria;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SizePreset;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.TimePreset;
import io.github.abdurazaaqmohammed.domain.files.SizeFilter;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.files.FileGlobRules;
import io.github.abdurazaaqmohammed.domain.files.SizeUnit;
import io.github.abdurazaaqmohammed.domain.files.SizeUnitRules;
import io.github.abdurazaaqmohammed.domain.files.SearchHistoryRules;

/** Shared chrome helpers for the search dialogs: input rows, insets, width. */
class FileSearchDialogChrome {

    private final FileSearchController ctrl;

    FileSearchDialogChrome(FileSearchController ctrl) {
        this.ctrl = ctrl;
    }

    static String formatAdvancedToggleLabel(String label, boolean expanded) {
        String base = label == null ? "" : label;
        return base + (expanded ? " ▲" : " ▼");
    }

    static void bindCompactInputRow(View row, EditText input, View clearButton) {
        if (input == null) return;
        if (row != null) {
            row.setActivated(input.hasFocus());
            input.setOnFocusChangeListener((v, hasFocus) -> row.setActivated(hasFocus));
        }
        if (clearButton != null) {
            clearButton.setVisibility(input.length() > 0 ? View.VISIBLE : View.GONE);
            clearButton.setOnClickListener(v -> {
                input.setText("");
                input.setError(null);
                input.requestFocus();
            });
            input.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    clearButton.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                }
            });
        }
    }

    void trimSearchDialogVerticalInsets(AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        View decor = dialog.getWindow().getDecorView();
        Drawable bg = decor.getBackground();
        if (!(bg instanceof InsetDrawable inset) || inset.getDrawable() == null) return;
        Rect padding = new Rect();
        inset.getPadding(padding);
        int maxVertical = ctrl.dp(6);
        if (padding.top <= maxVertical && padding.bottom <= maxVertical) return;
        dialog.getWindow().setBackgroundDrawable(new InsetDrawable(
                inset.getDrawable(),
                padding.left,
                Math.min(padding.top, maxVertical),
                padding.right,
                Math.min(padding.bottom, maxVertical)));
    }

    void applySearchDialogWidth(AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        int screenWidth = ctrl.activity.getResources().getDisplayMetrics().widthPixels;
        int width = Math.min(ctrl.dp(560), Math.round(screenWidth * 0.94f));
        dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
