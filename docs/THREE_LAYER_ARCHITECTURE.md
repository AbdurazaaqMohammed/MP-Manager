# MP-Manager 三层架构与全接口访问标准（现行强制版）

状态：**现行强制标准，适用于以后所有新功能、新编辑器、新对话框、新业务规则和修复流程。**

读者：人类开发者与所有 AI 智能体（含主智能体、子代理、代码生成器）。

说明与边界（均为现行规则）：
- `docs/archive/THREE_LAYER_ARCHITECTURE.md` 是早期迁移计划，已归档，仅作历史参考。
- 本文件描述**今天已在代码里生效**的分层与接口规则，参考实现就是本次完成的 12 个编辑器家族。
- UI 视觉细节见 `docs/archive/UI_STANDARD.md`；本文只管分层、依赖方向和接口边界。
- 所有硬约束由 `ArchRulesTest` 代码强制，不靠自觉。

---

## 1. 架构图

### 1.1 分层与依赖方向图（Mermaid，GitHub/IDE 可直接渲染）

```mermaid
flowchart TB
    subgraph UI["① UI 层（只负责显示与事件转发）"]
        ACT["Activity / Fragment / Dialog<br/>ui/editor/&lt;family&gt;/ · ui/...<br/>Arsc*Activity · DexEditorActivity"]
        WIDGET["View / Adapter / XML 布局<br/>res/layout/editor_*.xml<br/>CodeEditor 只是输入显示控件"]
    end

    subgraph DOMAIN["② Domain 业务层（纯业务，不知道 UI 与存储实现）"]
        RULES["规则接口 XxxRules / ThemeColors<br/>domain/editor/&lt;family&gt;/*.java"]
        PORT["引擎端口 XxxPort / HexHistory<br/>ArscDataPort · DexTreePort · PagedDocument"]
        SESS["文档与会话内核<br/>EditorDocument · EditorSession · EditBatch<br/>EditorSessionFactory · DocumentRepository 接口"]
        IMPL_RULE["纯规则实现 XxxImpl<br/>implements 接口（同 domain 包）"]
        RULES -.->|"implements"| IMPL_RULE
    end

    subgraph DATA_IMPL["③ 实现与数据层（存储适配与既有引擎实体）"]
        REPO_IMPL["仓储/存储实现<br/>data/editor/&lt;family&gt;/"]
        ENGINE["既有引擎实体（位置保留，类型被接口封装）<br/>ClassTree implements DexTreePort<br/>HexUndoHistory implements HexHistory<br/>ArscData implements ArscDataPort"]
    end

    subgraph COMP["组合根（唯一允许 new Impl 并接线的地方）"]
        SL["app/ServiceLocator.java<br/>getter 返回接口类型"]
        RG["re/api/ReGateway.java 接口<br/>re/impl/DefaultReGateway.java 实现<br/>（桥接 re.apk.* 内部引擎）"]
        APP["App.onCreate → ServiceLocator.init(...)"]
    end

    ACT -->|"只声明接口字段/局部变量<br/>ServiceLocator.get().xxx()"| DOMAIN
    WIDGET --> ACT
    ACT -->|"显式 save / use case"| SESS
    SESS -->|"仓储接口"| REPO_IMPL
    DOMAIN -->|"实现接口"| ENGINE
    SL -->|"new XxxImpl() 后按接口返回"| IMPL_RULE
    SL -->|"工厂/接口实例"| SESS
    SL -->|"接口实例"| ENGINE
    RG -->|"ReGatewayHolder.gateway()"| SL
    APP --> SL
    REPO_IMPL -.->|"implements"| SESS

    style UI fill:#e8f0fe,stroke:#4285f4
    style DOMAIN fill:#e6f4ea,stroke:#34a853
    style DATA_IMPL fill:#fef7e0,stroke:#fbbc04
    style COMP fill:#fce8e6,stroke:#ea4335
```

依赖方向铁律（箭头只能朝下指向接口）：

