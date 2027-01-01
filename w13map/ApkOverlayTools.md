# ApkOverlayTools — 1595L  (sha 13d638b461de)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkOverlayTools.java` · 成员 93 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 128-128 | private | `ImageView overlayImagePreviewView(...)` |  |
| 129-129 | private | `String overlayImageBase64(...)` |  |
| 130-130 | private | `String overlayVideoPath(...)` |  |
| 131-131 | private | `String overlayAudioPath(...)` |  |
| 132-132 | private | `android.media.MediaPlayer audioPreviewPlayer(...)` |  |
| 133-133 | private | `OverlayForm activeOverlayForm(...)` |  |
| 134-134 | private | `Runnable activeAdvRender(...)` |  |
| 135-135 | package | `OverlayOptions.AdvWidget styleClipboard(...)` |  |
| 137-137 | private | `final ApkOverlayFontOps fontOps(...)` |  |
| 139-139 | private | `final ApkOverlayFormatOps formatOps(...)` |  |
| 141-141 | private | `final ApkOverlayStyleOps styleOps(...)` |  |
| 143-145 | package | `void renderAdvSafe(...)` |  |
| 147-150 | package | `int imagePlaceholderColor(...)` |  |
| 153-153 | package | `void onImage(...)` |  |
| 156-156 | private | `ImagePicked pendingImagePick(...)` |  |
| 158-168 | package | `void pickImage(...)` |  |
| 170-176 | private | `void loadOverlayImageV2(...)` |  |
| 178-202 | private | `void decodePickedImage(...)` |  |
| 203-212 | private | `void loadOverlayImage(...)` |  |
| 214-227 | private | `Bitmap decodeSampledBitmap(...)` |  |
| 229-266 | public | `void showAddToastDialog(...)` |  |
| 268-270 | package | `String textOf(...)` |  |
| 272-276 | private | `boolean isActionOpenUrl(...)` |  |
| 278-304 | private | `OverlayOptions.ToastOptions collectToast(...)` |  |
| 306-308 | private | `String selectedHookMethod(...)` |  |
| 310-319 | private | `void applyBehaviorToOptions(...)` |  |
| 321-405 | private | `OverlayOptions.DialogOptions collectDialog(...)` |  |
| 407-453 | private | `OverlayOptions.DialogOptions collectAdvanced(...)` |  |
| 455-479 | private | `void collectStyle(...)` |  |
| 481-496 | private | `void applyAdvanced(...)` |  |
| 498-500 | private | `static void setText(...)` |  |
| 502-504 | private | `static void applyProtectionUi(...)` |  |
| 506-508 | private | `OverlayForm fillForm(...)` |  |
| 510-522 | private | `void applyToast(...)` |  |
| 524-591 | private | `void applyDialog(...)` |  |
| 593-606 | private | `void setupButtonBox(...)` |  |
| 608-617 | private | `void refreshProfiles(...)` |  |
| 620-622 | package | `void attachFormatMenu(...)` |  |
| 624-629 | private | `String formatVideoSummary(...)` |  |
| 631-656 | private | `void syncMediaUi(...)` |  |
| 658-663 | private | `String formatAudioSummary(...)` |  |
| 665-684 | private | `void stopAudioPreview(...)` |  |
| 686-739 | private | `void toggleAudioPreview(...)` |  |
| 741-785 | private | `void syncAudioUi(...)` |  |
| 787-817 | private | `void updatePreviewImage(...)` |  |
| 819-821 | private | `void setupStyleControls(...)` |  |
| 823-825 | private | `void refreshStyleLabels(...)` |  |
| 827-829 | private | `void updateStylePreview(...)` |  |
| 831-834 | package | `GradientDrawable buildButtonDrawable(...)` |  |
| 836-838 | package | `String shortHex(...)` |  |
| 840-842 | package | `float parseFloatSafe(...)` |  |
| 844-846 | package | `int parseIntSafe(...)` |  |
| 848-850 | package | `CharSequence displayText(...)` |  |
| 852-855 | package | `int[] snapWidget(...)` |  |
| 857-857 | private | `void refreshFontLabels(...)` |  |
| 859-859 | private | `void refreshAdvFontLabels(...)` |  |
| 861-861 | private | `static Typeface loadTypeface(...)` |  |
| 863-863 | package | `String widgetFontLabel(...)` |  |
| 865-868 | private | `void showFontPickerDialog(...)` |  |
| 870-870 | package | `void showFontPicker(...)` |  |
| 872-872 | private | `void pickAudioFile(...)` |  |
| 874-874 | private | `void pickVideoFile(...)` |  |
| 876-876 | package | `void applyWidgetTypeface(...)` |  |
| 878-1397 | private | `void showToastMessageDialog(...)` |  |
| 1399-1403 | private | `void syncUrlBox(...)` |  |
| 1405-1410 | private | `void syncUrlBoxes(...)` |  |
| 1412-1419 | private | `void bindUrlVisibility(...)` |  |
| 1421-1435 | private | `String actionUrl(...)` |  |
| 1437-1439 | package | `void addFormatRow(...)` |  |
| 1441-1443 | package | `void showColorWheel(...)` |  |
| 1445-1447 | package | `void showColorWheelDialog(...)` |  |
| 1449-1451 | private | `static int clampOffset(...)` |  |
| 1453-1457 | private | `void runAddToast(...)` |  |
| 1459-1511 | private | `void runAddOverlay(...)` |  |
| 1513-1541 | public | `void showRemoveAllToastsDialog(...)` |  |
| 1543-1591 | private | `void runRemoveAllToasts(...)` |  |
| 1592-1594 | public | `String getPackageNameFromApk(...)` |  |
