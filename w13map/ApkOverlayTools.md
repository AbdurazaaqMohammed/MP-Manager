# ApkOverlayTools — 2385L  (sha b7db5f6fd2fc)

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
| 139-141 | package | `void renderAdvSafe(...)` |  |
| 143-146 | package | `int imagePlaceholderColor(...)` |  |
| 149-149 | package | `void onImage(...)` |  |
| 152-152 | private | `ImagePicked pendingImagePick(...)` |  |
| 154-164 | package | `void pickImage(...)` |  |
| 166-172 | private | `void loadOverlayImageV2(...)` |  |
| 174-198 | private | `void decodePickedImage(...)` |  |
| 199-208 | private | `void loadOverlayImage(...)` |  |
| 210-223 | private | `Bitmap decodeSampledBitmap(...)` |  |
| 225-262 | public | `void showAddToastDialog(...)` |  |
| 265-265 | package | `MaterialAutoCompleteTextView modeTv(...)` |  |
| 266-266 | package | `MaterialAutoCompleteTextView durationTv(...)` |  |
| 267-267 | package | `MaterialAutoCompleteTextView gravityTv(...)` |  |
| 268-268 | package | `MaterialAutoCompleteTextView posAction(...)` |  |
| 269-269 | package | `MaterialAutoCompleteTextView negAction(...)` |  |
| 270-270 | package | `MaterialAutoCompleteTextView neuAction(...)` |  |
| 271-271 | package | `MaterialAutoCompleteTextView profileTv(...)` |  |
| 272-272 | package | `TextInputEditText messageInput(...)` |  |
| 273-273 | package | `TextInputEditText xInput(...)` |  |
| 274-274 | package | `TextInputEditText yInput(...)` |  |
| 275-275 | package | `TextInputEditText titleInput(...)` |  |
| 276-276 | package | `TextInputEditText msgInput(...)` |  |
| 277-277 | package | `TextInputEditText posInput(...)` |  |
| 278-278 | package | `TextInputEditText posUrl(...)` |  |
| 279-279 | package | `TextInputEditText negInput(...)` |  |
| 280-280 | package | `TextInputEditText negUrl(...)` |  |
| 281-281 | package | `TextInputEditText neuInput(...)` |  |
| 282-282 | package | `TextInputEditText neuUrl(...)` |  |
| 283-283 | package | `MaterialSwitch toastHtml(...)` |  |
| 284-284 | package | `MaterialSwitch toastB64(...)` |  |
| 285-285 | package | `MaterialSwitch cancelSwitch(...)` |  |
| 286-286 | package | `MaterialAutoCompleteTextView showModeTv(...)` |  |
| 287-287 | package | `MaterialSwitch movableSwitch(...)` |  |
| 288-288 | package | `MaterialSwitch countdownSwitch(...)` |  |
| 289-289 | package | `View countdownBox(...)` |  |
| 290-290 | package | `TextInputEditText countdownSecInput(...)` |  |
| 291-291 | package | `View previewCountdownRow(...)` |  |
| 292-292 | package | `TextView previewCountdownText(...)` |  |
| 293-293 | package | `MaterialAutoCompleteTextView mediaTv(...)` |  |
| 294-294 | package | `LinearLayout mediaBox(...)` |  |
| 295-295 | package | `MaterialButton pickMediaBtn(...)` |  |
| 296-296 | package | `TextView videoSummaryTv(...)` |  |
| 297-297 | package | `TextView videoWarnTv(...)` |  |
| 298-298 | package | `LinearLayout audioSection(...)` |  |
| 299-299 | package | `MaterialButton previewAudioBtn(...)` |  |
| 300-300 | package | `MaterialButton clearAudioBtn(...)` |  |
| 301-301 | package | `TextView audioSummaryTv(...)` |  |
| 302-302 | package | `TextView audioWarnTv(...)` |  |
| 303-303 | package | `MaterialSwitch audioLoopSwitch(...)` |  |
| 304-304 | package | `MaterialButton advPickAudioBtn(...)` |  |
| 305-305 | package | `MaterialButton advPreviewAudioBtn(...)` |  |
| 306-306 | package | `MaterialButton advClearAudioBtn(...)` |  |
| 307-307 | package | `TextView advAudioSummaryTv(...)` |  |
| 308-308 | package | `TextView advAudioWarnTv(...)` |  |
| 309-309 | package | `MaterialSwitch advAudioLoopSwitch(...)` |  |
| 310-310 | package | `TextView dlgPreviewAudioTv(...)` |  |
| 311-311 | package | `MaterialSwitch dlgHtml(...)` |  |
| 312-312 | package | `MaterialSwitch dlgB64(...)` |  |
| 313-313 | package | `LinearLayout toastSection(...)` |  |
| 314-314 | package | `LinearLayout dialogSection(...)` |  |
| 315-315 | package | `LinearLayout posBox(...)` |  |
| 316-316 | package | `LinearLayout negBox(...)` |  |
| 317-317 | package | `LinearLayout neuBox(...)` |  |
| 318-318 | package | `TextView toastPreview(...)` |  |
| 319-319 | package | `TextView dlgPreviewTitle(...)` |  |
| 320-320 | package | `TextView dlgPreviewMsg(...)` |  |
| 321-321 | package | `ImageView dlgPreviewImage(...)` |  |
| 322-322 | package | `TextView dlgPreviewVideoTv(...)` |  |
| 323-323 | package | `LinearLayout dlgPreviewBox(...)` |  |
| 324-324 | package | `MaterialSwitch bgSwitch(...)` |  |
| 325-325 | package | `MaterialSwitch animSwitch(...)` |  |
| 326-326 | package | `MaterialButton bg1Btn(...)` |  |
| 327-327 | package | `MaterialButton bg2Btn(...)` |  |
| 328-328 | package | `MaterialButton borderColorBtn(...)` |  |
| 329-329 | package | `LinearLayout animColorsRow(...)` |  |
| 330-331 | package | `final ArrayList<Integer> animColors(...)` |  |
| 332-332 | package | `Runnable renderAnimChips(...)` |  |
| 333-333 | package | `MaterialButton titleColorBtn(...)` |  |
| 334-334 | package | `TextInputEditText titleColorHex(...)` |  |
| 335-335 | package | `MaterialSwitch rainbowSwitch(...)` |  |
| 336-336 | package | `View animBox(...)` |  |
| 337-337 | package | `MaterialButton dlgFontBtn(...)` |  |
| 338-338 | package | `MaterialButton advFontBtn(...)` |  |
| 339-339 | package | `MaterialButton advFontApplyAllBtn(...)` |  |
| 340-340 | package | `MaterialSwitch advSnapSwitch(...)` |  |
| 341-341 | package | `String dlgFont(...)` |  |
| 342-342 | package | `String dlgFontPath(...)` |  |
| 343-343 | package | `String advFont(...)` |  |
| 344-344 | package | `String advFontPath(...)` |  |
| 345-345 | package | `MaterialAutoCompleteTextView orientTv(...)` |  |
| 346-346 | package | `TextInputEditText radiusInput(...)` |  |
| 347-347 | package | `TextInputEditText borderWidthInput(...)` |  |
| 348-348 | package | `TextInputEditText speedInput(...)` |  |
| 349-349 | package | `int bgC1(...)` |  |
| 350-350 | package | `int bgC2(...)` |  |
| 351-351 | package | `boolean bgC2set(...)` |  |
| 352-352 | package | `int orient(...)` |  |
| 353-353 | package | `float radiusDp(...)` |  |
| 354-354 | package | `float borderDp(...)` |  |
| 355-355 | package | `int borderC(...)` |  |
| 356-356 | package | `boolean animOn(...)` |  |
| 357-357 | package | `int animMs(...)` |  |
| 358-358 | package | `int titleC(...)` |  |
| 359-359 | package | `MaterialAutoCompleteTextView hookMethodTv(...)` |  |
| 360-360 | package | `MaterialSwitch protectCodeSwitch(...)` |  |
| 363-445 | private | `OverlayForm fillForm(...)` |  |
| 447-449 | private | `static String textOf(...)` |  |
| 451-455 | private | `boolean isActionOpenUrl(...)` |  |
| 457-483 | private | `OverlayOptions.ToastOptions collectToast(...)` |  |
| 485-487 | private | `String selectedHookMethod(...)` |  |
| 489-498 | private | `void applyBehaviorToOptions(...)` |  |
| 500-584 | private | `OverlayOptions.DialogOptions collectDialog(...)` |  |
| 586-632 | private | `OverlayOptions.DialogOptions collectAdvanced(...)` |  |
| 634-658 | private | `void collectStyle(...)` |  |
| 660-675 | private | `void applyAdvanced(...)` |  |
| 677-679 | private | `static void setText(...)` |  |
| 681-688 | private | `static void applyProtectionUi(...)` |  |
| 690-702 | private | `void applyToast(...)` |  |
| 704-771 | private | `void applyDialog(...)` |  |
| 773-786 | private | `void setupButtonBox(...)` |  |
| 788-797 | private | `void refreshProfiles(...)` |  |
| 799-903 | package | `void attachFormatMenu(...)` |  |
| 905-922 | private | `static void wrapRange(...)` |  |
| 924-929 | private | `String formatVideoSummary(...)` |  |
| 931-956 | private | `void syncMediaUi(...)` |  |
| 958-963 | private | `String formatAudioSummary(...)` |  |
| 965-984 | private | `void stopAudioPreview(...)` |  |
| 986-1039 | private | `void toggleAudioPreview(...)` |  |
| 1041-1085 | private | `void syncAudioUi(...)` |  |
| 1087-1117 | private | `void updatePreviewImage(...)` |  |
| 1119-1257 | private | `void setupStyleControls(...)` |  |
| 1259-1259 | package | `String shortHex(...)` |  |
| 1261-1277 | private | `void refreshStyleLabels(...)` |  |
| 1279-1279 | private | `static int parseHexColor(...)` |  |
| 1281-1287 | private | `static float parseFloatSafe(...)` |  |
| 1289-1289 | private | `static int parseIntSafe(...)` |  |
| 1291-1334 | private | `void updateStylePreview(...)` |  |
| 1336-1345 | package | `CharSequence displayText(...)` |  |
| 1347-1366 | package | `GradientDrawable buildButtonDrawable(...)` |  |
| 1368-1429 | package | `int[] snapWidget(...)` |  |
| 1431-1431 | private | `void refreshFontLabels(...)` |  |
| 1433-1433 | private | `void refreshAdvFontLabels(...)` |  |
| 1435-1435 | private | `static Typeface loadTypeface(...)` |  |
| 1437-1437 | package | `String widgetFontLabel(...)` |  |
| 1439-1442 | private | `void showFontPickerDialog(...)` |  |
| 1444-1444 | package | `void showFontPicker(...)` |  |
| 1446-1446 | private | `void pickAudioFile(...)` |  |
| 1448-1448 | private | `void pickVideoFile(...)` |  |
| 1450-1450 | package | `void applyWidgetTypeface(...)` |  |
| 1452-1971 | private | `void showToastMessageDialog(...)` |  |
| 1973-1977 | private | `void syncUrlBox(...)` |  |
| 1979-1984 | private | `void syncUrlBoxes(...)` |  |
| 1986-1993 | private | `void bindUrlVisibility(...)` |  |
| 1995-2009 | private | `String actionUrl(...)` |  |
| 2011-2047 | package | `void addFormatRow(...)` |  |
| 2049-2076 | private | `static void wrapSelection(...)` |  |
| 2078-2087 | private | `void showColorWheelDialog(...)` |  |
| 2090-2090 | package | `void onColor(...)` |  |
| 2093-2215 | package | `void showColorWheel(...)` |  |
| 2217-2237 | private | `void showColorWheelDialog(...)` |  |
| 2239-2241 | private | `static int clampOffset(...)` |  |
| 2243-2247 | private | `void runAddToast(...)` |  |
| 2249-2301 | private | `void runAddOverlay(...)` |  |
| 2303-2331 | public | `void showRemoveAllToastsDialog(...)` |  |
| 2333-2381 | private | `void runRemoveAllToasts(...)` |  |
| 2382-2384 | public | `String getPackageNameFromApk(...)` |  |