- `UI` **只能**依赖 `domain` 的接口和纯值对象，以及组合根的接口 getter。
- `domain` **绝不** import `ui.*`、Android UI 类（`Activity`/`View`/`Dialog` 等）；`domain` 绝不 import `data.editor.*`。
- `data` 存储实现实现 `domain` 的仓储接口；已迁入 `D3` 的 UI 包**绝不** import `data.*`。
- 组合根（`ServiceLocator` / `DefaultReGateway`）是唯一知道 `Impl` 具体类并 `new` 它们的地方。
- 外部代码（含 `app/ServiceLocator`、`domain`、多数 `ui`）引用 `re/` 内部代码时**只能**引用 `re.api.*`（Rule 1 强制）；需要 `re.apk.*` 的能力时，把它包成接口加到 `ReGateway`。

### 1.2 纯文本架构图（无图形环境下 AI 直接读这份）

```text
┌──────────────────────────────────────────────────────────────────┐
│ UI 层  (ui/..., res/layout/)                                     │
│   Activity / Dialog / Fragment / Adapter                         │
│   - 字段、参数、返回值只用 domain 接口类型                         │
│   - 禁止: new *Impl()、静态调 *Rules、import data.*、直读引擎字段  │
└───────────────┬──────────────────────────────────────────────────┘
                │ 调用接口方法（不 import 实现类）
                ▼
┌──────────────────────────────────────────────────────────────────┐
│ Domain 层  (domain/..., domain/editor/<family>/...)              │
│   XxxRules / XxxPort / XxxFactory / DocumentRepository (interface)│
│   EditorDocument · EditorSession · EditBatch · 值对象/DTO         │
│   纯规则实现 XxxRulesImpl / XxxImpl 也住这里（implements 接口）    │
│   - 禁止: import ui.*、android.view/widget/app.*                 │
└───────┬───────────────────────────────────────▲──────────────────┘
        │ 接口声明                               │ implements
        │                                       │
┌───────▼──────────────────┐          ┌─────────┴───────────────────┐
│ 组合根 (装配唯一入口)     │          │ 实现层                       │
│ app/ServiceLocator       │─new────► │ XxxImpl (纯规则/domain)      │
│   getXxx(): Xxx接口      │          │ data/editor/... (仓储实现)    │
│ re/api/ReGateway (接口)  │          │ 既有引擎 ClassTree/ArscData/ │
│ re/impl/DefaultReGateway │─new────► │   HexUndoHistory 等实现类    │
└──────────────────────────┘          └─────────────────────────────┘
```

### 1.3 一次用户操作的调用链（以改主题色 / 改 Hex 字节为例）

```mermaid
sequenceDiagram
    actor User as 用户
    participant A as Activity (UI 层)
    participant SL as ServiceLocator (组合根)
    participant P as domain 接口 (XxxRules / HexHistory)
    participant I as 接口实现 (XxxImpl / HexUndoHistory)

    Note over SL,I: App 启动时 ServiceLocator.init(...)，或 getter 内 new
    User->>A: 点击按钮 / 输入字符
    A->>SL: ServiceLocator.get().themeColors() / hexHistory()
    SL-->>A: 返回接口类型实例（UI 不知道具体 Impl 类名）
    A->>P: 调接口方法（如 toThemeColor / push）
    P->>I: 接口分派到实现类执行纯业务逻辑
    I-->>A: 返回纯值结果 / boolean / DTO
    A->>A: 转成界面文本并刷新 View（不在这里写文件）
```

---

## 2. 目录与职责归属（新代码必须落位）

| 层 | 包/目录 | 放什么 | 禁放什么 |
| --- | --- | --- | --- |
| UI 层 | `ui/editor/<family>/`、`ui/<模块>/`（历史 `re/apk/*Activity` 等保留原位） | Activity、Fragment、Dialog、Adapter、View 绑定、权限/生命周期回调 | 业务计算公式、文件直接读写、undo 栈本体、`new *Impl` |
| 布局 | `res/layout/`，编辑器布局用 `editor_` 前缀 | 静态视图层级、列表 item、对话框内容 | 在 Java 里 `new View()` 拼整棵静态页面树 |
| Domain 接口与模型 | `domain/editor/<family>/` 或 `domain/<模块>/` | 接口（`XxxRules`、`XxxPort`、`XxxFactory`、`XxxRepository`）、值对象、DTO、纯业务异常/结果枚举、`EditorSession`/`EditorDocument`/`EditBatch` | `ui.*` 引用、`View`/`Activity`/`Dialog`、JNI 原始句柄 |
| 纯规则实现 | 与规则接口同包（`domain/...`） | `public final class XxxImpl implements Xxx接口` | 在接口里写 `public static` 可变集合当全局状态 |
| 数据实现层 | `data/editor/<family>/` 或 `data/...` | `implements domain` 仓储接口的存储适配（文件、SQLite、SharedPreferences、SAF） | `ui.*` 引用、弹 Toast/对话框、自己决定 UI 文案 |
| 既有引擎实体 | 原包保留（如 `ClassTree`、`ArscData`、`HexUndoHistory`） | 实现 `domain` 端口接口的算法实体；不重写已验证算法 | 让 UI 直接声明它的具体类型或 `new` 它 |
| 组合根 | `app/ServiceLocator.java`（主）；`re/api/ReGateway.java` + `re/impl/DefaultReGateway.java`（跨 `re.apk` 桥） | `new XxxImpl()`、缓存/工厂策略、返回接口实例 | 业务判断逻辑、把 `*Impl` 作为公开返回类型 |
| 测试 | `app/src/test/...` 镜像层包名；`app/src/androidTest/...` | domain 纯 JUnit（fake 仓储）；UI 绑定用仪器测试 | 给 domain 测试强行加 Android/Robolectric/Mockito |

