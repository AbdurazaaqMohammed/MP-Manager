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

### 2.2 独立文件夹垂直切分规范（编辑器、阅读器、查看器、播放器通用）

**仿照编辑器家族的做法：每一种产品形态一个大类目录，下面每一个具体业务家族再独立拥有自己的三层子文件夹。**
不允许把 PDF 阅读、EPUB 阅读、图片查看、音乐播放、视频播放全部平铺堆在同一个文件夹里互相引用。

| 形态类别 | UI 层（界面、控件、Adapter） | Domain 层（接口、模型、会话、规则接口） | Data 层（存储、文件/库适配实现） | family 示例 |
| --- | --- | --- | --- | --- |
| **编辑器 editor** | `ui/editor/<family>/` | `domain/editor/<family>/` | `data/editor/<family>/` | `dex`、`text`、`hex`、`arsc`、`sqlite` |
| **阅读器 reader**（文档/电子书阅读） | `ui/reader/<family>/` | `domain/reader/<family>/` | `data/reader/<family>/` | `pdf`、`epub`、`office`、`comic`、`library` |
| **查看器 viewer**（媒体/结构/网页查看预览） | `ui/viewer/<family>/` | `domain/viewer/<family>/` | `data/viewer/<family>/` | `image`、`web`、`elf`、`bytecode` |
| **播放器 player**（音频/视频播放） | `ui/player/<family>/` | `domain/player/<family>/` | `data/player/<family>/` | `audio`、`video`、`media` |

配套放置规则：

- **布局 XML**：`res/layout/<category>_<family>_*.xml`（例如 `reader_pdf_page.xml`、`player_video_controls.xml`）。
- **测试目录**：镜像三层结构（`app/src/test/.../domain/<category>/<family>/`、`app/src/androidTest/.../ui/<category>/<family>/`）。
- **同类共享内核**：`domain/<category>/core/` 只放该大类多个 family 共用的接口和纯值模型；禁止把具体页面或具体 family 的实现塞进 `core/`。
- **播放器 Service / 引擎**：后台播放引擎（如复用 `PlaybackEngine`/`PlayerManager`）包在 `domain/player/<family>/` 接口背后；UI 侧的播放控制页、迷你播放条放 `ui/player/<family>/`，存储播放列表/进度放 `data/player/<family>/`。
- **实现类不住 UI 包**：`ui/` 下禁止声明任何 `*Impl` 类（`uiMayNotContainOrInstantiateImpls` 全局硬卡）。引擎实体保留在既有业务引擎包或 `data/` 实现包，UI 只见接口。
- **组合根唯一**：所有类别的接口实例统一从 `ServiceLocator`（或跨 `re` 边界的 `ReGateway`）获取，禁止在 `ui/reader`、`ui/player` 等目录自建静态定位器。

存量与增量边界（重要）：
- 现有的平铺界面（如 `ui/viewer/PdfViewerActivity.java`、`MediaPlayerActivity.java`、`feature/reader/*`）暂时保留原路径，避免破坏 `AndroidManifest` 和跳转 Intent。
- **新建**阅读器界面必须建在 `ui/reader/<family>/`，**新建**播放器界面必须建在 `ui/player/<family>/`：这两个根目录下**禁止直接平铺 `.java` 文件**，门禁自动拦截。
- **新建**查看器界面必须建在 `ui/viewer/<family>/` 独立子文件夹（参考已合规的 `ui/viewer/image/`），该子文件夹自动被禁 `data.*`、禁 `new *Impl` 规则覆盖；不要再往 `ui/viewer/*.java` 根目录平铺新界面。
- 迁移存量某个 family（例如把 PDF 阅读整理成 `reader/pdf`）时，按**整个垂直切片**搬：UI 进 `ui/reader/pdf/`、接口进 `domain/reader/pdf/`、存储适配进 `data/reader/pdf/`，同步改 `AndroidManifest.xml` 和 Intent 目标并真机跑测。

### 2.3 复用已有代码铁律（Reuse First）与零绕过铁律

