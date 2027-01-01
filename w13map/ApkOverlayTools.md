# ApkOverlayTools — 2267L  (sha 50da1c9d4c2f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkOverlayTools.java` · 成员 191 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 141-143 | package | `void renderAdvSafe(...)` |  |
| 145-148 | package | `int imagePlaceholderColor(...)` |  |
| 151-151 | package | `void onImage(...)` |  |
| 154-154 | private | `ImagePicked pendingImagePick(...)` |  |
| 156-166 | package | `void pickImage(...)` |  |
| 168-174 | private | `void loadOverlayImageV2(...)` |  |
| 176-200 | private | `void decodePickedImage(...)` |  |
| 201-210 | private | `void loadOverlayImage(...)` |  |
| 212-225 | private | `Bitmap decodeSampledBitmap(...)` |  |
| 227-264 | public | `void showAddToastDialog(...)` |  |
| 267-267 | package | `MaterialAutoCompleteTextView modeTv(...)` |  |
| 268-268 | package | `MaterialAutoCompleteTextView durationTv(...)` |  |
| 269-269 | package | `MaterialAutoCompleteTextView gravityTv(...)` |  |
| 270-270 | package | `MaterialAutoCompleteTextView posAction(...)` |  |
| 271-271 | package | `MaterialAutoCompleteTextView negAction(...)` |  |
| 272-272 | package | `MaterialAutoCompleteTextView neuAction(...)` |  |
| 273-273 | package | `MaterialAutoCompleteTextView profileTv(...)` |  |
| 274-274 | package | `TextInputEditText messageInput(...)` |  |
| 275-275 | package | `TextInputEditText xInput(...)` |  |
| 276-276 | package | `TextInputEditText yInput(...)` |  |
| 277-277 | package | `TextInputEditText titleInput(...)` |  |
| 278-278 | package | `TextInputEditText msgInput(...)` |  |
| 279-279 | package | `TextInputEditText posInput(...)` |  |
| 280-280 | package | `TextInputEditText posUrl(...)` |  |
| 281-281 | package | `TextInputEditText negInput(...)` |  |
| 282-282 | package | `TextInputEditText negUrl(...)` |  |
| 283-283 | package | `TextInputEditText neuInput(...)` |  |
| 284-284 | package | `TextInputEditText neuUrl(...)` |  |
| 285-285 | package | `MaterialSwitch toastHtml(...)` |  |
| 286-286 | package | `MaterialSwitch toastB64(...)` |  |
| 287-287 | package | `MaterialSwitch cancelSwitch(...)` |  |
| 288-288 | package | `MaterialAutoCompleteTextView showModeTv(...)` |  |
| 289-289 | package | `MaterialSwitch movableSwitch(...)` |  |
| 290-290 | package | `MaterialSwitch countdownSwitch(...)` |  |
| 291-291 | package | `View countdownBox(...)` |  |
| 292-292 | package | `TextInputEditText countdownSecInput(...)` |  |
| 293-293 | package | `View previewCountdownRow(...)` |  |
| 294-294 | package | `TextView previewCountdownText(...)` |  |
| 295-295 | package | `MaterialAutoCompleteTextView mediaTv(...)` |  |
| 296-296 | package | `LinearLayout mediaBox(...)` |  |
| 297-297 | package | `MaterialButton pickMediaBtn(...)` |  |
| 298-298 | package | `TextView videoSummaryTv(...)` |  |
| 299-299 | package | `TextView videoWarnTv(...)` |  |
| 300-300 | package | `LinearLayout audioSection(...)` |  |
| 301-301 | package | `MaterialButton previewAudioBtn(...)` |  |
| 302-302 | package | `MaterialButton clearAudioBtn(...)` |  |
| 303-303 | package | `TextView audioSummaryTv(...)` |  |
| 304-304 | package | `TextView audioWarnTv(...)` |  |
| 305-305 | package | `MaterialSwitch audioLoopSwitch(...)` |  |
| 306-306 | package | `MaterialButton advPickAudioBtn(...)` |  |
| 307-307 | package | `MaterialButton advPreviewAudioBtn(...)` |  |
| 308-308 | package | `MaterialButton advClearAudioBtn(...)` |  |
| 309-309 | package | `TextView advAudioSummaryTv(...)` |  |
| 310-310 | package | `TextView advAudioWarnTv(...)` |  |
| 311-311 | package | `MaterialSwitch advAudioLoopSwitch(...)` |  |
| 312-312 | package | `TextView dlgPreviewAudioTv(...)` |  |
| 313-313 | package | `MaterialSwitch dlgHtml(...)` |  |
| 314-314 | package | `MaterialSwitch dlgB64(...)` |  |
| 315-315 | package | `LinearLayout toastSection(...)` |  |
| 316-316 | package | `LinearLayout dialogSection(...)` |  |
| 317-317 | package | `LinearLayout posBox(...)` |  |
| 318-318 | package | `LinearLayout negBox(...)` |  |
| 319-319 | package | `LinearLayout neuBox(...)` |  |
| 320-320 | package | `TextView toastPreview(...)` |  |
| 321-321 | package | `TextView dlgPreviewTitle(...)` |  |
| 322-322 | package | `TextView dlgPreviewMsg(...)` |  |
| 323-323 | package | `ImageView dlgPreviewImage(...)` |  |
| 324-324 | package | `TextView dlgPreviewVideoTv(...)` |  |
| 325-325 | package | `LinearLayout dlgPreviewBox(...)` |  |
| 326-326 | package | `MaterialSwitch bgSwitch(...)` |  |
| 327-327 | package | `MaterialSwitch animSwitch(...)` |  |
| 328-328 | package | `MaterialButton bg1Btn(...)` |  |
| 329-329 | package | `MaterialButton bg2Btn(...)` |  |
| 330-330 | package | `MaterialButton borderColorBtn(...)` |  |
| 331-331 | package | `LinearLayout animColorsRow(...)` |  |
| 332-333 | package | `final ArrayList<Integer> animColors(...)` |  |
| 334-334 | package | `Runnable renderAnimChips(...)` |  |
| 335-335 | package | `MaterialButton titleColorBtn(...)` |  |
| 336-336 | package | `TextInputEditText titleColorHex(...)` |  |
| 337-337 | package | `MaterialSwitch rainbowSwitch(...)` |  |
| 338-338 | package | `View animBox(...)` |  |
| 339-339 | package | `MaterialButton dlgFontBtn(...)` |  |
| 340-340 | package | `MaterialButton advFontBtn(...)` |  |
| 341-341 | package | `MaterialButton advFontApplyAllBtn(...)` |  |
| 342-342 | package | `MaterialSwitch advSnapSwitch(...)` |  |
| 343-343 | package | `String dlgFont(...)` |  |
| 344-344 | package | `String dlgFontPath(...)` |  |
| 345-345 | package | `String advFont(...)` |  |
| 346-346 | package | `String advFontPath(...)` |  |
| 347-347 | package | `MaterialAutoCompleteTextView orientTv(...)` |  |
| 348-348 | package | `TextInputEditText radiusInput(...)` |  |
| 349-349 | package | `TextInputEditText borderWidthInput(...)` |  |
| 350-350 | package | `TextInputEditText speedInput(...)` |  |
| 351-351 | package | `int bgC1(...)` |  |
| 352-352 | package | `int bgC2(...)` |  |
| 353-353 | package | `boolean bgC2set(...)` |  |
| 354-354 | package | `int orient(...)` |  |
| 355-355 | package | `float radiusDp(...)` |  |
| 356-356 | package | `float borderDp(...)` |  |
| 357-357 | package | `int borderC(...)` |  |
| 358-358 | package | `boolean animOn(...)` |  |
| 359-359 | package | `int animMs(...)` |  |
| 360-360 | package | `int titleC(...)` |  |
| 361-361 | package | `MaterialAutoCompleteTextView hookMethodTv(...)` |  |
| 362-362 | package | `MaterialSwitch protectCodeSwitch(...)` |  |
| 365-447 | private | `OverlayForm fillForm(...)` |  |
| 449-451 | package | `String textOf(...)` |  |
| 453-457 | private | `boolean isActionOpenUrl(...)` |  |
| 459-485 | private | `OverlayOptions.ToastOptions collectToast(...)` |  |
| 487-489 | private | `String selectedHookMethod(...)` |  |
| 491-500 | private | `void applyBehaviorToOptions(...)` |  |
| 502-586 | private | `OverlayOptions.DialogOptions collectDialog(...)` |  |
| 588-634 | private | `OverlayOptions.DialogOptions collectAdvanced(...)` |  |
| 636-660 | private | `void collectStyle(...)` |  |
| 662-677 | private | `void applyAdvanced(...)` |  |
| 679-681 | private | `static void setText(...)` |  |
| 683-690 | private | `static void applyProtectionUi(...)` |  |
| 692-704 | private | `void applyToast(...)` |  |
| 706-773 | private | `void applyDialog(...)` |  |
| 775-788 | private | `void setupButtonBox(...)` |  |
| 790-799 | private | `void refreshProfiles(...)` |  |
| 802-804 | package | `void attachFormatMenu(...)` |  |
| 806-811 | private | `String formatVideoSummary(...)` |  |
| 813-838 | private | `void syncMediaUi(...)` |  |
| 840-845 | private | `String formatAudioSummary(...)` |  |
| 847-866 | private | `void stopAudioPreview(...)` |  |
| 868-921 | private | `void toggleAudioPreview(...)` |  |
| 923-967 | private | `void syncAudioUi(...)` |  |
| 969-999 | private | `void updatePreviewImage(...)` |  |
| 1001-1139 | private | `void setupStyleControls(...)` |  |
| 1141-1141 | package | `String shortHex(...)` |  |
| 1143-1159 | private | `void refreshStyleLabels(...)` |  |
| 1161-1161 | private | `static int parseHexColor(...)` |  |
| 1163-1169 | private | `static float parseFloatSafe(...)` |  |
| 1171-1171 | private | `static int parseIntSafe(...)` |  |
| 1173-1216 | private | `void updateStylePreview(...)` |  |
| 1218-1227 | package | `CharSequence displayText(...)` |  |
| 1229-1248 | package | `GradientDrawable buildButtonDrawable(...)` |  |
| 1250-1311 | package | `int[] snapWidget(...)` |  |
| 1313-1313 | private | `void refreshFontLabels(...)` |  |
| 1315-1315 | private | `void refreshAdvFontLabels(...)` |  |
| 1317-1317 | private | `static Typeface loadTypeface(...)` |  |
| 1319-1319 | package | `String widgetFontLabel(...)` |  |
| 1321-1324 | private | `void showFontPickerDialog(...)` |  |
| 1326-1326 | package | `void showFontPicker(...)` |  |
| 1328-1328 | private | `void pickAudioFile(...)` |  |
| 1330-1330 | private | `void pickVideoFile(...)` |  |
| 1332-1332 | package | `void applyWidgetTypeface(...)` |  |
| 1334-1853 | private | `void showToastMessageDialog(...)` |  |
| 1855-1859 | private | `void syncUrlBox(...)` |  |
| 1861-1866 | private | `void syncUrlBoxes(...)` |  |
| 1868-1875 | private | `void bindUrlVisibility(...)` |  |
| 1877-1891 | private | `String actionUrl(...)` |  |
| 1893-1929 | package | `void addFormatRow(...)` |  |
| 1931-1958 | private | `static void wrapSelection(...)` |  |
| 1960-1969 | private | `void showColorWheelDialog(...)` |  |
| 1972-1972 | package | `void onColor(...)` |  |
| 1975-2097 | package | `void showColorWheel(...)` |  |
| 2099-2119 | package | `void showColorWheelDialog(...)` |  |
| 2121-2123 | private | `static int clampOffset(...)` |  |
| 2125-2129 | private | `void runAddToast(...)` |  |
| 2131-2183 | private | `void runAddOverlay(...)` |  |
| 2185-2213 | public | `void showRemoveAllToastsDialog(...)` |  |
| 2215-2263 | private | `void runRemoveAllToasts(...)` |  |
| 2264-2266 | public | `String getPackageNameFromApk(...)` |  |
