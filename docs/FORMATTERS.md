# Python and Lua formatters

Structural indentation for the two script languages whose blocks are not
brace-delimited. Reachable through the editor's **Format** action when the
document uses `source.python` or `source.lua`.

## Why not ANTLR

A canonical Python/Lua pretty-printer needs a full parse tree, but the editor's
format action only needs to rebuild leading whitespace. Token spans are enough
for that, and shipping an ANTLR4 runtime plus two generated lexers would add
roughly 350 KB and a code-generation step for no behavioural gain on the task
the action performs. `ScriptIndentFormatter` is a hand-written scanner with the
same token-level guarantees the lexer would give: strings, comments and
multi-line literals are copied verbatim, so the formatter never rewrites code
it cannot parse.

## Rules

Unit is `SmaliIndentFormatter.INDENT_UNIT` (4 spaces); existing tabs become
spaces only inside leading whitespace that is rewritten. All bytes after that
leading whitespace are retained, including trailing spaces in comments and
multiline literal opening lines. String-only lines count as code; their
contents never act as block keywords or join adjacent keywords.

### Python

| Input | Effect |
| --- | --- |
| Logical line ending in `:` | Opens one level for the following lines. |
| `else:`, `elif …:`, `except …:`, `finally:`, `case …:` | Close one level for their own line, then open a new body. |
| Line starting while a bracket is open, or after a trailing backslash | Indented one level past the current block; its source column never dedents that block. |
| Source indentation smaller than the current block | Dedents back to the matching block, so already-correct code is stable. |
| Logical line ending in `:` while inside brackets | No block is opened (dict/slice literals are not headers). |
| `"""…"""` / `'''…'''` | Content and closing line are byte-for-byte; nothing inside is re-indented. |
| Comment-only line | Indented with the block (or the pending header body), text kept. |

### Lua

| Input | Effect |
| --- | --- |
| `function`, `then`, `do`, `repeat` | Open one level. |
| `end`, `until` | Close one level. |
| `else`, `elseif` | Close for their line, then open a new body. |
| `[[…]]`, `[=[…]=]`, `--[[…]]` | Only leading indentation on the opening line can change; literal/comment bytes, content lines and closing line are retained. |
| Line starting while a bracket is open | One level deeper than the block. |

## Failure behaviour

The formatter is conservative: if the input is malformed it is returned
unchanged instead of half-formatted.

- Stray closing bracket → unchanged.
- Unclosed string, long string or long comment at end of buffer → unchanged.
- Unclosed Lua block (`function` with no `end`) → unchanged.
- Python is allowed to end inside a block, because a snippet often does; only
  bracket and literal balance are enforced.
- Calling either formatter on its own output is idempotent.

Recognised as malformed is never destructive: the editor buffer keeps the
original text and the action is a no-op.

## Lua language support

`source.lua` was not reachable before this slice. Added:

- `assets/syntaxes/grammars/lua.tmLanguage.json` — comments (line, long),
  quoted strings, long-bracket strings, numbers, keywords, builtins,
  booleans/nil, function declarations and calls.
- `assets/syntaxes/configs/lua.json` — `--` comment, bracket/quote pairs,
  keyword indent rules, region folding markers.
- `languages.json` entry — grammar, config, name, scope.
- `UnifiedEditorFragment` — `.lua` maps to `source.lua`; the syntax picker
  lists Lua.

## Tests

Host (`ScriptIndentFormatterTest`): Python reindent from scratch,
source dedents, triple-quoted passthrough, bracket continuation, backslash
continuation, comment indent, malformed passthrough, Lua keyword blocks,
`repeat`/`until`, long strings and comments, malformed passthrough,
idempotency, and registry routing. Regression fixtures cover string-only list
and table lines, one-line and multiline docstrings, escaped triple quotes,
column-zero nested continuations, CRLF and trailing comment bytes, and Lua
keywords adjacent to strings and long comments. Each regression fixture also
checks formatting a second time.

`FormatterRegistryTest` covers both scopes; `StructuredCodeFormatterAndConfigsTest`
verifies every `languages.json` entry (now 15) has a loadable TM4E
configuration with folding and indentation rules.

Device (`ScriptFormatterDeviceTest`): the Lua
grammar and config are present in the APK and loadable by TM4E, both formatters
run under ART, and the registry resolves `source.lua`. The literal and
continuation regression fixtures also check expected output and idempotence
under ART.

The original three device cases passed on RMX3939 / Android 16 and
`:app:assembleFullDebug` was green before the regression repair. The added
regression cases require fresh host and device execution.

## Files

- `feature/editor/ScriptIndentFormatter.java` — scanner and rules.
- `feature/editor/FormatterRegistry.java` — scope mapping.
- `ui/editor/UnifiedEditorFragment.java` — `.lua` detection and syntax entry.
- `assets/syntaxes/grammars/lua.tmLanguage.json`,
  `assets/syntaxes/configs/lua.json`, `assets/languages.json`.
