# Mauve Keyring

Status: approved by the owner on 2026-12-28.

Look, sizes and texts: `2026-12-28-mauve-keyring-visual.md` next to this file.
Mockups: the "Mauve Keyring" design canvas, pages "v1 · Фразы" and
"v1 · Мастер-пароль". The three pages marked "Позже" are not built now.

## Intent

An Aether archive can have a passphrase. The bot asks for it every time the archive
has to be opened, and typing it by hand is slow, easy to get wrong, and wrong entries
lock the archive. Mauve Keyring keeps the phrase on the phone and enters it after the
person confirms with a fingerprint, a PIN or a master password.

It ships in mauve 1.0.

## Goals

- A Keyring page: a row in "Mauve Services" that is always there, and a second bottom
  tab for those who pick it.
- One saved phrase for each Telegram account on the phone.
- Two ways to enter it: when the bot asks, and by a button in the chat with the bot.
- A confirmation before every entry by default, and a slider for how long one
  confirmation lasts.
- An offer to save a phrase that was typed by hand and accepted.
- A master password for phones without a screen lock.
- An honest warning that plugins can get a phrase.

## Non-goals

- Recovery codes, other secrets and sync through Orbit. "Coming soon" only names them.
- Entering a phrase through Aether Native v2, and MKAP for other bots.
- Putting the phrase into the message field, or sending it from the Keyring page.
- Changing the phrase of the archive. That happens in the bot.
- Changes to the Aether code. The owner makes them; this file only fixes the contract.
- A master password on a phone that has a screen lock.

## Anti-goals

- A phrase never reaches a log, a backup, the settings export, Orbit, a notification or a
  crash report, nor the message database except as said in Quiet sending.
- Mauve never enters a phrase by itself twice for one request: the bot asks again after
  a wrong one, and a loop would lock the archive.
- Mauve never sends a phrase to anyone but the Aether bot, or when the bot isn't asking.
- The page never claims a protection that isn't there.

## Decisions

### Owner's decisions (2026-12-28)

1. Every entry is confirmed by default. A slider sets how long a confirmation lasts:
   every time, 1, 5 or 15 minutes, 1 hour, until restart. One setting for all accounts,
   on the main screen, with the plugin warning next to it.
2. One random vault key encrypts all phrases. It is wrapped by a Keystore key or by the
   master password.
3. When the screen lock is removed, the phrases are gone. The page says so and offers to
   protect Keyring and save them again.
4. The Keyring page itself is not locked.
5. A request is recognized by a hidden mark in the bot's message, never by its text.
   There are three marks: asked, accepted, not accepted. More can be added later.
6. The order is sheet, confirmation, sending. "Don't ask again, enter automatically"
   skips only the sheet.
7. The button is a pill above the message field, shown only while the bot waits.
8. A new phrase starts in Ask first.
9. Off means that Mauve offers nothing by itself, and the pill still works. Pause turns
   everything off.
10. The offer to save has "Don't offer for this account".
11. Saving a phrase asks for a confirmation too.
12. The warning names the worst case: any plugin, even one without permissions.

### Agent's calls

1. **The slider covers entering only.** Showing, replacing and removing a phrase and
   changing the protection always ask, so a phone left unlocked doesn't show a phrase.
2. **Mauve deletes the sent message itself**, as well as the bot. A bot that restarted no
   longer waits, and would leave the phrase in the chat.
3. **Logging out of a Telegram account removes its phrase**, settings and history. The
   phrase still works in Aether.
4. **After "not accepted" Keyring stops for that account** until the phrase is replaced,
   by hand or through the offer after typing the right one. The pill is hidden too.
5. **The page lists every account on the phone**, also those without Aether. Keyring
   can't tell, and asking the server isn't worth a request.
6. **Keyring doesn't depend on Aether Native.** Until Native v2 a phrase can't be turned
   on while a phone is connected through Native, so most people will use one or the other.
7. **No phrase leaves the memory of the process unencrypted** except in the message to
   the bot and in the clipboard after Copy.

## Approaches

| Way | Trade-off |
|-----|-----------|
| **One vault key in memory for the chosen time (picked)** | The slider changes without encrypting anything again, "until restart" is possible, both kinds of protection work the same way. The time is kept by mauve, not by Android |
| A Keystore key with a validity time | Android keeps the time itself. Every move of the slider makes a new key and encrypts the phrases again, "until restart" is impossible, the master password needs a second scheme |
| A separate key for each account | A confirmation opens one phrase only. More code, and changing the protection asks once per account |