**复用优先：尽量使用已有代码，绝不为了套架构把已验证的算法重写一遍或复制粘贴一份。**
1. 写 `*Impl` 或包装端口前，先在仓库里搜现成实现：解析器、转换器、引擎类（如 `ClassTree`、`ArscData`、`PagedTextFile`、`PlaybackEngine`、`PlayerManager`、`ReaderEngine`、`PdfPageEngine`）和已有工具类。
2. 实现类的正确姿势是**直接实现接口并委托已有方法**，算法逻辑零重写：
   - 例：`ArscData.ArscDataLoaderImpl` 的方法体直接 `return ArscData.configLabel(tb);` 委托原静态方法。
   - 例：`HexUndoHistory implements HexHistory` 直接在原类上实现接口，不重写撤销算法。
   - 例：`ClassTree implements DexTreePort`，`DexTreeFactory` 只是创建并返回已有的 `ClassTree`。
   - 例：`DefaultReGateway.arscDataLoader()` 直接 `return new ArscData.ArscDataLoaderImpl();`。
3. 复用仓库已有公共基础设施，不平行造第二套：
   - 定位/装配只复用 `ServiceLocator` 和 `ReGateway`，不自建 `XxxManagerHolder`、`ServiceRegistry2`。
   - 文档编辑复用 `EditorSession`、`EditorDocument`、`EditBatch`、`DocumentRepository`，不自造第二套文本 undo 栈。
   - 后台任务复用 `AppExecutors`（`DesignRulesComplianceTest` 本就禁止随意 new Thread/Executor/Handler）。
   - 对话框用 `BaseDialog.builder(...)`，提示用 `MpFeedback`（`DesignRulesComplianceTest` 强制）。
4. 接口抽取允许做的改动只有：加 `interface`、加接口方法签名与 getter、补 `@Override` 委托、搬纯值 DTO 到接口/domain 包。抽取后必须跑原有单元测试和真机测试证明行为逐字未变。

**零绕过铁律（以下任何一条都视为架构违规，门禁或评审必须打回）：**
- 消费者（UI 界面、Adapter、Fragment、Session 持有方、非 Android 辅助类）文件里**不允许出现任何 `*Impl` 类名或字样**（含 `import`、字段/参数/局部变量类型、泛型、强转、`instanceof`、全限定名 `new a.b.FooImpl()`、`Class.forName("...FooImpl")` 字符串）。
  - `ArchRulesTest` 对全部编辑器消费者用 `\b[A-Z]\w*Impl\b` 扫描，`ui/` 全局禁 `new` 任何 `*Impl`（含 FQCN 写法）和声明 `*Impl` 类。
- 消费者文件里**不允许出现具体引擎类名**（`ClassTree`、`ArscData`、`HexUndoHistory`、`PagedTextFile`、`EditorSessionImpl`、`EditorDocumentImpl`），哪怕是局部变量、强转 `(ArscData) x` 或字符串——只用 `ArscDataPort`、`DexTreePort` 等接口。
- **禁止跨 Activity 静态调用读写业务状态**（例如 UI 直接调 `ArscTranslationActivity.getSessionData(id)`、`markSessionDirty(id)`）。会话查询和脏标记已收进 `ArscDataLoader` 接口（`sessionData`、`markSessionDirty`），UI 统一走 `ServiceLocator.get().arscDataLoader()`。Intent 的 `createIntent` 静态工厂不属于状态访问，可保留。
- **禁止纯 JVM 类自行 `new Impl`**：非 Android 纯 JVM 辅助类用接口自带的 `XxxRules.defaultInstance()` 静态工厂方法（由 domain 接口内部组装默认实现），既不需要 Android 环境，也不在消费者文件里出现 `Impl`。

---

## 3. 五种标准接线模式（照抄编辑器真实实现）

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

第 4 步补充：**纯 JVM 非 Android 工具类**用接口的 `defaultInstance()` 静态工厂（踩坑实录）。
- 适用对象：会在普通 JUnit 单测里直接调用、不经 Android 启动流程的纯 Java 辅助类（参考 `ThemePackEditorColors`、`ClassAccessEditor`、`ClassAnnotationEditor`）。
- 这类类**不要**调 `ServiceLocator.get()`：单测没执行 `App.onCreate`，会抛 `ServiceLocator.init() not called`。
- 若外层有 `catch (Exception)`，异常还会被吞掉，导致功能静默失效、界面拿到未处理的原数据！
- 这类类也**禁止自己写 `new XxxImpl()`**（含 FQCN 写法，属于绕过组合与封装）。
- 正确做法：在 `domain` 接口里声明一个 `static 接口名 defaultInstance()` 工厂方法（方法体 `return new XxxImpl();` 写在 domain 接口内部），消费者只通过接口类型和该接口方法拿到实例：

```java
// 在 domain/editor/theme/ThemeColors.java 接口内部：
static ThemeColors defaultInstance() {
    return new ThemeColorsImpl();
}

// 消费者文件（如 ui/common/theme/ThemePackEditorColors.java:74）：
private static final ThemeColors THEME_COLORS = ThemeColors.defaultInstance();
// 字段类型是接口，文件里 0 个 Impl 字样，纯 JUnit 无需 Android 初始化即可运行
```

