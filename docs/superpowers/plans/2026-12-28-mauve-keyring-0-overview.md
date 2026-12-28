# Mauve Keyring: overview of the plans

Nine stages build Mauve Keyring. Every stage has its own plan, its own branch and its own
session. This file holds what they share: order, constraints, and the names the stages agree
on. **Read it before the plan of your stage.**

**Spec:** `docs/superpowers/specs/2026-12-28-mauve-keyring-design.md` (behavior and
architecture) and `docs/superpowers/specs/2026-12-28-mauve-keyring-visual.md` (look and texts).

**Look:** the "Mauve Keyring" canvas, pages "v1 · Фразы" and "v1 · Мастер-пароль". Stages with
screens need it. If you can't open it, stop and ask.

## Stages

| Stage | Plan and branch | Needs merged | Device | Aether with marks |
|-------|-----------------|--------------|--------|-------------------|
| 1 | `…-1-foundation.md`, `keyring/1-foundation` | nothing | no | no |
| 2 | `…-2-vault.md`, `keyring/2-vault` | 1 | no | no |
| 3 | `…-3-rules.md`, `keyring/3-rules` | 1 | no | no |
| 4 | `…-4-quiet-sending.md`, `keyring/4-quiet-sending` | 1 | no | no |
| 5 | `…-5-page.md`, `keyring/5-page` | 1 | yes | no |
| 6 | `…-6-protection.md`, `keyring/6-protection` | 2, 3, 5 | yes | no |
| 7 | `…-7-sheets.md`, `keyring/7-sheets` | 6 | yes | no |
| 8 | `…-8-chat.md`, `keyring/8-chat` | 4, 7 | yes | yes |
| 9 | `…-9-finish.md`, `keyring/9-finish` | 8 | yes | yes |

Stages 2, 3, 4 and 5 can run at the same time. A branch starts from a fresh
`1.0/mauve-keyring` and is merged back into it with `--no-ff`.

The marks in Aether are the owner's work, by "Contract with Aether" in the spec. They have to
work in a local Aether before stage 8 starts.

## Global constraints

- One logical change per commit, a short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by
  exactly one in that same commit. Commits with tests or docs only leave it alone.
  `MAUVE_VERSION_NAME` stays. When a merge conflicts there, take the larger number plus one.
- `CHANGELOG.md` is written once, in stage 9, so parallel branches don't collide.
- Comments: American English, short, about why. Match the files around.
- Texts come word for word from the visual spec. English and Russian land together.
- `minSdk` is 24. No `java.util.Base64` (use `okio.ByteString`), no `org.json` in code with
  unit tests (use Gson `JsonObject`).
- **A phrase, a password, a key or a nonce never goes to `FileLog`**, to a message of an
  exception, to `toString()`, to a saved instance state or to `SharedPreferences`. Log the
  action and the class of the exception, as `AetherKeyStore.log` does.
- Buffers with secrets are wiped in `finally`. A `String` with a phrase is made only for the
  request to Telegram and for a view that shows it.
- Crypto and files never run on the UI thread. Callbacks of `Keyring` come on the UI thread.
- `app.exteraless.keyring` may import `app.exteraless.aether` and `app.exteraless.services`.
  Nothing in `aether` or `orbit` imports `keyring`.
- Classes of `keyring/` are package-private unless `keyring/ui/` or the app needs them.
- Screens follow the person's settings: divider style, section radius, switch and slider
  style, icon pack, bottom bar style, theme.
- No PIN, password, phrase of the owner or address of a private server in the repository.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`.
  **Not `NATIVE_TARGET=SKIP`: it disables the test tasks, and the build still says
  SUCCESSFUL.** Check that `TMessagesProj/build/test-results/testDebugUnitTest/` has a fresh
  XML for the class.
- Compile check without a device: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:assembleDebug`.
- Device build: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then install
  `TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- Plugin gates: `uv run --no-project --with pytest --with pyyaml python -m pytest tests/ -q`.
- A step that needs a device and can't be done here is not ticked. List it in the report.

## Paths

`java/` is `TMessagesProj/src/main/java/`, `keyring/` is `java/app/exteraless/keyring/`, `tg/`
is `java/org/telegram/`, `res/` is `TMessagesProj/src/main/res/`, `test/` is
`TMessagesProj/src/test/java/app/exteraless/`, `python/` is `TMessagesProj/src/main/python/`.

## Shared names

Stage 1 creates these. Later stages rely on them and don't change them without a reason
written in the report.

```java
public enum KeyringMode { AUTOMATIC, ASK, OFF }                 // the order of the picker

