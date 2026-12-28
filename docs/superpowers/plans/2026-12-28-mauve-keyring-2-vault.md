# Mauve Keyring 2: Vault Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Phrases can be kept encrypted under one vault key, the key can be wrapped by a master password, and it can stay in memory for the slider's time.

**Architecture:** Plain Java on top of the JCA, tested on the JVM. What only Android has (Keystore, the native PBKDF2, clocks) comes through small interfaces; stage 6 gives the real ones. Nothing here talks to the UI or decides when to open the vault.

**Tech Stack:** Java 17, `javax.crypto`, Gson, Okio for Base64, JUnit 4.

**Spec:** "Protection", "Vault", "Session" and "Security" of the design spec.

**Look:** nothing visible.

**Before:** `…-1-foundation.md`. **Next:** `…-6-protection.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`. Also:

- AES-256-GCM only, tag 128 bits, a fresh random nonce of 12 bytes for every encryption, never a counter.
- A wrong key, a changed byte and a swapped record all end in one exception without details.
- `SecureRandom` is passed in; tests may pass a counting one, never the app.

## Review Focus

- Two records swapped in the file by hand: neither opens as the other's. (Task 1)
- Encrypting the same phrase twice gives different bytes. (Task 1)
- Writing fails in the middle of a change of protection: the old protection still opens the vault. (Task 1)
- A copied file without the phone: the master password alone isn't enough. (Task 2)
- The process is killed during a delay, or the clock of the phone is moved: the delay isn't shorter. (Task 3)

---

### Task 1: The vault

**Files:**
- Create in `keyring/`: `VaultKey.java`, `VaultException.java`, `Sealed.java`, `KeyringVault.java`
- Test: `test/keyring/KeyringVaultTest.java`

**Interfaces:**

```java
/** 32 random bytes that encrypt every phrase. */
final class VaultKey implements AutoCloseable {
    static VaultKey random(SecureRandom random);
    static VaultKey of(byte[] bytes);          // takes the array; IllegalArgumentException unless 32
    byte[] bytes();                            // the array itself; throws after close()
    VaultKey copy();
    public void close();
}

/** Can't be opened: a wrong key or changed data. Says no more than that. */
final class VaultException extends Exception {}

/** AES-GCM as two fields of a JSON object: "n" is the nonce, "d" the data with the tag. */
final class Sealed {
    static JsonObject seal(byte[] key, byte[] data, String context, SecureRandom random);
    static byte[] open(byte[] key, JsonObject sealed, String context) throws VaultException;
}

final class KeyringVault {
    KeyringVault(KeyringFile file, SecureRandom random);
    boolean exists();
    KeyringProtection protection();                 // NONE when it doesn't exist
    JsonObject wrapped();                           // what a lock wrote, a copy
    Set<Long> users();
    void create(VaultKey key, KeyringProtection protection, JsonObject wrapped) throws IOException;
    void put(VaultKey key, long userId, KeyringPhrase phrase) throws IOException, VaultException;
    KeyringPhrase get(VaultKey key, long userId) throws VaultException;   // null when there's none
    void remove(long userId) throws IOException;
    void rewrap(VaultKey key, KeyringProtection protection, JsonObject wrapped) throws IOException, VaultException;
    void delete();
}
```

- The file: `{"v":1,"lock":{"kind":"screen"|"password", …},"check":{n,d},"phrases":{"<user id>":{n,d}}}`. `check` is an empty text sealed with the context `mauve.keyring.v1|check`: it tells a wrong key at once, also with no phrases. A phrase has the context `mauve.keyring.v1|phrase|<user id>`.
- `put` and `rewrap` open `check` first, so a wrong key never writes. Each write is verified by the `Check` of `KeyringFile`: the new record opens and equals the phrase.
- A file that can't be read, or of another version, counts as missing: `exists()` is false and `wasBroken()` is true until `create`. Nothing is thrown at the page.

- [ ] **Step 1: Write the failing tests:** `returnsWhatWasPut`; `survivesReopening` (a new object over the same file); `aWrongKeyOpensNothing` and `aWrongKeyWritesNothing`; `swappedRecordsDontOpen`; `aChangedByteDoesntOpen` (nonce, data and tag, each); `everyWriteHasItsOwnNonce`; `rewrapKeepsThePhrases` with another `wrapped`; `aFailedWriteKeepsTheOldProtection`; `removingLeavesTheRest`; `aBrokenFileIsNoVault`; `aNewerVersionIsNoVault`.
- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** Run. Expected: PASS.
- [ ] **Step 4: Commit** `Keep archive phrases in an encrypted vault`

### Task 2: The master password

**Files:**
- Create in `keyring/`: `PasswordLock.java`, `PhoneKey.java`
- Modify: `tg/messenger/Utilities.java` (~364): `public static byte[] computePBKDF2(byte[] password, byte[] salt, int iterations)`; the old method calls it with 100000
- Test: `test/keyring/PasswordLockTest.java`, `test/keyring/FakePhoneKey.java`

**Interfaces:**

