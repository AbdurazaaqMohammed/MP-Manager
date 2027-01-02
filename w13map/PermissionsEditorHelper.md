# PermissionsEditorHelper — 341L  (sha 607a1f15a4ea)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/PermissionsEditorHelper.java` · 成员 20 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 26-26 | private | `final Context context(...)` |  |
| 28-28 | private | `MaterialCheckBox ownerRead, ownerWrite, ownerExec(...)` |  |
| 29-29 | private | `MaterialCheckBox groupRead, groupWrite, groupExec(...)` |  |
| 30-30 | private | `MaterialCheckBox otherRead, otherWrite, otherExec(...)` |  |
| 31-31 | private | `MaterialCheckBox setUid, setGid, sticky(...)` |  |
| 32-32 | private | `TextView symbolicPreview(...)` |  |
| 33-33 | private | `EditText numericInput(...)` |  |
| 35-37 | package | `public PermissionsEditorHelper(...)` |  |
| 39-175 | public | `View createPermissionsEditor(...)` |  |
| 177-198 | public | `String getSymbolicString(...)` |  |
| 200-206 | public | `int getNumericValue(...)` |  |
| 208-230 | public | `static String numericToSymbolic(...)` |  |
| 232-256 | public | `static int[] parseNumericPerms(...)` |  |
| 258-271 | private | `void setCheckboxesFromBits(...)` |  |
| 273-281 | private | `MaterialCheckBox createPermCheckbox(...)` |  |
| 283-308 | private | `LinearLayout createPermRow(...)` |  |
| 310-312 | private | `int dp(...)` |  |
| 318-327 | private | `static InputFilter octalOnly(...)` | Keeps the numeric field to octal digits. Character.getNumericValue returns |
| 330-336 | public | `void applyNumericPerms(...)` |  |
| 338-340 | public | `boolean isReady(...)` |  |
