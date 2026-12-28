# Mauve Keyring 7: Sheets Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every button of the page works: add, show, replace and remove a phrase, settings of another account, choosing and changing the protection, clearing.

**Architecture:** Sheets and dialogs only collect input and call `Keyring`; confirmations are its job. The parts of stage 5 and 6 (`KeyringModePicker`, `KeyringSecretField`, `KeyringWindows`) are used as they are.

**Tech Stack:** Java 17, `BottomSheet`, `AlertDialog`, `ServiceListActivity`.

**Spec:** "Protection", "Showing, replacing, removing" of the design spec; "Sheets", "Dialogs", "Pushed screens" of the visual spec.

**Look:** boards `AddPhrase`, `ReplacePhrase`, `AccountSheet`, `ShowPhrase`, `Dialogs`, `Protect`, `MasterCreate`, `MasterChange`, `MasterForgot`. **If you can't open the canvas, stop and ask for it.**

**Before:** `…-6-protection.md`. **Next:** `…-8-chat.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`. Also:

- `KeyringWindows.secure` in every window that shows or takes a secret, before it is shown.
- Nothing typed survives a rotation or the death of the process.
- Compare each finished screen with its board side by side and list the differences in the report.

## Review Focus

- The sheet is swiped away with a typed phrase: "Discard phrase" asks first, and the text is still there after Keep editing. (Task 1)
- The confirmation is cancelled after Save: the sheet is still open with the text. (Task 1)
- The app goes to the background while the phrase is shown: it is gone when the app is back. (Task 2)
- A phrase of 1024 bytes, one long word: readable, and the buttons stay on the screen. (Task 2)
- The person sets a screen lock in Android settings and comes back to Protect Keyring. (Task 3)

---

### Task 1: Add and replace

**Files:**
- Create: `keyring/ui/KeyringPhraseSheet.java`
- Modify: `keyring/ui/KeyringActivity.java` (`ADD`, `REPLACE`)

**Interfaces:** `KeyringPhraseSheet.add(BaseFragment from, int account)`, `KeyringPhraseSheet.replace(BaseFragment from, int account)`

- [ ] **Step 1: Implement** by the boards. Save is off while the field is empty; `TOO_LONG` shows its text under the field. `KeyringPhrase.of(field.text())` goes to `Keyring.save`; on true the sheet closes, on false it stays as it was. Add gives the mode of the picker, Replace gives null.
- [ ] **Step 2: Discard.** Closing by swipe, back, a tap outside or Cancel asks when the field isn't empty.
- [ ] **Step 3: Without protection** (`NO_SCREEN_LOCK`, `LOCK_REMOVED`) Add opens Protect Keyring instead.
- [ ] **Step 4: Device check, commit** `Add and replace phrases`

### Task 2: Show a phrase, and another account

**Files:**
- Create: `keyring/ui/KeyringShowDialog.java`, `keyring/ui/KeyringAccountSheet.java`
- Modify: `keyring/ui/KeyringActivity.java` (`SHOW`, `OPEN_ACCOUNT`, `REMOVE`)

- [ ] **Step 1: The dialog.** `Keyring.show` first, then the phrase for 30 seconds by `elapsedRealtime`. It closes by itself, on Close, and as soon as the activity is paused; the text view is emptied and the phrase closed then.
- [ ] **Step 2: Copy** sets `ClipDescription.EXTRA_IS_SENSITIVE` (Android 13, on older ones the key `android.content.extra.IS_SENSITIVE`), closes the dialog and shows the bulletin `TextCopied`. Not `AndroidUtilities.addToClipboard`: it knows nothing of this flag.
- [ ] **Step 3: The sheet** by the board. A new mode is saved at once. Show and Replace close the sheet first. While paused the picker is off, as on the page.
- [ ] **Step 4: Remove** asks as on `Dialogs`, then `Keyring.remove`. The same from the menu of the page.
- [ ] **Step 5: Device check, commit** twice: `Show a saved phrase`, `Add the sheet of another account`

### Task 3: Protection

**Files:**
- Create: `keyring/ui/KeyringProtectActivity.java`, `keyring/ui/KeyringMasterActivity.java`, `keyring/ui/KeyringChangeSheet.java`
- Modify: `keyring/ui/KeyringAboutActivity.java`, `keyring/ui/KeyringActivity.java` (`PROTECT`)

- [ ] **Step 1: Protect Keyring.** Screen lock is chosen first and opens `DevicePolicyManager.ACTION_SET_NEW_PASSWORD`, or `Settings.ACTION_SECURITY_SETTINGS` when nothing answers it. When the person comes back and there is a screen lock, the screen closes and Add opens for the account it was asked for.
- [ ] **Step 2: Create a master password** by the board, the red note included. Continue leads to it, Save password calls `createMasterPassword`, then Add opens for the account it was asked for.
- [ ] **Step 3: Change password.** Wrong and wait come from `KeyringPasswordResult` and show under the first field. Done closes the sheet with a bulletin.
- [ ] **Step 4: Use the screen lock instead.** Without a lock it opens Android settings.
- [ ] **Step 5: Device check, commit** twice: `Choose the protection of Keyring`, `Change the master password`

### Task 4: Forgotten password and clearing

**Files:**
- Modify: `keyring/ui/KeyringPasswordDialog.java` (`onForgot`), `keyring/ui/KeyringActivity.java` (`CLEAR`)

- [ ] **Step 1: Forgot password** as on `MasterForgot`: `Keyring.clear(from, true, …)`, and the page shows `Empty`.
- [ ] **Step 2: Clear Keyring** from the menu asks as on `Dialogs`, then `Keyring.clear(from, false, …)`.
- [ ] **Step 3: Commit** `Clear Keyring`

### Task 5: The whole stage

- [ ] **Step 1, on a device:** from the first launch to a saved phrase, with a screen lock and with a master password; two accounts; every dialog in Russian, dark, with the largest font, with the keyboard open in landscape.
- [ ] **Step 2: Try a screenshot** in every window with a secret. Expected: Android refuses.
- [ ] **Step 3: Run** `--tests 'app.exteraless.*'`. Expected: PASS.
- [ ] **Step 4: Go through Review Focus** and write the result into the report.
