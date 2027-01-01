# ApkOverlayTools — 1052L  (sha 5c290a42361f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkOverlayTools.java` · 成员 83 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 93-93 | package | `boolean uiAlive(...)` |  |
| 94-94 | package | `android.os.Handler mainHandler(...)` |  |
| 95-95 | package | `Context hostContext(...)` |  |
| 96-96 | package | `android.content.res.Resources rss(...)` |  |
| 97-97 | package | `void feedback(...)` |  |
| 98-98 | package | `void refreshAllPanes(...)` |  |
| 99-99 | package | `void startActivityForResult(...)` |  |
| 100-100 | package | `void setImagePickCallback(...)` |  |
| 103-103 | package | `Host host(...)` |  |
| 104-104 | private | `final DialogUtil dialogUtil(...)` |  |
| 105-105 | private | `final UIHelper uiHelper(...)` |  |
| 106-106 | private | `final boolean pane1(...)` |  |
| 108-115 | package | `public ApkOverlayTools(...)` |  |
| 117-119 | package | `int dp(...)` |  |
| 121-124 | package | `void feedback(...)` |  |
| 126-126 | package | `void feedback(...)` |  |
| 128-128 | package | `ImageView overlayImagePreviewView(...)` |  |
| 129-129 | package | `String overlayImageBase64(...)` |  |
| 130-130 | package | `String overlayVideoPath(...)` |  |
| 131-131 | package | `String overlayAudioPath(...)` |  |
| 132-132 | package | `OverlayForm activeOverlayForm(...)` |  |
| 133-133 | private | `Runnable activeAdvRender(...)` |  |
| 134-134 | package | `OverlayOptions.AdvWidget styleClipboard(...)` |  |
| 136-136 | private | `final ApkOverlayFontOps fontOps(...)` |  |
| 138-138 | package | `ApkOverlayFormatOps formatOps(...)` |  |
| 140-140 | private | `final ApkOverlayStyleOps styleOps(...)` |  |
| 142-142 | private | `final ApkOverlayImageOps imageOps(...)` |  |
| 144-144 | private | `final ApkOverlayMediaOps mediaOps(...)` |  |
| 146-146 | private | `final ApkOverlayOptionsOps optionsOps(...)` |  |
| 148-150 | package | `void renderAdvSafe(...)` |  |
| 152-155 | package | `int imagePlaceholderColor(...)` |  |
| 157-194 | public | `void showAddToastDialog(...)` |  |
| 196-198 | package | `String textOf(...)` |  |
| 202-204 | private | `OverlayOptions.DialogOptions collectDialog(...)` |  |
| 206-209 | private | `OverlayOptions.DialogOptions collectAdvanced(...)` |  |
| 211-213 | private | `boolean isActionOpenUrl(...)` |  |
| 215-217 | private | `OverlayOptions.ToastOptions collectToast(...)` |  |
| 219-222 | private | `void applyAdvanced(...)` |  |
| 224-226 | private | `void applyToast(...)` |  |
| 228-230 | private | `void applyDialog(...)` |  |
| 232-234 | private | `void refreshProfiles(...)` |  |
| 236-238 | private | `static void setText(...)` |  |
| 240-242 | package | `void applyProtectionUi(...)` |  |
| 244-246 | private | `OverlayForm fillForm(...)` |  |
| 248-250 | package | `void attachFormatMenu(...)` |  |
| 252-254 | package | `void syncMediaUi(...)` |  |
| 256-258 | package | `void syncAudioUi(...)` |  |
| 260-262 | package | `void stopAudioPreview(...)` |  |
| 264-266 | package | `void toggleAudioPreview(...)` |  |
| 268-270 | package | `void updatePreviewImage(...)` |  |
| 272-274 | private | `void setupStyleControls(...)` |  |
| 276-278 | package | `void refreshStyleLabels(...)` |  |
| 280-282 | private | `void updateStylePreview(...)` |  |
| 284-287 | package | `GradientDrawable buildButtonDrawable(...)` |  |
| 289-291 | package | `String shortHex(...)` |  |
| 293-295 | package | `float parseFloatSafe(...)` |  |
| 297-299 | package | `int parseIntSafe(...)` |  |
| 301-303 | package | `CharSequence displayText(...)` |  |
| 305-308 | package | `int[] snapWidget(...)` |  |
| 310-312 | package | `void pickImage(...)` |  |
| 314-314 | package | `void refreshFontLabels(...)` |  |
| 316-316 | package | `void refreshAdvFontLabels(...)` |  |
| 318-318 | private | `static Typeface loadTypeface(...)` |  |
| 320-320 | package | `String widgetFontLabel(...)` |  |
| 322-325 | private | `void showFontPickerDialog(...)` |  |
| 327-327 | package | `void showFontPicker(...)` |  |
| 329-329 | private | `void pickAudioFile(...)` |  |
| 331-331 | private | `void pickVideoFile(...)` |  |
| 333-333 | package | `void applyWidgetTypeface(...)` |  |
| 335-854 | private | `void showToastMessageDialog(...)` |  |
| 856-860 | private | `void syncUrlBox(...)` |  |
| 862-867 | package | `void syncUrlBoxes(...)` |  |
| 869-876 | private | `void bindUrlVisibility(...)` |  |
| 878-892 | package | `String actionUrl(...)` |  |
| 894-896 | package | `void addFormatRow(...)` |  |
| 898-900 | package | `void showColorWheel(...)` |  |
| 902-904 | package | `void showColorWheelDialog(...)` |  |
| 906-908 | package | `int clampOffset(...)` |  |
| 910-914 | private | `void runAddToast(...)` |  |
| 916-968 | private | `void runAddOverlay(...)` |  |
| 970-998 | public | `void showRemoveAllToastsDialog(...)` |  |
| 1000-1048 | private | `void runRemoveAllToasts(...)` |  |
| 1049-1051 | public | `String getPackageNameFromApk(...)` |  |