## Behavior

### Where it lives

- "Mauve Services" in mauve Preferences gets the row "Mauve Keyring" after Orbit and
  Aether. It says how many phrases are saved, "Paused" or "Not set up".
- App Navigation, "Second tab", gets Keyring. So do the long press menus of the Orbit,
  Aether and Contacts tabs. Nothing moves for those who don't pick it.
- Keyring exists only when `Aether.isConfigured()`.
- Settings search finds the page, the entry history and About.

### Accounts and modes

- The hero shows the current account. "Other accounts" lists the rest in the order of the
  account list. An account with a phrase opens a sheet; one without has Add.
- Each account has its own mode: Automatic, Ask first, Off.
- Pause covers all accounts. The modes stay as they are and can't be changed meanwhile.

### Protection

- Screen lock set, no vault yet: saving the first phrase makes the vault, locked by the
  screen lock.
- No screen lock and no master password: Add leads to Protect Keyring. It offers the
  screen lock (opens Android settings) or a master password (at least 8 characters).
- With a master password every confirmation is a dialog with a password field.
- "Use the screen lock instead" in About asks for the master password, then for the screen
  lock, and wraps the vault key anew. Without a screen lock it opens Android settings.
- A forgotten master password can't be recovered. The only way on is Clear Keyring, which
  needs no password.
- Five wrong master passwords in a row close the dialog for 30 seconds, each further one
  for twice as long, up to an hour. The count survives a restart and a changed clock, and
  goes back to zero after a right one.

### When the screen lock is gone

- Android destroys the wrapping key as soon as the screen lock is removed. Mauve notices
  on the next use and when the page opens: starting the cipher fails even before the
  confirmation.
- The vault is deleted. Modes, history and "don't offer" stay.
- Without a screen lock the page shows the card "This phone has no screen lock now". With
  a new one it shows "Save your phrases again". The card goes away once a phrase is saved.
- Changing the PIN or adding a fingerprint destroys nothing.
- A vault under a master password isn't affected.

### Entering when the bot asks

A request is live when the marked message arrives, new or edited, while the chat with the
bot is open on the screen, and the message is less than a minute old.

| Mode | Live request | Request that already stood when the chat was opened |
|------|--------------|------|
| Automatic | confirmation at once | pill |
| Ask first | sheet, then confirmation | pill |
| Off | pill | pill |

- With the slider's time still running, the confirmation is skipped.
- "Not now", or a cancelled confirmation, leaves the pill. The same request never opens
  the sheet or the confirmation again. A request ends when the bot's message loses the
  mark; a later one is new.
- Nothing appears without a saved phrase, while paused, after a rejection, while the app
  passcode is shown, or in a chat preview.
- After "accepted" nothing is said: the bot's own screen changes.
- After "not accepted" a bulletin says it and leads to Keyring.
- No answer within 30 seconds: the entry is noted as unanswered. If the request still
  stands, the pill comes back.
- If sending fails, a bulletin says so and the pill comes back.

### Offering to save

- While the bot waits, mauve remembers the text the person sends to it, in memory only.
- After "accepted" a sheet offers to save it, if the account has no phrase. If the saved one
  was rejected before, the sheet offers to replace it. Otherwise nothing is offered: mauve
  can't compare the two without a confirmation.
- The text is forgotten after "not accepted", after a minute, and when the chat is closed.
- Nothing is offered while paused or after "Don't offer for this account". Adding a phrase
  by hand clears that choice.
- Such a message goes the ordinary way, so plugins that watch messages see it. That was so
  before Keyring too.

### Showing, replacing, removing

- Show phrase asks for a confirmation, then shows the phrase for 30 seconds. Copy marks
  the clip as sensitive.
- Replace and Add take the phrase in a field with an eye button, and Save asks for a
  confirmation. Closing the sheet with typed text asks "Discard phrase".
- The phrase is brought to the form Aether uses: white space cut from both ends, letters
  in NFC, nothing else changed. Empty or longer than 1024 bytes in UTF-8 can't be saved.
- Remove phrase asks "Remove phrase", then for a confirmation. Clear Keyring removes the
  phrases, modes, history and protection, and asks for a confirmation too, except from
  "Forgot password".
