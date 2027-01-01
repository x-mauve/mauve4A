# Mauve Keyring 6: Protection Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `Keyring` really keeps phrases: it opens the vault with the screen lock or the master password, notices a lost lock, and forgets an account that logs out.

**Architecture:** `ScreenLockKey` and `KeystorePhoneKey` are the Android halves of stage 2. `KeyringOpener` turns "I need the vault key for this" into a prompt or a dialog and gives back the key once. `Keyring` ties the vault, the session, the settings and the history together and is the only class the rest of the app sees.

**Tech Stack:** Java 17, Android Keystore, `BiometricPrompt` of the platform, `KeyguardManager`, JUnit 4.

**Spec:** "Protection", "When the screen lock is gone", "Showing, replacing, removing", "Vault", "Session", "Security".

**Look:** boards `MasterAsk`, `MasterStates`, `MasterForgot`; "Secret field" and "Dialogs" of the visual spec. **If you can't open the canvas, stop and ask for it.**

**Before:** `…-2-vault.md`, `…-3-rules.md`, `…-5-page.md`. **Next:** `…-7-sheets.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`. Also:

- Only two things mean "the lock is gone": `KeyPermanentlyInvalidatedException` and an alias that isn't in Keystore any more. **Any other failure of Keystore deletes nothing:** it may be over in a minute, and the phrases would be gone for good.
- The platform's `BiometricPrompt`, not the one of AndroidX: see the comment in `DeviceLock`.
- What stage 2 leaves to this one:
  - While `KeyringVault.wasBroken()` is true, delete no alias: the file may be whole and only unreadable for now. `create` then fails with an `IOException` and the old vault is back.
  - A `GeneralSecurityException` of `PasswordLock.unwrap` doesn't mean that the vault is lost, see the first point.
  - Call `PasswordDelay.left()` before each try, then `wrong()`, and only then open the vault; `right()` after a right password. So killing the app during a check doesn't give a free try. `Memory.setPasswords` writes to the disk before it returns, and when it can't, there is no try. One `PasswordDelay` serves every place that asks for the password.
  - `PasswordLock` neither wipes the `char[]` nor checks `MIN_LENGTH`: the caller does both.
  - Never save under the user id 0: that is a slot without an account.
- Removing the screen lock of a test device destroys keys of other apps as well. Don't do it without the owner's yes.

## Review Focus

- Keystore fails for a moment while the page opens: nothing is deleted. (Tasks 1, 4)
- The app is put away, rotated or killed while the prompt is open: the action ends as declined, once, and nothing hangs. (Task 2)
- Two taps on Show phrase in a row: one prompt. (Task 2)
- Android 7 to 10: the credential screen comes back, but the 10 seconds are over. (Task 1)
- An account logs out while another one stays: only its phrase goes, and the slot of the account may get a new user. (Task 5)
- An account is hidden by a passcode: `lastEntryAt` of the snapshot leaves its entries out, as the history screen does, or the page tells when it was used. (Task 5)

---

### Task 1: Keys in Keystore

**Files:**
- Create in `keyring/`: `ScreenLockKey.java`, `KeystorePhoneKey.java`, `LockLostException.java`

**Interfaces:**

```java
/** The wrapping key that the screen lock guards. Not on the UI thread. */
final class ScreenLockKey {
    /** A cipher to confirm. Below Android 11 it is null and made after the confirmation. */
    record Request(String alias, Cipher cipher, JsonObject wrapped) {}
    Request toWrap() throws GeneralSecurityException;                                   // makes a new key
    Request toUnwrap(JsonObject wrapped) throws LockLostException, GeneralSecurityException;
    JsonObject wrap(Request confirmed, VaultKey key) throws GeneralSecurityException;   // {"kind":"screen","alias","n","d"}
    VaultKey unwrap(Request confirmed) throws VaultException, LockLostException, GeneralSecurityException;
    boolean isLost(JsonObject wrapped);          // false when Keystore can't tell
    static void delete(String alias);
    static void deleteAllBut(Set<String> aliases);   // of the prefixes below
}
```

