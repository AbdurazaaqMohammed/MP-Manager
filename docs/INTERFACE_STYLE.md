# Interface style standard

Status: mandatory standard for interface design across the three layers.

Read this document with `docs/THREE_LAYER_ARCHITECTURE.md`.
Apply these rules to every new port, adapter, and callback.
The rules make existing project conventions checkable.
For call examples and new-feature separation steps, read [DEVELOPER_INTERFACE_GUIDE.md](DEVELOPER_INTERFACE_GUIDE.md).

## 1. Scope

These rules cover interfaces between UI, domain, and data.
They also cover engine callbacks and service wiring.
They do not cover widgets or layout structure.
See `docs/UI_STANDARD.md` for UI control rules.

## 2. Naming rules

New cross-layer domain interfaces end with `Port`.
Data implementations of those interfaces end with `PortImpl`.
Examples: `UiPrefsPort` and `UiPrefsPortImpl`.

Established domain concepts keep their semantic names.
`EditorSession` and `DocumentRepository` keep those names.
Do not rename a concept only to add a suffix.
The architecture standard already names these contracts.

Use `record` for data models.
Records are immutable and carry data only.
Use a `final class` when an object owns behavior and state.
Do not put Android types in a model.

## 3. Dependency direction

Define every cross-layer interface in `domain/`.
Write the interface from the consumer's point of view.
The data layer implements domain ports.
The UI layer only consumes domain ports.
Do not define cross-layer business interfaces in UI.
Put engine callback interfaces in `domain/`.

UI code must not import data implementation classes.
`ArchRulesTest` enforces these directions.
Do not add allow-list entries for new violations.
Only the composition root knows both sides.

## 4. Getting instances

Get cross-layer instances through `ServiceLocator.get()`.
Call a locator method that returns the interface type.
The locator creates a stateless adapter on each call.
Example: `ServiceLocator.get().uiPrefs()` returns a `UiPrefsPort`.

Pure in-memory domain implementations may expose `defaultInstance()`.
Use that factory when the logic needs no Android context.
`CompareRules.defaultInstance()` follows this pattern.

Never call `new XxxPortImpl(...)` from UI or business code.
Only the composition root may construct implementations.
`app/ServiceLocator.java` is that composition root.
NOTE: Cache a stateful instance only when it is thread-safe.

## 5. Method signature rules

Keep Android UI types out of domain signatures.
Never put `android.content.Context` or `android.view.View` in a port.
Never put data or feature implementation types in a port.

Return immutable models or `List` from port methods.
Convert storage records into domain models inside the data layer.

Report errors with typed results.
Use result types like `Success`, `NotFound`, or `SaveFailed`.
Do not return UI strings from business methods.
The UI layer turns result codes into display text.

Keep preference keys in private constants inside the data implementation.
Never pass a preference key as a method parameter.
Exception: generic key-value ports may accept a key parameter.
That exception covers only the framework's existing generic store API.
`AppSettingsPrefsPort` is the current generic exception.
New typed settings must use named methods instead.

## 6. Compliant and violating examples

The compliant example mirrors the real `UiPrefsPort` shape.
Read it before you write a new port.

```java
// domain/settings/main/UiPrefsPort.java — no Android types here
public interface UiPrefsPort {
    /** Row scale percentage, clamped to 60..140. */
    int scale();
    /** Saved folder transition animation mode. */
    String folderAnim();
}
```

```java
// data/prefs/UiPrefsPortImpl.java — Context and keys stay here
public final class UiPrefsPortImpl implements UiPrefsPort {
    private final Context ctx;
    public UiPrefsPortImpl(Context c) { this.ctx = c.getApplicationContext(); }
    @Override public int scale() { return UiPrefs.getScale(ctx); }
    @Override public String folderAnim() { return UiPrefs.folderAnim(ctx); }
}
```

```java
// app/ServiceLocator.java — the only legal construction site
public UiPrefsPort uiPrefs() {
    return new UiPrefsPortImpl(appContext);
}
```

```java
// ui — consume the interface through the locator
UiPrefsPort prefs = ServiceLocator.get().uiPrefs();
int scale = prefs.scale();
```

The violating example breaks the rules on purpose.
Each break carries a comment.

```java
// VIOLATION: Context and a key parameter in the port
public interface BadPrefsPort {
    int scale(android.content.Context ctx, String key);
}
```

```java
// VIOLATION: UI constructs the data implementation directly
BadPrefsPort port = new BadPrefsPortImpl(ctx);
int scale = port.scale(ctx, "row_scale");
```

## 7. Landing checklist

Run this list for every new interface.
Fix every failure before you merge the change.

1. Naming: the port ends with `Port`, the implementation ends with `PortImpl`.
2. Signatures: no `Context`, `View`, or implementation types in the port.
3. Context: no Android context reaches a domain signature.
4. Models: data models are records; behavior objects may be final class.
5. Wiring: the locator method returns the interface and builds the adapter.
6. Migration: enroll the migrated ui package in gate D3.
   Add the package to `D3_IN_SCOPE_UI_PACKAGES` in `ArchRulesTest`.
   This makes the no-data-import rule apply at once.
Record new public ports in `docs/PUBLIC_APIS.md`.
Keep `ArchRulesTest` green after every change.