- Screenshots are blocked in every window that shows or takes a phrase or the master
  password.

### Entry history

- One line for each attempt: account, time with seconds, and what happened. Entered
  automatically, after a confirmation, or by the button; declined; rejected; unanswered.
- The last 200 lines, grouped by day, on this phone only, never with a phrase.

## Contract with Aether

Aether adds a hidden link to the very beginning of a message: one invisible character
(U+200B) with a `text_link` to

```
tg://keyring?v=1&ask=current&last=bad
```

| Field | Values | Meaning |
|-------|--------|---------|
| `v` | `1` | Version of the contract. Mauve ignores the mark if it doesn't know the version |
| `ask` | `current`, absent | The bot waits for the phrase that is in force now, and deletes what is typed |
| `last` | `ok`, `bad`, absent | What became of the phrase that was typed last |

- Unknown fields and unknown values are ignored, so `ask=new`, `ask=code` or a slot of
  MKAP can be added without a new version.
- The mark describes the message as it is now. A message edited into another screen loses
  it.

| Screen of the bot | Mark |
|-------------------|------|
| Asks for the phrase to open the archive or to reissue the keys | `ask=current` |
| The same after a wrong phrase | `ask=current&last=bad` |
| The screen after the last wrong one, when the archive is shut | `last=bad` |
| The first screen after a right phrase, whatever it is, a caption included | `last=ok` |
| Asks for a new phrase, for its repetition, for a recovery code or for a word | none |

Mauve reads a mark only when all of this is true: the chat is with the bot from
`BuildConfig.AETHER_BOT`; the message is the bot's own, not forwarded and not sent through
an inline bot; the first entity is a text link of one character at offset 0; the host is
`keyring`. A result (`last`) counts only within 30 seconds after a phrase was sent.

To check when the marks are added: that the Bot API keeps a `tg://keyring` link on U+200B,
also after an edit and in a caption. If it doesn't, the mark becomes an `https://` link on
a domain the owner picks, with the same fields and with link previews turned off. In mauve
this is one constant.

## Architecture