### 2.1 文档状态与编辑统一内核（涉及编辑器时必用）

- 一个打开的文档只有一份权威状态：`EditorDocument`（`domain/editor/EditorDocument.java`）。
- 每次修改都走 `EditorSession.apply(batch)` / `undo()` / `redo()`；一批 `EditBatch` 原子生效。
- 脏状态来自 `revision != savedRevision`，不在 Activity 里维护第二个 `boolean dirty`。
- `CodeEditor`（Sora）只是视图投影：`setUndoEnabled(false)`，undo/redo 走 `EditorSession`。
- 显式保存走 `SaveDocument` / `DocumentRepository`，保存成功后按提交时的 revision 更新 `savedRevision`；保存失败保持脏状态与历史不变。
- 分页大文件用 `PagedDocument` 接口按页读写，不为了显示整页构造整文件 `String`。

---

## 3. 四种标准接线模式（照抄编辑器真实实现）

智能体写新代码时，先判断要写的是哪一类东西，然后**直接套用对应模式**。

### 模式 A：纯规则 / 纯函数计算（最常用）

适用：格式转换、颜色解析、权限位判断、语法/编码规则、命名与校验等无状态计算。
参考实现：`domain/editor/theme/ThemeColors.java` + `ThemeColorsImpl.java`、`domain/editor/bytecode/AccessFlagRules.java` 等 11 个规则接口。

第 1 步：写接口（放 `domain/...`）：

```java
package io.github.abdurazaaqmohammed.domain.editor.theme;

public interface ThemeColors {
    String toThemeColor(int argb, boolean preferAlpha);
    int parseThemeColor(String text, int fallback);
}
```

第 2 步：写同包实现类（`final`，`implements` 接口，public 无参构造器）：

```java
package io.github.abdurazaaqmohammed.domain.editor.theme;

public final class ThemeColorsImpl implements ThemeColors {
    @Override
    public String toThemeColor(int argb, boolean preferAlpha) {
        // 纯算法；禁止引用 Context / View / Toast / Activity
        ...
    }

    @Override
    public int parseThemeColor(String text, int fallback) {
        ...
    }
}
```

第 3 步：在 `ServiceLocator` 加返回**接口类型**的 getter（新方法插在其他 getter 旁边，不抢别人的 Javadoc 注释）：

```java
public io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColors themeColors() {
    return new io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColorsImpl();
}
```

第 4 步：Android UI 中调用（Activity / Fragment / Dialog 等 Android 组件）：

```java
String hex = ServiceLocator.get().themeColors().toThemeColor(color, true);
```

第 4 步补充：**纯 JVM 非 Android 工具类**有专门规则（踩坑实录）。
- 适用对象：会在普通 JUnit 单测里直接调用、不经 Android 启动流程的纯 Java 辅助类（参考 `ThemePackEditorColors`）。
- 这类类**不要**调 `ServiceLocator.get()`：单测没执行 `App.onCreate`，会抛 `ServiceLocator.init() not called`。
- 若外层有 `catch (Exception)`，异常还会被吞掉，导致功能静默失效、界面拿到未处理的原数据！
- 正确做法：这类纯 JVM 类直接持有**接口类型的静态字段**，不依赖组合根初始化：