> 规则小结：Android UI 组件用 `ServiceLocator.get().xxxRules()`；非 Android 纯 JVM 辅助类用 `Xxx.defaultInstance()`（或构造器注入接口）。两者返回的都是接口，消费者从不接触实现类。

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
private DexTreePort tree;   // DEX 类树也走工厂接口创建（DexEditorSession.load()）

// 创建时走工厂接口（参考 DexEditorSession.obtainEditorSession）
EditorSessionFactory factory = ServiceLocator.get().editorSessionFactory();
session = factory.create(new DocumentId("dex:" + documentKey), initialText);

PagedDocumentFactory pf = ServiceLocator.get().pagedDocumentFactory();
paged = pf.create(sourceFile, sessionDir, PagedDocument.DEFAULT_PAGE_CHARS);

// DEX 引擎实例也经工厂接口组装（参考 DexEditorSession.load() 与 DexTreeFactory）：
DexTreePort tree = ServiceLocator.get().dexTreeFactory().create(paths, cacheDir);
```

要点：
- 工厂接口和 `create` 的参数/返回值只用 `java.*` 与 `domain` 类型（`File`、`String`、`DocumentId` 等），不要出现 `Activity`/`Context`。
- 跨页搜索之类的引擎方法如果参数原本写死具体类（如 `PagedSearch.findAll(PagedTextFile, ...)`），把方法收进 `PagedDocument` 接口里委托调用，避免 UI 强转回具体类（`PagedDocument.search` 就是这么做的）。
- 非 Android 的 ViewModel/会话容器（如 `DexEditorSession`）需要被纯 JVM 单测直接构造时：把 `XxxFactory` 接口放进构造器参数显式注入，测试传测试用 lambda/实现即可，不要在构造器里硬调 `ServiceLocator.get()`。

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
   - 若嵌套 DTO 已搬进接口（如 `ArscDataPort.Node` 被 `ArscData` 继承），Adapter 里也写 `ArscDataPort.Node`（参考 `ArscTreeAdapter.java`），不要写 `ArscData.Node`。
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
| 纯 JVM 辅助类取规则 | 接口字段里写 `new ThemeColorsImpl()`（含 FQCN 写法） | `private static final ThemeColors C = ThemeColors.defaultInstance();`（`ThemePackEditorColors`） |
| DEX 会话容器建引擎 | 在 `DexEditorSession` 里 `new ...ClassTree(...)` | 构造器注入 `DexTreeFactory`，`load()` 调 `dexTreeFactory.create(...)`（`ServiceLocator.dexTreeFactory()` 组装） |
| 跨界面查会话/标脏 | UI 静态调 `ArscTranslationActivity.getSessionData(id)` | `ServiceLocator.get().arscDataLoader().sessionData(id)` / `markSessionDirty(id)`（`TranslationModeActivity`） |
| 让测试暂时绿 | 往 `RULE1_ALLOWED` / `RULE_A_ALLOWED` 加一条 | 禁止！去改走 `domain` 接口或 `ReGateway`（`threeLayerRatchetsNeverShrinkOrGrow` 会拦截） |

### 4.1 非编辑器参考实现：Reader 阅读器垂直切片（已落地）

Reader 是非编辑器模块的首个完整样板。它同时完成了三层独立目录、严格接口访问和上帝类拆分。

| 层 | Reader 参考位置 | 内容 |
| --- | --- | --- |
| UI | `ui/reader/library/`、`book/`、`pdf/`、`epub/`、`office/` | 5 个 Activity 均不超过 400 行；Adapter 与对话框逻辑拆为同包小类 |
| Domain | `domain/reader/core`、`engine`、`library`、`settings`、`pack`、`tts`、`pdf`、`epub`、`rules` | 纯接口与纯值 DTO；只引用 `java.*` 与同模块 domain 类型 |
| Data | `data/reader/store`、`settings`、`pack`、`tts`、`engine`、`pdf`、`epub` | 委托原有存储与引擎类；`Context` 与 `SharedPreferences` 只在本层内部出现 |
| 组合根 | `ServiceLocator` 的 `reader*` / `quoteMarkupRules` / `pdfRenderSessionFactory` / `epubBookPortFactory` getter | 全部返回接口；`readAloud` 与 `readerLibraryRepository` 每次返回新实例，调用方在屏幕内取一次复用 |

拆上帝类与多 lane 并行的实战经验（后续 Player、Viewer 等模块直接照用）：

- 先用单写者把几千行的 Activity 拆成独立小文件，再派多条 lane 并行改接口。同一个大文件绝不能同时分给两个子代理改。
- 把多个 Controller 共享的字段（如设置、存储、文档状态）先由主智能体统一换成接口类型，冻结跨类方法签名后再并行。这样每条 lane 各自编译都能独立通过，合并零冲突。
- DTO 类名和字段名与原存储 DTO 保持一致，UI 只需换 import 和字段类型。这样字段访问代码一行都不用改，回归风险最小。
- 简单键值偏好用 domain 键值接口包装同一个默认 SharedPreferences。key 和值不变，UI 里不再出现 `SharedPreferences` 和 `.edit().apply()`。
- 每个新拆出的规则或端口配纯 JUnit 契约测试；另加反射纯净度测试，禁止 domain 接口签名以后偷偷引入 Android 或实现类类型。

---

### 4.2 第二轮非编辑器全量接口化（Player / Viewer / 工具模块，已落地）

在 Reader 样板之后，Player、查看器、对比、APK 工具、网络、系统工具、加密、主设置、回收站与 MCP 也按同一三层标准完成了接口接入。

| 模块 | UI 层（已独立目录或原包接口化） | Domain 接口位置 | 组合根入口（全部返回接口） |
| --- | --- | --- | --- |
| 播放器 | `ui/player/media/`（Activity、迷你播放、Service、队列与 PiP 均已接入） | `domain/player/media`（`PlayerSessionPort`） | `playerSession()` |
| 图片 / Rive 查看器 | `ui/viewer/image/`、`ui/viewer/rive/` | `domain/viewer/image`、`domain/viewer/rive` | `imageViewerPort()`、`riveViewerPort()` |
| Web 预览 | `ui/viewer/web/`（5 个页面已迁入独立目录） | `domain/viewer/web` | `webPreviewPort()` 等 3 个接口 |
| RE 只读查看器 | `re/bytecode`、`re/dex`、`re/ui` 原包内接口化 | `domain/viewer/{bytecode,dex,nativecode}` | `viewerRe*Port()`（经 `ReGateway` 桥接） |
| 对比工具 | `re/compare`、`re/ui/ElfCompareActivity` | `domain/compare/*` | `compare*Diff()`、`compareRules()` |
| APK 工具 | `feature/apk`（含 Flutter 与提取/安装/优化/信息弹窗） | `domain/apk/{extract,optimize,tools}` | `apkExtract*`、`apkOpt*`、`apkTools*` |
| 网络传输 | `ui/network/*` | `domain/network/*` | `net*Port()` |
| 系统工具 | `appops`、`shell`、`logcat`、OCR、存储进程、工具中心等 | `domain/tools/*` | `tool*Port()` / `toolCatalog*` |
| 加密 / 主设置 / 回收站 / MCP | 原界面类已接入对应仓储与算法接口 | `domain/crypto`、`domain/settings/main`、`domain/recyclebin`、`domain/mcp/tools` | `cryptoFilePort()`、`appSettingsPrefs()`、`recycleBinRepository()`、`mcpTool*` |

组合根与桥接接线统一自动生成的工程经验（适合大规模并行改造）：

- 大规模并行时先由端口子代理各写各的新 `domain` 与 `data` 或 `re/impl` 目录，不让它们直接改 `ServiceLocator` 或 `ReGateway`。
- 约定实现类构造器统一只收一个 `Context` 或无参，并用机器可读清单汇报 getter 名、接口类型和返回表达式。主智能体用一个脚本生成全部组合根代码，一次编译冻结后所有 UI lane 都直接可用。
- 调用 `re.*` 引擎的桥接实现放在 `re/impl/<模块>/` 下，经 `ReGateway` 暴露接口；`ServiceLocator` 通过 `ReGatewayHolder` 调用它们，既守 Rule 1 又守零静态注册规则。
- `feature` 工具类里常被适配器底层直接调用的纯静态算法类必须保持原方法体不变，只把上层界面和对话框切到接口，防止循环委托造成栈溢出。
- 并行改界面时冻结跨类方法签名：只改方法体内部与私有字段类型。全部合并后再统一做一轮编译、门禁 stale 清理与真机测试，避免边改边测反复重启模拟器。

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

- Gradle 缓存提醒：只改文档时，单测可能因未声明文档输入而显示 `UP-TO-DATE` 假绿。跑门禁测试请加 `--rerun-tasks` 强制真执行。
- 模拟器卫生：跑真机前先查前台 Activity 没被其他测试应用占用，避免 `MainActivity` 45s 启动超时假失败。提交只留本地，永不 push。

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
| `domainMayNotDependOnUiOrAndroidViews`（G1） | 全 `domain/`（含未来 `domain/reader`、`domain/player` 等新包）不得引用 `...ui.` 和 Android UI 类 | **零白名单** |
| `uiMayNotCallStaticRuleHelpers`（G2） | 全 `ui/` 不得调 `*Rules.静态业务方法(`；仅放行接口工厂 `defaultInstance()`（小写实例调用不命中） | **零白名单** |
| `compositionRootExposesInterfacesOnly`（G3） | `ServiceLocator` 所有 `public` 方法（含内部匿名类方法）返回类型不得以 `Impl` 结尾 | **零白名单** |
| `uiMayNotContainOrInstantiateImpls`（新） | 全 `ui/`（含未来 `ui/reader`、`ui/player`）禁 `new` 任何 `*Impl`（含 FQCN `new a.b.Impl(`）及声明任何 `*Impl` 类 | **零白名单** |
| `readerViewerPlayerFoldersUseThreeLayers`（新） | `data/{reader,viewer,player}/` 禁 `ui.*`；`ui/reader`、`ui/player` 必须有 `<family>/` 子目录且无根目录平铺文件、禁 `data.*`；`ui/viewer/<family>/` 子目录禁 `data.*` 和 `new *Impl` | **零白名单，新建目录自动纳管** |
| `readerPackagesUseOnlyInterfacesAndStaySmall`（新） | `ui/reader` 禁 `feature.*`、禁 `data.*`、禁 `SharedPreferences`/`PdfRenderer` 直用、禁具体引擎与存储类名；`ui/reader` 与 `domain/reader` 所有文件 ≤800 行且 Activity ≤400 行 | **零白名单**，已纳入 D3 与严格接口范围 |
| `ReaderDomainPortPurityTest`（`src/test` 纯反射测试） | 扫描 `domain/reader` 全部接口与值类型，禁方法参数/返回/异常类型含 `feature/data/ui`、禁 `Context`/`SharedPreferences`/Android UI 与 `*Impl` 返回、禁可变集合常量字段 | **零白名单**，新增接口自动被扫描覆盖 |
| `threeLayerRatchetsNeverShrinkOrGrow` | `RULE1_ALLOWED.size() <= 69`、`RULE2_ALLOWED.size() <= 9`、`RULE_A_ALLOWED.size() <= 186`；D3、`EDITOR_DIP_SCOPE_*` 只增不减；`KNOWN_UI_ENGINE_IMPL_FILES` 锁死为固定 2 个文件 | 白名单**只准缩不准涨**；范围只增不减；实现豁免恒为 2 个 |
| `editorSurfacesUseOnlyInterfaces`（已收紧） | 111+ 个编辑器消费者文件中：禁任何 `*Impl` 词（含 FQCN/强转/字符串）、禁规则/引擎静态业务调用、禁具体引擎类名（字段/参数/局部/泛型/强转全禁）、禁 `data.*` FQN。**无任何单文件行为豁免**（`DexEditorSession` 也已改为接口工厂） | 消费者零豁免；仅 2 个历史引擎实现源文件本身不作为消费者扫描 |
| `domainEditorStaysIndependent`（D1） | `domain/editor/**` 不得引用 `ui.**`、`data.editor.**` 及 `ANDROID_UI_TYPE` | 零白名单，含临时目录正反例自测 |
| `dataEditorStaysUiFree`（D2） | `data/editor/**` 不得引用 `ui.**` 和 Android UI 类型（含 `Context`） | 零白名单，含 fixture 自测 |
| `enrolledUiPackagesStayDataFree`（D3） | `D3_IN_SCOPE_UI_PACKAGES` 中的包不得引用 `data.**` | 新建 `ui/<category>` 包应主动加入 D3 |
| `outsideCodeMayImportOnlyReApi`（Rule 1） | `re/` 外部只能引用 `re.api.*`；白名单条目必须与现存违规一一对应（清理旧边后报 stale 要求删条目） | 上限冻结 69 条，只减不增 |
| `featureDomainsDeclareNoMainUi` 等 Rule A 系列 | `feature`/`mcp`/`re` 不得声明/继承宿主主界面类 | `RULE_A_ALLOWED` 上限冻结 186 条 |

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