New package `app.exteraless.keyring`, screens in `app.exteraless.keyring.ui`. It may use
`app.exteraless.aether` (the bot's name, hiding a sent message) and
`app.exteraless.services.ui`. Aether and Orbit never import Keyring.

| Part | Does | Depends on |
|------|------|------------|
| `KeyringPhrase` | The form of a phrase, its limits, wiping of buffers | nothing |
| `KeyringVault` | Phrases encrypted by the vault key; file format | `VaultFile`, JCA |
| `KeyringLock` | Wraps and unwraps the vault key. `DeviceLockKey` uses Keystore, `MasterPasswordKey` the password | Keystore behind an interface |
| `KeyringSession` | Holds the vault key for the slider's time | a clock |
| `KeyringSettings` | Modes, pause, slider, "don't offer", rejections, lost flag | `VaultFile` |
| `KeyringHistory` | The last 200 attempts | `VaultFile` |
| `KeyringMark` | Reads the mark of a message | nothing |
| `KeyringRequests` | What to do about a request: a state machine without Android | the parts above |
| `KeyringSender` | Sends the phrase quietly and hides the message | `ConnectionsManager` |
| `Keyring` | The only entry point for the rest of the app | all of them |

Everything but the Keystore, the prompts and the sender is plain Java with unit tests.

### Vault

- `noBackupFilesDir/keyring/vault.json`, written to a temporary file, synced and renamed.
  The app allows Android backups, so the ordinary directories won't do.
- The vault key is 32 random bytes. A phrase is AES-256-GCM with a fresh 12-byte nonce and
  the associated data `mauve.keyring.v1|phrase|<user id>`, so records can't be swapped.
- Screen lock: the vault key is wrapped by an AES-256-GCM key in Android Keystore that
  needs user authentication. Android 11 and newer: for every single use, a strong
  biometric or the device credential, through `BiometricPrompt` with a `CryptoObject`.
  Android 7 to 10: valid for 10 seconds, opened by the system's credential screen.
- Master password: PBKDF2-HMAC-SHA512 with 210,000 iterations and a 16-byte salt gives a
  key that wraps the vault key, and the result is wrapped once more by a Keystore key that
  needs no authentication. A copied file can't be guessed without the phone.
- After writing, the vault is read back and decrypted before the old file is replaced.
- Keystore keys get a new alias every time. The old one is deleted after the new file is
  in place, and unused aliases are deleted at start.

### Session

- With "every time" the vault key is wiped right after one use. Otherwise it stays until
  the deadline counted from the confirmation by `elapsedRealtime`.
- Pause, Clear, a lost lock, a change of protection and moving the slider wipe it.
- Keys and phrases live in arrays that are wiped after use. `String` is used only where
  Android or Telegram takes nothing else.

### Quiet sending

An ordinary request isn't quiet: plugin request hooks need only `messages.read`, and debug
builds with logs write requests and answers as JSON.

- `app.exteraless.keyring.QuietRequest` is an empty interface. For a request that has it,
  `ConnectionsManager.sendRequestInternal` skips the plugin hooks before and after, Ghost
  Mode, request normalizing, and logs neither the request nor the answer.
- The phrase goes out as `messages.sendMessage` with this interface, from the account
  whose chat is open, silent and without a link preview. It never passes
  `SendMessagesHelper`, so it isn't stored as a pending message.
- The answer is handled as `TelegramPairing.hide` does it: the new message is taken out of
  the updates before they are processed, then deleted for both sides. That code moves to a
  class both use.
- If the connection breaks before the answer, Telegram may bring the message as an ordinary
  update, and it shows in the chat until the bot deletes it. This is the one case when the
  phrase can touch the message database.

### Plugins

- `app.exteraless.keyring.` joins the packages that no plugin can load
  (`PluginSinkGate.DENIED_CLASSES`, `_JAVA_CLASS_DENIED_PREFIXES` in `plugin_loader.py`).
  `QuietRequest` lies in it and is closed with it.
- The keyring directory needs the `hooks` permission, as the session file does, in both
  `PluginSinkGate` and `audit_gate.py`.
- This raises the bar and is not a wall: plugins run in the process of the app. The page
  and the master password screen say so.

### Changes outside the package

| Where | What |
|-------|------|
| `SecondTab`, `MainTabsActivity`, `OpenExteraAppNavigationActivity` | The new tab and its menus |
| `OpenExteraSettingsActivity`, `SettingsHelper` | The row, search and links |
| `ChatActivity` | Tells Keyring about opening, closing, new and edited messages of the bot; hosts the pill |
| `SendMessagesHelper` | Tells Keyring what is sent to the bot while it waits |
| `ConnectionsManager`, `FileLog` | Quiet requests |
| `MessagesController` | Log out |
| `SettingsBackupHelper` | A backup without the new key drops the pick of Keyring, as it does for Aether |

## Security

| Threat | Answer |
|--------|--------|
| Someone holds the unlocked phone | They see which accounts have a phrase. Every use asks for a confirmation; the slider's time covers entering only |
| A copy of the app's files | The vault opens only with a key that never leaves the phone, and with the lock or the password |
| Android or Orbit backup, settings export | Nothing of Keyring is in them |
| Another chat imitates the bot | The bot is matched by its username, and forwarded messages don't count |
| Archive text shown by the bot contains a fake mark | Only a link at offset 0 counts, and the bot's own text starts there |
| A stale request, or a restarted bot | Only live requests act by themselves; mauve deletes the message itself |
| A wrong phrase | One attempt, then Keyring stops for the account |
| A plugin | Closed classes and files, quiet sending. Not a guarantee, and the texts say so |

## Testing

- Unit tests: the form of a phrase against the examples of Aether, vault format and wrong
  keys, swapped records, broken files, the session with a fake clock, password delays,
  marks, and every line of the request table.
- `python3 -m pytest tests/` for the plugin gates, with new cases for the package and the
  directory.
- On a device: first save, all three modes, the slider, pause, rotation and process death
  during the prompt, two accounts, log out, a dark theme, a large font, Russian.
- With a local Aether whose bot sends the marks: open, wrong phrase, archive shut, reissue,
  saving a typed phrase. A test phrase, never a real one.
- By the owner on a phone: fingerprint, and an Android older than 11 if there is one.
- Removing the screen lock destroys keys of other apps too, so agents do it only after the
  owner agrees.

## Not verified yet

- Whether the Bot API keeps the marks, see the contract.
- Keystore keys with a fingerprint, and the way of Android 7 to 10. On Android 13 a key for
  a single use opened by the PIN was tried and works.

## What is left to the builder

Names inside the package, the exact split of cells and views, animations beyond those in
the visual spec, and the order of work within a stage.