```java
// 参考：ui/common/theme/ThemePackEditorColors.java
private static final io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColors THEME_COLORS =
        new io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColorsImpl();
// 方法内用 THEME_COLORS.toThemeColor(...) —— 字段类型是接口，不依赖 ServiceLocator 初始化
```

> 规则：`ServiceLocator.get()` 只用于有 Android 生命周期保证的调用面（Activity/Fragment/Application/由组合根初始化后的运行时）；纯 JVM 工具类用接口类型 `static final` 字段。

---

### 模式 B：有状态会话 / 文档 / 分页流（接口 + 工厂接口）

适用：一个文档对应一个会话实例、一个大文件分页句柄、一次编辑会话。
参考实现：`EditorSession` / `EditorSessionFactory`、`PagedDocument` / `PagedDocumentFactory`，调用方 `TextEditorActivity.java`、`PagedTextEditorActivity.java`、`DexEditorSession.java`。

接口与工厂（`domain` 包）：

```java
// domain/editor/EditorSessionFactory.java
public interface EditorSessionFactory {
    EditorSession create(DocumentId id, String initialText);
}

// domain/editor/text/PagedDocumentFactory.java
public interface PagedDocumentFactory {
    PagedDocument create(File source, File sessionDir, int pageChars) throws IOException;
    PagedDocument openIfFresh(File source, File sessionDir);
    File newSessionDir(File cacheRoot, File source);
    void deleteRecursively(File file);
}
```

`ServiceLocator` 提供工厂接口 getter；UI 只持有工厂和产物接口：

```java
// UI 字段声明 —— 全是接口类型，没有 Impl、没有具体文件引擎类
private EditorSession session;
private PagedDocument paged;

// 创建时走工厂接口（参考 DexEditorSession.obtainEditorSession）
EditorSessionFactory factory = ServiceLocator.get().editorSessionFactory();
session = factory.create(new DocumentId("dex:" + documentKey), initialText);

PagedDocumentFactory pf = ServiceLocator.get().pagedDocumentFactory();
paged = pf.create(sourceFile, sessionDir, PagedDocument.DEFAULT_PAGE_CHARS);
```

要点：
- 工厂接口和 `create` 的参数/返回值只用 `java.*` 与 `domain` 类型（`File`、`String`、`DocumentId` 等），不要出现 `Activity`/`Context`。
- 跨页搜索之类的引擎方法如果参数原本写死具体类（如 `PagedSearch.findAll(PagedTextFile, ...)`），把方法收进 `PagedDocument` 接口里委托调用，避免 UI 强转回具体类（`PagedDocument.search` 就是这么做的）。

---

### 模式 C：既有大型引擎包一层接口（Engine Port）

适用：仓库里已经存在一个大引擎类，UI 原本直接拿它的具体类型、读公开字段或调静态方法。
参考实现：
- Hex：`HexHistory` ← `HexUndoHistory implements HexHistory`（实现类保留原包 `ui/editor/hex/HexUndoHistory.java`，接口在 `domain/editor/hex/HexHistory.java`）。
- DEX：`DexTreePort` ← `ClassTree implements DexTreePort`。
- ARSC：`ArscDataPort`、`ArscDataLoader` ← `ArscData implements ArscDataPort`。

标准做法：
1. 在 `domain/...` 建 `interface`（命名用领域名如 `HexHistory`，或 `XxxPort`），方法签名里出现的 DTO/嵌套类型一起搬进 `domain`（可做成接口嵌套类或独立 domain 类，原实现类继承后 `ArscData.Node` 等限定名仍然可用）。
2. 让既有引擎类 `implements XxxPort`：算法一行不改，补 `@Override`；把接口方法用到的公开字段访问暴露成接口 getter（如 `table()`、`arscFile()`、`getClassMap()`）。
3. **接口里绝不能放实例字段！**
   - 教训（`DexTreePort` 真实过程）：曾有外部非 owner 文件直读 `classTree.classMap`，子任务把端口做成了 `abstract class` 存公开字段。正确做法是：端口保持**纯 `interface`、零实例字段**，字段留在实现类 `ClassTree` 内，把外部 `tree.classMap` 调用点一并改成 `tree.getClassMap()`（包括 `androidTest` 里的调用点）。
   - 绝不能用 `interface` 的 `static` 字段冒充实例状态（会让所有实例共享同一个 map）。