public enum KeyringConfirm {                                    // the stops of the slider
    EVERY_TIME(0), MINUTE(60_000), FIVE_MINUTES(300_000), FIFTEEN_MINUTES(900_000),
    HOUR(3_600_000), UNTIL_RESTART(Long.MAX_VALUE);
    public final long duration;
}

public enum KeyringProtection { NONE, SCREEN_LOCK, MASTER_PASSWORD }   // NONE: no vault yet

/** The card on top of the page. */
public enum KeyringWarning {
    NONE,
    NO_SCREEN_LOCK,   // never had phrases, and nothing to protect them with
    LOCK_REMOVED,     // the phrases are lost, and there is still no screen lock
    SAVE_AGAIN        // the phrases are lost, and there is a screen lock again
}

public record KeyringEntry(long id, long userId, long time, Way way, Result result) {
    public enum Way { AUTOMATIC, ASKED, PILL }
    public enum Result { ENTERED, DECLINED, REJECTED, SILENT }
}

/** What the page shows. Never changes. */
public record KeyringSnapshot(Account current, List<Account> others, boolean paused,
                              KeyringConfirm confirm, KeyringProtection protection,
                              KeyringWarning warning, long lastEntryAt) {   // 0 for none
    public record Account(int account, long userId, boolean saved, KeyringMode mode,
                          long rejectedAt, long lastEntryAt) {}
    public boolean hasPhrases();
}

/** A phrase in the form Aether uses. Close it after use. */
public final class KeyringPhrase implements AutoCloseable {
    public enum Problem { NONE, EMPTY, TOO_LONG }
    public static final int MAX_BYTES = 1024;
    public static Problem check(CharSequence typed);
    public static KeyringPhrase of(CharSequence typed);         // null unless check is NONE
    static KeyringPhrase fromBytes(byte[] utf8);                // takes the array
    byte[] bytes();                                             // the array itself
    public String toText();
    public boolean sameAs(KeyringPhrase other);                 // in constant time
    public void close();                                        // wipes; later calls throw
}

interface KeyringClock { long elapsed(); }                      // SystemClock.elapsedRealtime

/** One JSON file that is always whole: the old one or the new one. */
final class KeyringFile {
    interface Check { void run(JsonObject written) throws Exception; }
    KeyringFile(File file);
    JsonObject read() throws IOException;                       // null when there is none
    void write(JsonObject data, Check check) throws IOException;   // check may be null
    void delete();
}

public final class Keyring {
    public static Keyring get();
    public static boolean isAvailable();                        // Aether.isConfigured()
    public KeyringSnapshot snapshot(int account);
    public List<KeyringEntry> history();                        // newest first
    public void setMode(long userId, KeyringMode mode);
    public void setPaused(boolean paused);
    public void setConfirm(KeyringConfirm confirm);
    public void clearHistory();
}
```

`NotificationCenter.keyringDidChange`, global, without arguments: anything in a snapshot or in
the history changed.

Stage 6 adds the rest of `Keyring`. Each of these asks for a confirmation by itself:

```java
    public void save(BaseFragment from, int account, KeyringPhrase phrase, KeyringMode mode,   // mode: null keeps it
                     Utilities.Callback<Boolean> done);
    public void show(BaseFragment from, int account, Utilities.Callback<KeyringPhrase> done);  // null: not opened
    public void enter(BaseFragment from, int account, Utilities.Callback<KeyringPhrase> done); // skips the prompt while the slider's time runs
    public void remove(BaseFragment from, int account, Utilities.Callback<Boolean> done);
    public void clear(BaseFragment from, boolean forgotten, Utilities.Callback<Boolean> done); // forgotten: no prompt
    public void useScreenLock(BaseFragment from, Utilities.Callback<Boolean> done);
    public void createMasterPassword(char[] password, Utilities.Callback<Boolean> done);
    public void changeMasterPassword(char[] current, char[] next, Utilities.Callback<KeyringPasswordResult> done);

public record KeyringPasswordResult(Kind kind, long waitMillis) {
    public enum Kind { DONE, WRONG, WAIT, FAILED }
}
```

Files of the vault: `noBackupFilesDir/keyring/vault.json`, `state.json`, `history.json`.

## Review focus for every stage

- Does a secret end up anywhere the constraints forbid?
- Can a phrase leave without a confirmation, twice for one request, or to another chat?
- Does the stage do exactly what its plan says and nothing from the pages "Позже"?