- Aliases: `mauve_keyring_lock_<uuid>` and `mauve_keyring_phone_<uuid>`.
- Both keys: AES-256, GCM, no padding. `ScreenLockKey` has `setUserAuthenticationRequired(true)`; Android 11 and newer `setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG | AUTH_DEVICE_CREDENTIAL)`; older `setUserAuthenticationValidityDurationSeconds(10)`. Keystore makes the nonce itself: take it from `cipher.getIV()`.
- `KeystorePhoneKey implements PhoneKey`: the same without authentication.
- Keys are made in `AetherKeyStore.inEnglish`, which becomes public: older Androids fail in Persian and Arabic.

- [ ] **Step 1: Implement.** There is no Keystore on the JVM, so this is proved in Task 6.
- [ ] **Step 2: Compile, commit** `Guard the vault key with the screen lock`

### Task 2: The system prompt

**Files:**
- Create: `keyring/KeyringPrompt.java`

**Interfaces:**

```java
/** Asks for the screen lock. One at a time, UI thread only. */
final class KeyringPrompt {
    interface Done { void run(boolean confirmed); }          // exactly once
    static void ask(Activity activity, CharSequence title, ScreenLockKey.Request request, Done done);
}
```

- Android 11 and newer: `BiometricPrompt` with `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`, `setConfirmationRequired(false)` and the request's cipher in a `CryptoObject`. Older: `createConfirmDeviceCredentialIntent` and `onActivityResultReceived`, as `DeviceLock.showLockScreen` does, with a request code of its own.
- Unlike `DeviceLock`, there is no way around: an error of the prompt means "not confirmed". A second `ask` while one is open is answered with false at once. A destroyed activity means false.

- [ ] **Step 1: Implement, compile, commit** `Ask for the screen lock before opening Keyring`

### Task 3: The master password dialog

**Files:**
- Create: `keyring/KeyringPasswordResult.java`, `keyring/ui/KeyringSecretField.java`, `keyring/ui/KeyringPasswordDialog.java`, `keyring/ui/KeyringWindows.java`

**Interfaces:**

```java
/** One line for a secret: label, field, eye, hint. Used by every sheet of stage 7. */
public final class KeyringSecretField extends LinearLayout {
    public KeyringSecretField(Context context, CharSequence label, Theme.ResourcesProvider resourcesProvider);
    public void setHint(CharSequence hint);
    public void setError(CharSequence error);     // null: none; shakes when set
    public CharSequence text();                   // of the field itself, not a copy
    public char[] take();                         // the text as an array; wipes the field
    public void setOnChange(Runnable onChange);
    public void setOnDone(Runnable onDone);       // the key of the keyboard
    public void focus();
}

final class KeyringWindows {
    static void secure(Window window);            // FLAG_SECURE through FlagSecureReason, enforced
}

public final class KeyringPasswordDialog {
    /** Runs in the background, takes the array. DONE closes the dialog. */
    public interface Check { KeyringPasswordResult run(char[] password); }
    public static void show(BaseFragment from, CharSequence what, Check check, Runnable onForgot, Runnable onCancel);
}
```

- The field: `TYPE_TEXT_VARIATION_PASSWORD`, `IME_FLAG_NO_PERSONALIZED_LEARNING`, `IMPORTANT_FOR_AUTOFILL_NO`, no saved state, no long press menu while hidden, no undo.
- The dialog as on `MasterAsk`, a wrong password and a delay as on `MasterStates`. The seconds of a delay count down; the dialog opens in the delay when one is running.

- [ ] **Step 1: Implement** field, window helper, dialog. Compile.
- [ ] **Step 2: Commit** `Ask for the master password`

### Task 4: Keyring itself

**Files:**
- Create: `keyring/KeyringOpener.java`
- Modify: `keyring/Keyring.java`, `keyring/KeyringSettings.java` (implements `PasswordDelay.Memory`)
- Test: `test/keyring/KeyringStateTest.java`