4. 在 `ServiceLocator` 注册工厂式 getter（每次返回新实例还是单例，按原引擎语义决定）：
   ```java
   // 参考 HexEditorActivity.java:131
   private final HexHistory history = ServiceLocator.get().hexHistory();
   // ServiceLocator 内：return new io.github...ui.editor.hex.HexUndoHistory();
   ```
   状态在组合根 `app` 或 `re/impl` 能 new 的位置就直接 `new`；组合根 `new` 一个实现类不违反 `ArchRulesTest`（规则管的是 **UI 调用面** 和 **ServiceLocator 返回类型**）。
5. UI 所有字段、局部变量、方法参数、泛型参数全部换成接口类型；删掉 `import` 具体类；删掉 `(ConcreteType)` 强转。
6. 同步检查 **反射测试**：`getDeclaredMethod("confirmMergeCollision", Activity.class, ArscData.class, ...)` 参数签名若已改成接口，要把测试里的 `ArscData.class` 改成 `ArscDataPort.class`（参考 `ArscConfigUiDialogsInstrumentedTest`、`ArscConfigUiFeedbackInstrumentedTest`）。运行时反射取字段对象本身仍是原实现实例，一般无需改字段名。

---

### 模式 D：跨 `re.apk` 边界的能力（走 `ReGateway`，禁止外部直引 `re.apk.*`）

背景：`ArchRulesTest.outsideCodeMayImportOnlyReApi`（Rule 1）禁止 `app/`、`domain/`、`ui/` 等外部代码引用 `io.github.abdurazaaqmohammed.re.*`（`re.api.*` 除外），包名 FQCN 字符串也算。所以 `ServiceLocator` **不能** `new re.apk.SomeEngineImpl()`。

标准桥接四步（以 `arscDataLoader()` 为现成例子）：
1. 在 `re/api/ReGateway.java` 接口加方法（返回 `domain` 接口类型）：
   `io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader();`
2. 在 `DefaultReGateway`（位于 `re/impl`，属于 `re/` 内部，允许 new `re.apk` 实现类）实现该方法：
   `return new io.github.abdurazaaqmohammed.re.apk.ArscData.ArscDataLoaderImpl();`
3. 在 `app/ServiceLocator.java` 加 getter 调门面：
   `return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().arscDataLoader();`
4. UI 只调 `ServiceLocator.get().arscDataLoader()`。

**禁止做法**：靠某个 Activity 的静态初始化块（`<clinit>`）执行 `Holder.register(ArscData.LOADER)` 来给 domain 塞实例——冷启动或测试没加载那个 Activity 时 holder 为空。组合根必须随时可调。

---

### 模式 E：存储与仓储（Repository 接口 + `data` 实现）

1. 接口放 `domain`（如 `DocumentRepository`、`DexWorkspaceRepository`），方法参数/返回用 `domain` 模型与 `java.io.File` 等纯 Java 类型，返回类型化结果（成功/失败原因），不返回 `Toast` 文案或 `R.string` id。
2. 实现类放 `data/editor/<family>/`（或对应 `data/...`），负责文件格式、数据库、SP、权限通道细节，捕获 IO 异常并转成业务结果。
3. 组合根 `ServiceLocator` 装配并返回仓储接口；UI 永不 `import ...data.*`（在 D3 包和 `editorSurfacesUseOnlyInterfaces` 范围内由测试硬卡）。

---

## 4. 以我们的编辑器为模板：Before → After 对照

