# Package Rename Guide

## Purpose

Rename a Java package across the repository.
Use a semantic tool. Do not use regex scripts for renames. See AGENTS.md section 4.

The tool is the Moderne CLI. It runs the OpenRewrite recipe `org.openrewrite.java.ChangePackage`.

## Tool Install

Run these commands once per machine. They write only to `/tmp/opencode/tools`.

```bash
export MODERNE_CLI_HOME=/tmp/opencode/tools/moderne
mkdir -p "$MODERNE_CLI_HOME"
curl -fsSL https://app.moderne.io/cli -o /tmp/opencode/tools/mod-cli-install.sh
bash /tmp/opencode/tools/mod-cli-install.sh
export PATH=/tmp/opencode/tools/moderne/bin:$PATH
mod --version
mod config recipes jar install org.openrewrite:rewrite-java:RELEASE
```

The installer downloads the CLI distribution on first run.
The recipe catalog needs one JAR install. This step needs network access.

## Prerequisites

Prepare the repository before the run.

1. Add a git remote. Use a public GitHub URL. The CLI checks open source status through GitHub.
2. Add a `LICENSE` file at the repository root. The CLI requires a license for recipe runs.
3. Commit the whole tree. The CLI builds Lossless Semantic Trees from committed state.

A dummy remote is enough. Example: `https://github.com/openrewrite/rewrite.git`.

## Command Template

Run the commands from the repository root.

```bash
export PATH=/tmp/opencode/tools/moderne/bin:$PATH
export MODERNE_CLI_HOME=/tmp/opencode/tools/moderne
export JAVA_HOME=/usr/lib/jvm/default

mod build .
mod run . --recipe=org.openrewrite.java.ChangePackage \
  -P oldPackageName=io.github.abdu.re \
  -P newPackageName=io.github.abdu.orx \
  -P recursive=true
mod git apply . --last-recipe-run
```

`mod build` produces the LST. `mod run` produces a patch only. `mod git apply` applies the patch.
Set `recursive=true` to rename subpackages too. The default is `false`.

## Coverage

The recipe covers Java sources only. It changes:

- `package` declarations.
- `import` statements, including nested forms like `Outer.Inner`.
- Inline fully qualified class names in Java code.
- File locations. The tool moves files to the new package directory.

## Not Covered

The recipe does not change these. Fix them by hand or with IDE rename.

- `AndroidManifest.xml` package and activity names.
- `res` XML custom view tags.
- Proguard keep rules that name classes.
- JNI export names and prebuilt `.so` files.
- Kotlin sources.
- String literals used for reflection.
- Test packages. Move test classes with their package. They keep package-private access.

## Verification Checklist

Run these checks after the rename.

1. Compile all six variants. Use the module build gates.
2. Run the rules test scan. Confirm the scan root is not empty.
3. Scan XML, manifest, and proguard files for the old package name.
4. Grep the source tree for the old package name. The count should be zero.

## Landing Rule

Land the rename as its own commit.
Do this after the feature merge. See AGENTS.md sections 4.10 and 4.11.
