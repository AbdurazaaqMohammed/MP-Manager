# PaneHighlightController — 107L  (sha 4102354547cf)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/PaneHighlightController.java` · 成员 11 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 24-24 | private | `static final long DURATION_MS(...)` |  |
| 27-27 | public | `static final String ANIMATE_PREF_KEY(...)` |  |
| 29-29 | private | `final MainActivity activity(...)` |  |
| 30-30 | private | `PaneHighlightView fillLayer, overlayLayer(...)` |  |
| 31-31 | private | `ValueAnimator animator(...)` |  |
| 32-32 | private | `boolean animateEnabled(...)` |  |
| 34-36 | package | `public PaneHighlightController(...)` |  |
| 38-64 | public | `void attach(...)` |  |
| 67-74 | public | `void reload(...)` |  |
| 81-99 | public | `void onPaneSelected(...)` | Moves the highlight to the given pane. Pass {@code animated=false} for |
| 101-106 | private | `void cancelAnimator(...)` |  |
