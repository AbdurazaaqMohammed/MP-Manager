/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024-26, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */


package io.github.abdurazaaqmohammed.ui.editor.dex.activity;


import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.coordinatorlayout.widget.CoordinatorLayout;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.noties.markwon.Markwon;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/*
Author @developer-krushna
Code fixed comments by ChatGPT
*/

public class AIOverViewActivity extends BaseActivity {
    private static final long DOUBLE_PRESS_INTERVAL = 2000;
    private AppBarLayout appBarLayout;
    private CoordinatorLayout coordinatorLayout;
    private Toolbar toolbar;
    private TextView markdownText;
    private ScrollView scrollView;
    private String smaliCode = "";
    private String GEMINI_API_KEY = "";
    private String GEMINI_MODEL = "gemini-3.5-flash-lite";
    private volatile ProgressManager progressDialog;
    private volatile Call activeCall;
    private final String DefaultMsg = "Analyze this Smali method and explain the register usage:\n\nMethod:\n";
    private long lastBackPressTime = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ai_overview_activity);
        initialize(savedInstanceState);
        initializeLogic();

    }

    private void initialize(Bundle savedInstanceState) {
        appBarLayout = findViewById(R.id._app_bar);
        coordinatorLayout = findViewById(R.id._coordinator);
        toolbar = findViewById(R.id._toolbar);
        setSupportActionBar(toolbar);

        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setHomeButtonEnabled(true);

        toolbar.setNavigationOnClickListener(view -> onBackPressed());

        markdownText = findViewById(R.id.markdownText);
        scrollView = findViewById(R.id.scrollView);
    }

    private void initializeLogic() {
        setTitle(R.string.ai_explanation);
        markdownText.setTextIsSelectable(true);
        smaliCode = getIntent().getStringExtra("smali");
        GEMINI_API_KEY = SettingsFragment.getChatGptApiKey(this);
        GEMINI_MODEL = SettingsFragment.getGeminiModel(this);
        markdownText.setTextColor(MaterialColors.getColor(markdownText,
                com.google.android.material.R.attr.colorOnSurface));
        if (TextUtils.isEmpty(GEMINI_API_KEY)) {
            Intent settingsIntent = new Intent(AIOverViewActivity.this, EditorSettingsActivity.class);
            settingsIntent.putExtra("from_dex", true);
            startActivity(settingsIntent);
            return;
        }
        if (ServiceLocator.get().uiStore().open("editor_prefs").getBoolean("ai_disclaimer_accepted", false)) {
            runAiRequest();
        } else {
            showAiDisclaimerDialog();
        }
    }

    private void runAiRequest() {
        boolean allowEditPrompt = SettingsFragment.shouldEditAiPrompt(this);
        if (allowEditPrompt) {
            showPromptEditorDialog();
        } else {
            startAnalysis(DefaultMsg + smaliCode);
        }
    }

    private void showAiDisclaimerDialog() {
        AlertDialog disclaimerDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.ai_usage_disclaimer)
                .setMessage(R.string.ai_warning)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                .setPositiveButton(R.string.agree, (dialog, which) -> {
                    ServiceLocator.get().uiStore().open("editor_prefs").edit().putBoolean("ai_disclaimer_accepted", true).apply();
                    runAiRequest();
                }));
        applyChrome(disclaimerDialog);
    }

    private void showPromptEditorDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout boxed = MpFields.outlinedText(dialogContext, null,
                "Enter your custom prompt", true);
        final EditText input = boxed.getEditText();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        AppFont.applyTo(input);

        android.widget.LinearLayout container = new android.widget.LinearLayout(dialogContext);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(padding, padding, padding, padding);
        container.addView(boxed, new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle("Edit Prompt")
                .setView(container)
                .setPositiveButton(android.R.string.ok, (dialogInterface, i) -> {
                    String customPrompt = input.getText().toString().trim();
                    if (customPrompt.isEmpty()) {
                        customPrompt = DefaultMsg + smaliCode;
                    } else {
                        customPrompt = customPrompt + "\n" + smaliCode;
                    }
                    startAnalysis(customPrompt);
                })
                .setNegativeButton(android.R.string.cancel, (dialogInterface, i) -> finish()));
        applyChrome(dialog);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    @SuppressLint("SetTextI18n")
    private void startAnalysis(String prompt) {
        if (Build.VERSION.SDK_INT < 20) return;
        progressDialogShow(true);
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();

        try {
            // Build the request JSON
            JSONObject requestBody = new JSONObject();
            JSONArray contents = new JSONArray();
            JSONObject content = new JSONObject();
            JSONArray parts = new JSONArray();
            JSONObject part = new JSONObject();

            part.put("text", prompt);
            parts.put(part);
            content.put("parts", parts);
            contents.put(content);
            requestBody.put("contents", contents);

            Request request = new Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/" + GEMINI_MODEL + ":generateContent?key=" + GEMINI_API_KEY)
                    .post(RequestBody.create(MediaType.parse("application/json"), requestBody.toString()))
                    .addHeader("Content-Type", "application/json")
                    .build();

            final Call call = client.newCall(request);
            activeCall = call;
            call.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call c, IOException e) {
                    if (activeCall == c) activeCall = null;
                    progressDialogShow(false);
                    AppExecutors.runOnUiIfAlive(AIOverViewActivity.this, new Runnable() {
                        @SuppressLint("SetTextI18n")
                        @Override
                        public void run() {
                            if (c.isCanceled()) {
                                markdownText.setText(R.string.op_cancelled);
                            } else {
                                markdownText.setText("Network error: " + e.getMessage());
                            }
                        }
                    });
                }

                @Override
                public void onResponse(@NonNull Call c, @NonNull Response response) throws IOException {
                    if (activeCall == c) activeCall = null;
                    try {
                        if (c.isCanceled()) return;
                        String responseBody = response.body() != null ? response.body().string() : "";
                        AppExecutors.runOnUiIfAlive(AIOverViewActivity.this, new Runnable() {
                            @SuppressLint("SetTextI18n")
                            @Override
                            public void run() {
                                try {
                                    JSONObject jsonResponse = new JSONObject(responseBody);
                                    if (jsonResponse.has("candidates")) {
                                        String generatedText = jsonResponse.getJSONArray("candidates")
                                                .getJSONObject(0)
                                                .getJSONObject("content")
                                                .getJSONArray("parts")
                                                .getJSONObject(0)
                                                .getString("text");

                                        renderMarkdown(generatedText);
                                    } else {
                                        markdownText.setText("Error: No candidates in response");
                                    }
                                } catch (Exception e) {
                                    markdownText.setText("Error parsing response");
                                }
                            }
                        });
                    } finally {
                        progressDialogShow(false);
                    }
                }
            });
        } catch (JSONException e) {
            progressDialogShow(false);
            markdownText.setText("Error creating request");
        }
    }

    private void renderMarkdown(String content) {
        Markwon markwon = Markwon.create(AIOverViewActivity.this);
        markwon.setMarkdown(markdownText, content);
    }

    @Override
    public void onBackPressed() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastBackPressTime < DOUBLE_PRESS_INTERVAL) {
            super.onBackPressed();
        } else {
            lastBackPressTime = currentTime;
            MpFeedback.show(this, "Press back again to exit", null);
        }
    }

    @Override
    protected void onDestroy() {
        Call c = activeCall;
        activeCall = null;
        if (c != null) c.cancel();
        progressDialogShow(false);
        super.onDestroy();
    }

    private void progressDialogShow(boolean show) {
        if (show) {
            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            ProgressManager pm = new ProgressManager(this, true)
                    .setText("Generating...")
                    .setCancellable(true)
                    .setHideable(false);
            pm.onCancel(() -> {
                Call c = activeCall;
                activeCall = null;
                if (c != null) c.cancel();
                pm.onFinished();
                pm.dismiss();
            });
            progressDialog = pm;
            pm.show();
        } else if (progressDialog != null) {
            ProgressManager pm = progressDialog;
            progressDialog = null;
            pm.onFinished();
            pm.dismiss();
        }
    }
}
