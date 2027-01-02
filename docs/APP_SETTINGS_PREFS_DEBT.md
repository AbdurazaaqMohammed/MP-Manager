# AppSettingsPrefsAdapter: business logic in a data adapter

Status: recorded debt. This document changes no code.

## 1. Fact

`mp-data/src/main/java/io/github/abdu/data/settings/main/AppSettingsPrefsAdapter.java` implements `AppSettingsPrefsPort`.
The adapter has 709 lines and 120 interface methods.
It contains logic of three kinds. The three-layer standard assigns that logic to the business layer.

## 2. Kind 1: a business workflow

Lines 598 to 640 hold `bottomBarButtons` and `setBottomBarButtons`.
They parse raw strings, apply `BottomBarItemRules`, detect the default set, and serialize the result.
This is a business workflow. It runs inside the data layer.
The domain port `BottomBarItemsPort` already exists for this state.

## 3. Kind 2: wire-format translation

The port passes raw strings: `String channel`, `String mode`, and `List<String> rawItems`.
The adapter must parse them.
Examples: `channelOf(String)` at lines 149 to 162, and `setWorkingMode` at line 90.
The string contract of the port pushes this translation into the data layer.

## 4. Kind 3: null-value defaults

The adapter replaces null with a default before it stores a value.
Examples: `setConflictNamingStyle` at line 465, `setStartupMode` at line 498, and `setInstallerCustomPackage` at line 593.
Part of this is storage normalization. Part of this is policy.

## 5. Cause

The adapter started as a settings facade. It existed before the three-layer standard.
The package move carried each method body verbatim.
`AppSettingsPrefsPort` grew by addition: 121 methods in 7 sections.
Each new setting added string methods, and the parser landed in the only implementation class.

## 6. Remediation plan (one separate slice)

1. Move the bottom bar read and write workflow into a business service. The service implements `BottomBarItemsPort`.
2. Replace the raw string parameters of the port with domain enumerations. Move each parser into the business layer.
3. Decide each null default. Storage normalization stays. Policy moves.
4. Remove the 19 methods that duplicate `UiPrefsPort` and `ListPrefsPort`. Point each caller at the existing ports. 67 files reference `AppSettingsPrefsPort`.

## 7. Relation to the 600-line campaign

The campaign moves bodies verbatim. It cannot repair this debt.
The campaign leaves this file out of the split queue until the remediation slice lands.
`FileLineCapsRatchetTest` keeps the frozen cap of this file.

## 8. Verification of the remediation slice

Run the 6 compile gates, the app unit tests, `ArchRulesTest`, and the app full debug assembly.
