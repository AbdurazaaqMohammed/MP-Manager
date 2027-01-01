# MultiSelectController — 202L  (sha 2991b5872473)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/MultiSelectController.java` · 成员 24 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 32-32 | public | `static final int ADD_ROTATION_MAX_LEVEL(...)` |  |
| 33-33 | private | `static final int ADD_ROTATION_DURATION_MS(...)` |  |
| 34-35 | private | `static final DecelerateInterpolator ROTATION_INTERPOLATOR(...)` |  |
| 37-37 | private | `final MainActivity activity(...)` |  |
| 38-38 | private | `boolean multiSelectUIActive(...)` |  |
| 39-39 | private | `int uiGeneration(...)` |  |
| 40-40 | private | `int addRotationLevel(...)` |  |
| 41-41 | private | `Animator addRotationAnimator(...)` |  |
| 43-45 | package | `public MultiSelectController(...)` |  |
| 47-54 | public | `void clearPaneSelection(...)` |  |
| 56-64 | public | `void setMultiSelectModeUI(...)` |  |
| 76-106 | public | `void bindAddRotation(...)` | Applies the classic plus-to-X transition to the currently bound bottom-bar |
| 109-112 | public | `void resetAddRotation(...)` |  |
| 114-119 | private | `void cancelAddRotation(...)` |  |
| 121-127 | private | `Drawable plusDrawable(...)` |  |
| 129-134 | private | `int onSurfaceColor(...)` |  |
| 136-138 | private | `static int clampRotationLevel(...)` |  |
| 141-163 | public | `boolean executeSelectionAction(...)` |  |
| 165-170 | private | `void showHelp(...)` |  |
| 173-177 | private | `MainFilesArrayAdapter getMainFilesAdapter(...)` |  |
| 179-182 | public | `void onPaneTouched(...)` |  |
| 184-186 | public | `boolean isActive(...)` |  |
| 188-190 | public | `void exitAll(...)` |  |
| 192-201 | private | `List<MainFilesArrayAdapter> activeMultiSelectAdapters(...)` |  |