```java
/** A key that never leaves the phone and asks for nothing. */
interface PhoneKey {
    String create() throws GeneralSecurityException;                     // the alias
    JsonObject wrap(String alias, byte[] data) throws GeneralSecurityException;
    byte[] unwrap(String alias, JsonObject wrapped) throws GeneralSecurityException;
    void delete(String alias);
}

final class PasswordLock {
    static final int MIN_LENGTH = 8, ITERATIONS = 210_000;
    interface Kdf { byte[] derive(byte[] password, byte[] salt, int iterations); }   // PBKDF2-HMAC-SHA512, 64 bytes
    PasswordLock(Kdf kdf, PhoneKey phoneKey, SecureRandom random);
    static boolean isLongEnough(CharSequence password);                  // in characters, not UTF-16 units
    JsonObject wrap(char[] password, VaultKey key) throws GeneralSecurityException;
    VaultKey unwrap(char[] password, JsonObject wrapped) throws VaultException, GeneralSecurityException;
}
```

- `wrapped`: `{"kind":"password","kdf":"pbkdf2-sha512","iterations":210000,"salt":…,"alias":…,"n":…,"d":…}`. The first 32 bytes of the KDF seal the vault key with the context `mauve.keyring.v1|password`; the result as JSON text goes into `PhoneKey.wrap`.
- The password is taken in NFC, white space stays. Iterations and salt are read from the file, and less than 100,000 iterations or a salt under 16 bytes is refused.
- `VaultException`: a wrong password. `GeneralSecurityException`: the phone's key is gone, so the vault is lost.

- [ ] **Step 1: Write the failing tests** with `PBKDF2WithHmacSHA512` of the JVM as `Kdf`, 100,000 iterations where the number doesn't matter: `opensWithTheSamePassword`; `aComposedAndADecomposedPasswordAreOne`; `aWrongPasswordIsAVaultException`; `withoutThePhoneKeyThePasswordIsntEnough` (another `FakePhoneKey`); `everyWrapHasItsOwnSaltAndAlias`; `refusesWeakParametersFromTheFile`; `countsCharactersNotUnits` (seven emoji are too short); `wipesThePasswordBytes` (the array the `Kdf` got is zero afterwards).
- [ ] **Step 2: Run, implement, run.** Expected: FAIL, then PASS.
- [ ] **Step 3: Commit** `Wrap the vault key with a master password`

### Task 3: Delays after wrong passwords

**Files:**
- Create: `keyring/PasswordDelay.java`
- Test: `test/keyring/PasswordDelayTest.java`

**Interfaces:**

```java
final class PasswordDelay {
    interface Memory { int wrongPasswords(); long passwordWait(); void setPasswords(int wrong, long waitMillis); }   // stage 6: KeyringSettings
    PasswordDelay(Memory memory, KeyringClock clock);
    long left();       // 0: may try
    void wrong();
    void right();
}
```

- Wrong in a row and the wait after it: 1 to 4 none, 5: 30 s, then twice as long each time (60, 120, 240, 480, 960, 1920 s), from the 12th on 3600 s.
- A new process can't know how long it was dead, so a saved wait starts again in full. The wall clock isn't used at all. When a wait is over, `setPasswords(wrong, 0)`.
- `wrong()` saves before it returns: closing the app right after a wrong try doesn't help.

- [ ] **Step 1: Write the failing tests:** `waitsLongerAndLonger` with the whole table; `aNewProcessWaitsAgain`; `aFinishedWaitIsForgottenButNotTheCount`; `aRightPasswordStartsOver`; `savesBeforeReturning`.
- [ ] **Step 2: Run, implement, run.** Expected: FAIL, then PASS.
- [ ] **Step 3: Commit** `Slow down guessing of the master password`

### Task 4: The session

**Files:**
- Create: `keyring/KeyringSession.java`
- Test: `test/keyring/KeyringSessionTest.java`

**Interfaces:**

```java
/** Holds the vault key while a confirmation lasts. Thread safe. */
final class KeyringSession {
    KeyringSession(KeyringClock clock);
    void opened(VaultKey key, KeyringConfirm confirm);   // keeps a copy, or nothing with EVERY_TIME
    VaultKey take();                                     // a copy, null when the time is over
    boolean isOpen();
    void close();                                        // wipes
}
```

- [ ] **Step 1: Write the failing tests:** `everyTimeKeepsNothing`; `lastsExactlyTheChosenTime` (59,999 ms yes, 60,000 ms no); `untilRestartNeverEnds` (the deadline doesn't overflow); `usingItDoesntMakeItLonger`; `aNewConfirmationStartsTheTimeAgain`; `closingWipesTheKey` (through a package-private view of the array); `theCopyOutlivesTheSession`.
- [ ] **Step 2: Run, implement, run.** Expected: FAIL, then PASS. A `Runnable` that wipes at the deadline is stage 6's job; here `take()` and `isOpen()` wipe when they find the time over.
- [ ] **Step 3: Commit** `Keep the vault key for the chosen time`

### Task 5: The whole stage

- [ ] **Step 1: Run** `--tests 'app.exteraless.keyring.*'`. Expected: PASS.
- [ ] **Step 2: Search** `keyring/` for `FileLog`, `toString` and `printStackTrace`; look at each hit. Expected: no secret near them.
- [ ] **Step 3: Go through Review Focus** and write the result into the report.