| 场景 | 旧写法（现在会被 ArchRulesTest 拦下） | 现行标准写法（仓库内可查看的真实例子） |
| --- | --- | --- |
| Hex 撤销栈 | `private final HexUndoHistory history = new HexUndoHistory();` | `private final HexHistory history = ServiceLocator.get().hexHistory();`（`HexEditorActivity`） |
| 文档会话 | `EditorSession s = new EditorSessionImpl(...);` | `factory.create(new DocumentId("dex:" + key), text)`，返回 `EditorSession`（`DexEditorSession`） |
| DEX 类树 | `private ClassTree classTree;`、外部 `classTree.classMap` | `private DexTreePort classTree;`（`DexTreePort` 为纯 interface），外部 `classTree.getClassMap()` |
| 主题颜色 | `ThemeColors.toThemeColor(color)` 静态直调 | `ServiceLocator.get().themeColors().toThemeColor(...)`（Android 面）；纯 JVM 类用接口字段 `THEME_COLORS` |
| ARSC 加载 | `ArscData data = ArscData.load(arsc, apk, path);` | `ArscDataPort data = ServiceLocator.get().arscDataLoader().load(arsc, apk, path);` |
| 九切片规则 | `NinePatchRules.xxx(...)` 静态调用 | `ServiceLocator.get().ninePatchRules().xxx(...)` |
| 静态规则封装位置 | 全塞在 Activity 私有静态方法里，UI 单测要跑模拟器 | `domain` 接口 + `Impl`，纯 JUnit 直接 `new XxxImpl()` 或经接口测 |
| 让测试暂时绿 | 往 `RULE1_ALLOWED` / `RULE_A_ALLOWED` 加一条 | 禁止！去改走 `domain` 接口或 `ReGateway`（`threeLayerRatchetsNeverShrinkOrGrow` 会拦截） |

---

## 5. 智能体（AI Agent）标准作业流程（SOP）

接到任何"加功能 / 改逻辑 / 写新页面 / 修 bug"任务，严格按下面 7 步走：

### Step 1：先分层，后写码（动笔前回答 4 个问题）
1. 这段逻辑是**画界面/响应点击**（UI 层）、**算规则/管文档状态**（domain 层），还是**读写文件/数据库/SP**（data 实现层）？混在一起的先拆开。
2. 唯一权威状态归谁？（文档归 `EditorDocument`/业务会话，不归 `CodeEditor` widget，也不归 `tab` 上的冗余字段。）
3. UI 需要知道的具体类名是什么？——正确答案应该是**没有具体类名，只有接口名**。
4. 涉及 `re.apk.*` 吗？——涉及就走模式 D（`ReGateway`），不要试图加 Rule 1 白名单。

### Step 2：先写 domain 接口和值类型
- 在 `domain/...`（编辑器业务用 `domain/editor/<family>/`）建 `interface`。
- 方法返回纯值、DTO、枚举或类型化结果；不把 `Context`、`Intent`、`View`、`Activity`、`String` 资源 id、具体 `*Impl` 暴露在签名里（文件场景可用 `java.io.File`）。

### Step 3：写实现或给既有引擎包接口
- 纯规则：新建同包 `XxxImpl implements Xxx`。
- 既有引擎：原算法不动，让它 `implements` 接口；缺的方法加 `@Override` 委托原逻辑；公开字段补 getter。
- 检查端口确实是 `interface` 关键字，不是 `abstract class`。

### Step 4：组合根接线（唯一 new 的地方）
- 打开 `app/ServiceLocator.java`，在**已有 getter 的相邻空位**插入新方法（若 diff 插入位置紧邻别的 Javadoc，插到那段 Javadoc 上方，别把别人的注释抢走）。
- 返回类型写接口（全 FQCN 或正常 import 均可，注意别和同名类冲突）；`ServiceLocator` 公开方法返回 `*Impl` 会被 `compositionRootExposesInterfacesOnly` 直接判失败。
- 绝不新增任何 `*ALLOWED` 条目。

### Step 5：改 UI 调用面 + 同步反射测试
- UI 字段、局部变量、参数、泛型全部改为接口类型。
- 删掉具体类的 `import`（留着未用 import 可能不影响 javac，但 `editorSurfacesUseOnlyInterfaces` 及 Rule 1 扫 FQN 字符串/import，务必删干净）。
- 若 `Rule 1` 报 `Stale RULE1_ALLOWED entries`，说明你消灭了旧违规：**把那几条 stale 条目从 `RULE1_ALLOWED` 删掉收缩白名单**（只准删，不准加），这正是期望行为！
- 全局搜 `getDeclaredMethod`、`getDeclaredField` 和反射字符串 `Class.forName`，检查参数类型或类名是否因接口抽取改变，同步修测试（并真机跑对应测试验证，不要只看编译过）。

