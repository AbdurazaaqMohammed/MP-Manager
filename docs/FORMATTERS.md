# Code formatters

The editor's format action had structural formatters for JSON, XML and Smali
only. Brace languages were routed to a whitespace trim. This adds a formatter
registry and a real re-indenter for brace-delimited languages.

## Pieces

| Class | Role |
| --- | --- |
| `FormatterRegistry` | TextMate scope → `UnaryOperator<String>` mapping used by the Sora `AsyncFormatter` bridge |
| `BraceFormatter` | Line-preserving re-indenter for `{ }` languages |
| `CodeFormatter` | Document-level dispatch (`format`/`compress`) extended with the brace path |
| `StructuredCodeFormatter` | Sora bridge; now delegates scope lookup to the registry |

## Supported scopes

| Scope | Formatter |
| --- | --- |
| `source.smali` | `SmaliIndentFormatter` |
| `source.json` | `CodeFormatter.formatJson` (4-space) |
| `text.xml`, `text.html.basic` | `CodeFormatter.formatXml` (4-space) |
| `source.java`, `source.kotlin` | `BraceFormatter` |
| `source.js`, `source.jsx`, `source.ts`, `source.tsx` | `BraceFormatter` |
| `source.c`, `source.cpp`, `source.cs`, `source.go`, `source.rust`, `source.swift` | `BraceFormatter` |
| `source.css`, `source.scss`, `source.less` | `BraceFormatter` |

Unknown scopes return `null`; the editor keeps the document untouched.

`CodeFormatter.format` also dispatches by file extension for the toolbar path
(`.java`, `.kt`, `.js`, `.mjs`, `.cjs`, `.jsx`, `.ts`, `.tsx`, `.css`,
`.scss`, `.less`, `.c`, `.h`, `.cc`, `.cpp`, `.hpp`, `.cs`, `.go`, `.rs`,
`.swift`).

## BraceFormatter behaviour

- Reads line by line; rewrites only the leading whitespace and trims trailing
  spaces. No line is joined, split, or rewrapped, so tokens and comments are
  never moved.
- Depth comes from `{` and `}` scanned outside strings, character literals,
  template literals, line comments and block comments.
- A line whose first non-space character is `}` is indented one level less than
  the current depth, so closers align with their opener.
- Blank lines stay blank (no trailing spaces added).
- CRLF input is normalised to LF.
- If depth ever goes negative the input is returned unchanged: a stray `}`
  means the file cannot be trusted to be structurally sound.
- A line that starts inside a multi-line string literal (a JS template
  literal, for instance) is emitted verbatim, because its leading whitespace is
  part of the string value.
- Known limit: a JavaScript regular-expression literal containing braces is
  scanned as code.

## Tests

- `BraceFormatterTest` (12) — nested blocks, closer alignment, braces inside
  strings/chars, escaped quotes, line comments, multi-line block comments,
  multi-line template literals kept verbatim, blank lines, CRLF input, custom
  and blank indent units, idempotence, stray `}` safety.
- `FormatterRegistryTest` (7) — every supported scope resolves, unknown scopes
  return null, `source.json` does not match the JS branch (substring trap),
  document routing for `.java` and `.json`, idempotence, unbalanced input
  safety.
