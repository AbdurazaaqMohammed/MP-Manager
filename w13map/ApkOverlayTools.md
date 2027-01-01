# ApkOverlayTools — 503L  (sha fca1e2cc663c)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkOverlayTools.java` · 成员 86 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 105-105 | package | `UIHelper uiHelper(...)` |  |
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
| 133-133 | package | `Runnable activeAdvRender(...)` |  |
| 134-134 | package | `OverlayOptions.AdvWidget styleClipboard(...)` |  |
| 136-136 | private | `final ApkOverlayFontOps fontOps(...)` |  |
| 138-138 | package | `ApkOverlayFormatOps formatOps(...)` |  |
| 140-140 | private | `final ApkOverlayStyleOps styleOps(...)` |  |
| 142-142 | package | `ApkOverlayImageOps imageOps(...)` |  |
| 144-144 | package | `ApkOverlayMediaOps mediaOps(...)` |  |
| 146-146 | private | `final ApkOverlayToastDialogOps toastDialogOps(...)` |  |
| 148-148 | private | `final ApkOverlayOptionsOps optionsOps(...)` |  |
| 150-152 | package | `void renderAdvSafe(...)` |  |
| 154-157 | package | `int imagePlaceholderColor(...)` |  |
| 159-196 | public | `void showAddToastDialog(...)` |  |
| 198-200 | package | `String textOf(...)` |  |
| 204-206 | package | `OverlayOptions.DialogOptions collectDialog(...)` |  |
| 208-211 | package | `OverlayOptions.DialogOptions collectAdvanced(...)` |  |
| 213-215 | private | `boolean isActionOpenUrl(...)` |  |
| 217-219 | package | `OverlayOptions.ToastOptions collectToast(...)` |  |
| 221-224 | package | `void applyAdvanced(...)` |  |
| 226-228 | package | `void applyToast(...)` |  |
| 230-232 | package | `void applyDialog(...)` |  |
| 234-236 | package | `void refreshProfiles(...)` |  |
| 238-240 | private | `static void setText(...)` |  |
| 242-244 | package | `void applyProtectionUi(...)` |  |
| 246-248 | package | `OverlayForm fillForm(...)` |  |
| 250-252 | package | `void attachFormatMenu(...)` |  |
| 254-256 | package | `void syncMediaUi(...)` |  |
| 258-260 | package | `void syncAudioUi(...)` |  |
| 262-264 | package | `void stopAudioPreview(...)` |  |
| 266-268 | package | `void toggleAudioPreview(...)` |  |
| 270-272 | package | `void updatePreviewImage(...)` |  |
| 274-276 | package | `void setupStyleControls(...)` |  |
| 278-280 | package | `void refreshStyleLabels(...)` |  |
| 282-284 | package | `void updateStylePreview(...)` |  |
| 286-289 | package | `GradientDrawable buildButtonDrawable(...)` |  |
| 291-293 | package | `String shortHex(...)` |  |
| 295-297 | package | `float parseFloatSafe(...)` |  |
| 299-301 | package | `int parseIntSafe(...)` |  |
| 303-305 | package | `CharSequence displayText(...)` |  |
| 307-310 | package | `int[] snapWidget(...)` |  |
| 312-314 | package | `void pickImage(...)` |  |
| 316-316 | package | `void refreshFontLabels(...)` |  |
| 318-318 | package | `void refreshAdvFontLabels(...)` |  |
| 320-320 | package | `Typeface loadTypeface(...)` |  |
| 322-322 | package | `String widgetFontLabel(...)` |  |
| 324-327 | package | `void showFontPickerDialog(...)` |  |
| 329-329 | package | `void showFontPicker(...)` |  |
| 331-331 | package | `void pickAudioFile(...)` |  |
| 333-333 | package | `void pickVideoFile(...)` |  |
| 335-335 | package | `void applyWidgetTypeface(...)` |  |
| 337-339 | private | `void showToastMessageDialog(...)` |  |
| 341-345 | private | `void syncUrlBox(...)` |  |
| 347-352 | package | `void syncUrlBoxes(...)` |  |
| 354-361 | package | `void bindUrlVisibility(...)` |  |
| 363-377 | package | `String actionUrl(...)` |  |
| 379-381 | package | `void addFormatRow(...)` |  |
| 383-385 | package | `void showColorWheel(...)` |  |
| 387-389 | package | `void showColorWheelDialog(...)` |  |
| 391-393 | package | `int clampOffset(...)` |  |
| 395-399 | private | `void runAddToast(...)` |  |
| 402-402 | package | `File run(...)` |  |
| 405-454 | private | `void runOverlayOperation(...)` |  |
| 456-463 | package | `void runAddOverlay(...)` |  |
| 465-468 | private | `void runRemoveAllToasts(...)` |  |
| 470-498 | public | `void showRemoveAllToastsDialog(...)` |  |
| 500-502 | public | `String getPackageNameFromApk(...)` |  |