**Interfaces:**
- Produces: the second block of `Keyring` in the overview
- `KeyringWarning Keyring.warning(boolean hasVault, boolean lost, boolean lockSet)`, static and package-private
- `KeyringOpener.open(BaseFragment from, CharSequence what, Utilities.Callback<VaultKey> done)`: the prompt or the dialog by the vault's protection, null when it wasn't opened. `what` is a text like `OEKeyringToShow`

- Everything but UI runs on one thread of its own, so two changes never cross. `snapshot` never waits for it: it reads what is in memory. The files are read once, at the first use, off the UI thread; until then a snapshot has no phrases, and `keyringDidChange` follows.
- `save` without a vault: with a screen lock it makes the vault, else it returns false, and the page leads to Protect. `createMasterPassword` makes an empty vault.
- After every confirmation: `session.opened(key, settings.confirm())`. Only `enter` takes the key from the session without asking. A wipe is posted for the deadline.
- `save` clears the rejection, turns `offers` on, clears `lost`, and sets the mode if one is given.
- `useScreenLock`: master password, then the screen lock, then `rewrap`, then the old alias is deleted. If anything fails before `rewrap`, the master password still works.
- `setPaused(true)`, `setConfirm`, `clear`, a changed protection and a lost lock close the session.
- `clear` deletes the three files, both keys and the settings.

- [ ] **Step 1: Write the failing test** `warnsByTheSpec` with every combination: no vault, never lost, no lock: NO_SCREEN_LOCK; lost, no lock: LOCK_REMOVED; lost, lock: SAVE_AGAIN; a vault: NONE, also without a screen lock (master password).
- [ ] **Step 2: Run, implement, run.** Expected: FAIL, then PASS.
- [ ] **Step 3: Commit** `Open Keyring with a confirmation`

### Task 5: Losing the lock, logging out, starting

**Files:**
- Modify: `keyring/Keyring.java`; `tg/messenger/MessagesController.java` (~14814); `keyring/ui/KeyringActivity.java` (`onResume`)

**Interfaces:** `public void checkLock()`, `public void onLogout(int account)`

- [ ] **Step 1: `checkLock`** in the background when the page opens and before every use: `isLost` deletes the vault and its key, sets `lost`, closes the session. Modes, history and offers stay.
- [ ] **Step 2: `onLogout`** next to `AetherAccounts.get().onLogout(currentAccount)`, before the user id is gone: phrase, settings and history of this user. No confirmation is needed to remove.
- [ ] **Step 3: At the first use of a process** `deleteAllBut` the aliases the vault names. Not while a change of protection runs.
- [ ] **Step 4: Compile, run** `--tests 'app.exteraless.keyring.*'`. Expected: PASS. **Commit** `Forget phrases with the screen lock and the account`

### Task 6: On a device

A receiver in `TMessagesProj/src/debug` calls `save`, `show`, `enter`, `remove`, `clear`, `createMasterPassword`, `changeMasterPassword`, `useScreenLock` with a test phrase. It is listed in `.git/info/exclude`, never committed, and the last build is made without it.

- [ ] **Step 1:** save, show and enter with the PIN. "Every time" asks each time; "Once a minute" asks again after a minute; "Until restart" after a restart; `show` always asks.
- [ ] **Step 2:** cancel, rotate, press Home, kill the app during the prompt; call twice in a row.
- [ ] **Step 3:** a vault with a master password: right, wrong, five times wrong, restart during the delay, change, change to the screen lock. Measure the time of one check and write it into the report: more than a second on the device is a finding.
- [ ] **Step 4:** the native PBKDF2 gives the same 64 bytes as the JVM for one fixed input with 210,000 iterations.
- [ ] **Step 5:** look into the directory: no phrase and no password in plain text in any file of the app (`grep -r` for the test phrase, also in the logs and in `cache4.db`).
- [ ] **Step 6:** log out of a second account. Only its phrase is gone.
- [ ] **Step 7, only after the owner's yes:** remove the screen lock and set it again. Both cards, and saving again works.
- [ ] **Step 8: Go through Review Focus** and write the result into the report. The fingerprint and Android 7 to 10 stay for the owner.
