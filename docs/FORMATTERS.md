# Python and Lua formatters

Structural indentation for the two script languages whose blocks are not
brace-delimited. Reachable through the editor's **Format** action when the document
uses `source.python` or `source.lua`.

Use a hand-written scanner (`ScriptIndentFormatter`), not ANTLR: the action only
rebuilds leading whitespace, and token spans are enough for that. An ANTLR4 runtime
plus two generated lexers would add roughly 350 KB and a code-generation step for
no behavioural gain. The scanner gives the same token-level guarantees a lexer would give. Strings,
comments and multi-line literals are copied verbatim. The formatter never
rewrites code it cannot parse.

## Rules

Unit is `SmaliIndentFormatter.INDENT_UNIT` (4 spaces); convert existing tabs to
spaces only inside rewritten leading whitespace. Retain all bytes after that
leading whitespace, including trailing spaces in comments. String-only lines count
as code; their contents never act as block keywords or join adjacent keywords.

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

Return malformed input unchanged instead of half-formatting it:

- Stray closing bracket → unchanged.
- Unclosed string, long string or long comment at end of buffer → unchanged.
- Unclosed Lua block (`function` with no `end`) → unchanged.
- Python may end inside a block (a snippet often does); enforce only bracket and
  literal balance.
- Formatting either formatter's own output is idempotent.

The editor buffer keeps the original text and the action is a no-op on malformed
input.

## Lua language support

`source.lua` support added. It adds the grammar
`assets/syntaxes/grammars/lua.tmLanguage.json`. The grammar covers comments,
strings, long-bracket strings, numbers, keywords, builtins, booleans/nil,
declarations and calls. It adds the config `assets/syntaxes/configs/lua.json`.
The config sets the `--` comment, bracket/quote pairs, keyword indent rules and
folding markers. It adds a `languages.json` entry. It maps `.lua` → `source.lua`
in `UnifiedEditorFragment`.

## Tests

Host `ScriptIndentFormatterTest` covers Python reindent from scratch and source
dedents. It also covers triple-quoted passthrough, bracket and backslash
continuations, comment indent, and malformed passthrough. Lua cases follow:
keyword blocks, `repeat`/`until`, long strings and comments. The last cases are
idempotency and registry routing. Regression fixtures cover string-only
list/table lines, docstrings, escaped triple quotes, column-zero nested
continuations, CRLF and trailing comment bytes. More fixtures cover Lua keywords
adjacent to strings and long comments. Each regression fixture checks formatting
a second time.
`FormatterRegistryTest` covers both scopes; `StructuredCodeFormatterAndConfigsTest`
verifies every `languages.json` entry (15) has a loadable TM4E configuration.
`ScriptFormatterDeviceTest` checks the Lua grammar and config load under ART and
the registry resolves `source.lua`.

Files: `feature/editor/ScriptIndentFormatter.java`,
`feature/editor/FormatterRegistry.java`, `ui/editor/UnifiedEditorFragment.java`.
Also: `assets/syntaxes/grammars/lua.tmLanguage.json`,
`assets/syntaxes/configs/lua.json`, `assets/languages.json`.