### Step 6：补测试与扩大门禁覆盖面（只增不减）
- domain 接口写纯 JUnit 测试：`new XxxImpl()` 直接测，或给仓储接口写内存 fake 实现测业务会话，不依赖模拟器。
- 新建 UI 包时：把包加进 `ArchRulesTest.D3_IN_SCOPE_UI_PACKAGES`（禁止 `data.*` import）。
- 新建编辑器界面/面板（不在 `ui/editor`、`ui/database`、`ui/organizer` 目录下）时：把相对路径加进 `ArchRulesTest.EDITOR_DIP_SCOPE_FILES`（强制严格接口规则）。
- **严禁**为了让新代码通过测试而修改正则放宽检查、删除 `threeLayerRatchetsNeverShrinkOrGrow` 里的快照条目或扩大豁免。

### Step 7：执行验证（必须真实跑，报告 exit code 和测试数）
在仓库根目录执行：

```bash
# 1. 双 flavor 主代码编译
./gradlew :app:compileFullDebugJavaWithJavac :app:compileLiteDebugJavaWithJavac --console=plain

# 2. 改了 androidTest 或接口签名时，双 flavor 测试编译
./gradlew :app:compileLiteDebugAndroidTestJavaWithJavac :app:compileFullDebugAndroidTestJavaWithJavac -PeditorRegressionBuild --console=plain

# 3. 架构与规范硬门禁（必须 0 failures）
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.rules.Ste100ProseGateTest' --console=plain

# 4. 本次涉及包的 domain/UI JVM 单测（按实际包名替换通配）
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.domain.*' --console=plain

# 5. 涉及编辑器交互/反射/生命周期时，真机或模拟器跑对应仪器测试（指定 ANDROID_SERIAL）
ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=<完整测试类名>" --console=plain
```

> 模拟器卫生提醒：跑真机前用 `adb -s <serial> shell dumpsys activity activities | grep ResumedActivity` 确认设备没被别的仪器测试应用（如外部 `com.legado.app.debug.test`）占用前台；否则会出现 `MainActivity` 45s 启动超时假失败。所有 git 提交只留本地，**永不 push**。

---

## 6. 派生子代理（多 lane 并行）时的任务书模板

主智能体拆 lane 时，把下面模板原样放进子代理 prompt，并按该 lane 填好占位符：

```text
【必读标准】动手前先读 /app/MP-Manager/docs/THREE_LAYER_ARCHITECTURE.md（三层架构与全接口强制标准）。
【目标】把 <功能/引擎名> 按三层接口化，UI 只通过接口访问。
【允许改动的文件白名单（owner）】仅以下文件，以及可新增的 domain 接口文件：
  - <精确列出本 lane 拥有的 UI/引擎文件>
  - app/src/main/java/io/github/abdurazaaqmohammed/app/ServiceLocator.java（仅允许插入新 getter，不得改其他 lane 的行）
【ServiceLocator 插入锚点】只允许在 "<指定现有 getter 签名行>" 紧上方插入，不抢相邻 Javadoc。
【严禁】
  - 修改未列白名单的 src/main 文件；不新增 RULE1_ALLOWED / RULE_A_ALLOWED 条目（stale 条目要删）；
  - 接口里声明实例状态字段（接口必须是真 interface，不是 abstract class）；
  - UI 里保留 new *Impl、静态调 *Rules、具体引擎字段类型、data.* import；
  - push（只本地 commit）。
【必跑验证】双 flavor compile + ArchRulesTest + DesignRulesComplianceTest + 相关 domain 单测（命令见标准 §5 Step 7）。
【汇报要求】列出新增接口与方法签名、UI 残留 grep 计数（目标 0）、跑了哪些命令及 exit code、测试 XML 计数。
```

并行 lane 纪律：
- 不同 lane 的文件 owner 集合必须互不重叠；共享内核/接口文件指定唯一 owner。
- 各 lane 在独立 `git worktree` 上工作、本地提交，主智能体统一合并后跑一次全量 JVM 和定向真机回归。
- 合并后若 Rule 1 报 stale allowlist，统一由主智能体删掉失效条目并提交。

---

## 7. 硬门禁对照表（由代码强制，改规则前先跑它）

全部位于 `ArchRulesTest`（以及设计规范 `DesignRulesComplianceTest`、文案门禁 `Ste100ProseGateTest`）：

