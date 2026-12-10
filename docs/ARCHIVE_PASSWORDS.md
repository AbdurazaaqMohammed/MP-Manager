# Archive passwords

Saved passwords for encrypted archives, on top of the shared encrypted
credential vault (`docs/CREDENTIAL_VAULT.md`).

## Pieces

| Class | Role |
| --- | --- |
| `ArchivePasswordStore` | Archive-specific rules over `CredentialVault` entries of kind `archive` |
| `SavedPasswordAutofill` | Bounded candidate loop: tries saved secrets against an archive operation |
| `ArchivePasswordsDialog` | List / add / copy / delete manager |
| `ArchivePasswordPrompt` | Prompt wiring: autofill first, remember checkbox, manager button |

## Store rules

- One entry per label, case-insensitive. Remembering `Backup.zip` again updates
  the existing entry (keeps `createdAt`, refreshes `updatedAt`) instead of adding
  a duplicate.
- `saved()` returns newest-updated first; `candidates()` skips blank secrets.
- At most `MAX_SAVED = 64` entries; saving past the cap evicts the least
  recently updated entries.
- Blank label or blank password throws `IllegalArgumentException`.
- The vault owns encryption, atomic writes and validation. This layer never
  touches the file format and never logs a secret.

## Autofill

`ArchivePasswordPrompt.runWithPassword` and `promptAndCache` call
`SavedPasswordAutofill.trySaved` before showing UI:

1. up to `DEFAULT_LIMIT = 8` non-blank candidates are tried, newest first;
2. a password error means "next candidate"; any other failure propagates
   unchanged, so a broken archive is not hidden behind a password retry;
3. the winning password is cached for the session via `ArchiveBrowseUtil`;
4. when nothing fits, the normal prompt appears.

The password-error retry path also consults saved passwords: a typed password
that failed is cleared and the saved list is tried again before re-prompting.

Vault failures are non-fatal. Autofill is an optimisation, so a missing
Keystore key or unreadable vault logs a warning and falls through to the prompt.

## Remember checkbox

The prompt shows `Remember this password for <archive>` only on paths that know
the archive file (`runWithPassword`, `promptAndCache`). The bare
`prompt(activity, wrongRetry)` overload used by callers that do not pass a file
keeps its signature and shows no checkbox, but still offers the saved-passwords
button.

Passwords are saved only after the operation verifies them — a wrong password
never reaches the vault.

## Manager

`ArchivePasswordsDialog.show(activity)`:

- lists saved entries (label, optional note);
- **Add password** — name, password, optional note; inline field errors for
  missing values;
- **Copy** — puts the plaintext on the clipboard at the user's request;
- **Delete** — confirmation dialog naming the entry, then removes it.

Entry points:

1. **Saved passwords** button on the password prompt (neutral button).
2. **Tools Hub → Archive passwords** (`ToolRegistry` id `archive_passwords`,
   storage category). The definition is hub-only by default; it can be added to
   the sidebar like any other hub tool. Shortcuts created for it launch
   `MainActivity` through `ToolLauncher` and open the same dialog.

## Tests

- `ArchivePasswordStoreTest` (7) — remember/list/find, case-insensitive update
  instead of duplicate, forget, newest-first candidates with blank skipping,
  persistence across reopen, blank rejection, 64-entry cap eviction.
- `SavedPasswordAutofillTest` (6) — first working password stops the loop, blank
  candidates do not consume attempts, non-password failures propagate, attempt
  limit, empty inputs, negative limit rejection.

Emulator smoke (API 35): standalone manager add → archive entry opens with no
prompt; delete → prompt returns; re-add → autofill again.