| 测试方法名 | 强制内容 | 豁免机制 |
| --- | --- | --- |
| `domainMayNotDependOnUiOrAndroidViews`（G1，新） | 全 `domain/`（含未来所有新包）不得引用 `...ui.`、`android.app/view/widget.*`、`androidx.appcompat`、`material` 等 | **零白名单** |
| `uiMayNotCallStaticRuleHelpers`（G2，新） | 全 `ui/`（含未来所有新包）不得出现 `XxxRules.方法(` 静态直调（小写接口实例调用不命中） | **零白名单** |
| `compositionRootExposesInterfacesOnly`（G3，新） | `ServiceLocator` 所有 `public` 方法返回类型不得以 `Impl` 结尾 | **零白名单** |
| `threeLayerRatchetsNeverShrinkOrGrow`（新） | `RULE1_ALLOWED.size() <= 302`、`RULE_A_ALLOWED.size() <= 196`；D3 的 9 个包、`EDITOR_DIP_SCOPE_*` 的目录与文件不得删减 | 白名单**只准缩、不准涨**；范围表**只准加、不准减** |
| `editorSurfacesUseOnlyInterfaces` | 编辑器 UI 面禁 `new *Impl`、禁规则/引擎静态调用、禁具体引擎字段/参数类型与 `new`（仅 `DexEditorSession` 内部组装 `DexTreePort` 豁免）、禁 `data.*` import | 范围由常量控制且只增不减 |
| `domainEditorStaysIndependent`（D1） | `domain/editor/**` 不得引用 `ui.**`、`data.editor.**` 及 `ANDROID_UI_TYPE` | 零白名单，含临时目录正反例自测 |
| `dataEditorStaysUiFree`（D2） | `data/editor/**` 不得引用 `ui.**` 和 Android UI 类型（含 `Context`） | 零白名单，含 fixture 自测 |
| `enrolledUiPackagesStayDataFree`（D3） | `D3_IN_SCOPE_UI_PACKAGES` 中的包不得引用 `data.**` | 新包应主动加入 D3 |
| `outsideCodeMayImportOnlyReApi`（Rule 1） | `re/` 外部只能引用 `re.api.*`；白名单条目必须与现存违规一一对应（清理旧边后报 stale 要求删条目） | 上限冻结 302 条，只减不增 |
| `featureDomainsDeclareNoMainUi` 等 Rule A 系列 | `feature`/`mcp`/`re` 不得声明/继承宿主主界面类 | `RULE_A_ALLOWED` 上限冻结 196 条 |

三条设计红线（比单条门禁更重要）：
1. **不要为了让测试变绿而改松门禁正则或删门禁。** 门禁失败是在指出分层错了；正确修法是把依赖挪到接口后面。
2. **接口不等于形式。** 把类名换成 `abstract class` 留公开字段、或者在 `interface` 里放 `static HashMap` 当共享状态，都属于绕过架构，评审时必须打回。
3. **门面与接口命名保持领域语义。** 允许 `HexHistory`、`PagedDocument` 这种无 `Port` 后缀的接口名；只要它在 `domain`、是纯 `interface`、UI 不碰实现类即可。

---

## 8. 提交前自检清单（智能体逐条打勾）

- [ ] 我读过本文件，新代码按 UI / domain / data 分层落位，没有塞进 `util/` 或 Activity 私有静态方法里。
- [ ] UI 代码里没有 `new *Impl(`、没有 `*Rules.` 静态调用、没有具体引擎字段类型、没有 `data.*` import。
- [ ] 新增接口都在 `domain/`（或明确的 `re/api` 门面），且是 `interface` 而不是带实例字段的 `abstract class`。
- [ ] `ServiceLocator` 新增 getter 返回接口类型，插入位置没抢别人的 Javadoc。
- [ ] 涉及 `re.apk.*` 的能力走了 `ReGateway` / `DefaultReGateway` 桥接，没有加 `RULE1_ALLOWED`。
- [ ] 清理旧依赖后顺手删掉了因此失效（stale）的白名单条目。
- [ ] 纯 JVM 工具类没有调用 `ServiceLocator.get()`，而是用了接口类型 `static final` 字段或构造器注入。
- [ ] 文档修改/保存走 `EditorSession` 和显式保存契约，没有旁路写文件或双 dirty 标志。
- [ ] 反射测试（`getDeclaredMethod` 参数类型、字段类型）已同步并真实执行验证，不只是编译通过。
- [ ] 跑过编译、ArchRulesTest（含新全局门禁与棘轮）、DesignRulesComplianceTest、Ste100ProseGateTest 及相关业务单测，全部为 0 failures。
