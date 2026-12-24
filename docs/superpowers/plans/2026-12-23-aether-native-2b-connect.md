# Aether Native 2b: Connecting Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One tap on Connect pairs this phone with the person's Aether account, and the page follows the real state from then on.

**Architecture:** `AetherAccounts` owns the stored state of every account and is the only class that changes it. `AetherPairing` runs one attempt against two interfaces, the server and Telegram, so every ending is tested without a network. `TelegramPairing` is the thin real Telegram side.

**Tech Stack:** Java 17, `AetherApi` and `AetherKeys` of stage 1, Telegram's `ConnectionsManager`, SharedPreferences, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Connecting, States, Sessions (logging out), Safety.

**Look:** the "Mauve · Aether" canvas, boards of stage 2a and `Dialogs` (Disconnect Aether); and `docs/superpowers/tmp/2026-12-23-aether-visual-design.md`. The screens exist already. **If the canvas isn't attached, stop and ask for it.**

**Before:** `2026-12-23-aether-native-2a-page.md`. **Next:** `2026-12-23-aether-native-3-ayugram.md` if it isn't done, then `2026-12-23-aether-native-4-chat.md`

**Needs from the owner before Task 5:** Native switched on in production, its public key as the default of `AETHER_NATIVE_SERVER_KEYS` in `TMessagesProj/build.gradle`, a Telegram account with Aether and one without. If production isn't ready, do Tasks 1 to 4, then stop and say so.

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in `strings_oe_aether.xml`.
- **Before Connect nothing goes to Aether or its bot.** Only a tap on Connect, Try again or Connect again starts pairing.
- **No connection never changes the stored state.** Only an answer with a valid signature does.
- **The bot named by the server must be the one in the build,** otherwise nothing is sent.
- Codes, device ids, session references and links never go to `FileLog`.
- One Telegram account is one device. An attempt belongs to the account it was started in, whatever account is open later.
- Links from the server open only if they lead to the Aether bot on `t.me`.
- Classes of `aether/` that `aether/ui/` needs become public with public members; the rest stays package-private.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `tg/` is `java/org/telegram/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/aether/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The app is killed while connecting: the next start asks once and doesn't stay on "Connecting" forever. (Tasks 1, 2)
- Android restored the preferences on another phone: the key is missing, and the page says that access was revoked instead of failing on every request. (Task 1)
- The person taps Connect twice, or in two accounts at once: one attempt per account, and they don't mix. (Task 2)
- The person had a chat with the bot before: it stays, with its history, and without the code. (Tasks 3, 5)
- Disconnect without a connection: it works at once, and the revocation is sent later. (Task 4)

---

### Task 1: The state of an account

**Files:**
- Modify: `aether/AetherAccounts.java`
- Create: `aether/AetherSessionRef.java`, `aether/AetherLinks.java`
- Test: `test/AetherAccountsTest.java`, `test/AetherSessionRefTest.java`, `test/AetherLinksTest.java`

**Interfaces:**
- Consumes: `AetherKeys`, `AetherError`, `AetherApi.Self`, `FakeKeys`, `FakePreferences` (`TMessagesProj/src/test/java/app/exteraless/`).
- Produces what plans 4, 5 and 7 consume:

```java
public final class AetherAccounts {
    AetherAccounts(SharedPreferences preferences, AetherKeys keys, Runnable onChange);
    public static AetherAccounts get();
    public AetherState state(long userId);
    boolean isActive(long userId);
    String deviceId(long userId);                         // null without a key
    AetherHttp.Signer signer(long userId);                // null without a key
    String link(long userId);                             // where the state's button leads, null for none
    void onStarted(long userId);                          // CONNECTING, not stored as a settled state
    void onRegistered(long userId, String deviceId);
    void onSelf(long userId, AetherApi.Self self);        // the server's state
    void onFailed(long userId, AetherFailure failure);    // null: the blocked bot
    AetherFailure failure(long userId);                   // why the state is FAILED
    void report(long userId, AetherError error);
    void onDisconnected(long userId);                     // the key goes, the caches stay
    void onLogout(int account);
}
final class AetherSessionRef { static String of(long userId, int dateCreated, int apiId); }
final class AetherLinks { static boolean isAllowed(String link, String bot); }
```

  - Preferences file `mauve_aether_accounts`, keys by user id. Not in the settings backup.

- [x] **Step 1: Write the failing tests**

```java
@Test
public void startsNotConnected()
@Test
public void followsTheServer()                    // each server state to its AetherState; an unknown one changes nothing
@Test
public void connectingDoesNotSurviveARestart()    // onStarted, a new object over the same preferences: NOT_CONNECTED
@Test
public void aRegisteredAttemptIsAskedAboutAfterARestart()   // onRegistered: deviceId is there, the state is NOT_CONNECTED
@Test
public void aMissingKeyIsRevoked()                // CONNECTED is stored, FakeKeys has no key: REVOKED, signer null
@Test
public void aFailureComesBackToWhatWas()          // REVOKED, onStarted, onFailed(UNREACHABLE): FAILED now, REVOKED after a restart
@Test
public void errorsMoveTheState() {
    // DEVICE_STATE takes the state and the link of the error, UNKNOWN_DEVICE and KEY are REVOKED, UPDATE_REQUIRED is UPDATE_NEEDED,
    // NETWORK, RATE_LIMITED, SERVER, NOT_FOUND, PLAN_REQUIRED and BAD_REQUEST change nothing
}
@Test
public void accountsDoNotMix()
@Test
public void loggingOutForgetsEverything()         // state, device id, key
@Test
public void tellsAboutChangesOnly()               // onChange runs once for a new state, not for the same one

// AetherSessionRefTest: the first 16 hex digits of SHA-256("mauve-native|1|1764633600|4"), computed with another tool; differs by each part
// AetherLinksTest: https://t.me/<bot>, with ?start=…, any case of the name: yes; another bot, host, scheme, t.me.evil.com, null: no
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** `BAD_SIGNATURE` counts as `UNKNOWN_DEVICE` only when it comes twice in a row: once may be a clock that is being corrected. `KEY` is a key that is there but can't sign: it counts as a missing one, because connecting again makes a new key.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Keep the Aether state of every account`

---

### Task 2: One attempt

**Files:**
- Create: `aether/AetherPairing.java`
- Test: `test/AetherPairingTest.java`

**Interfaces:**
- Consumes: `AetherAccounts`, `AetherApi.Registration`, `AetherApi.Self`.
- Produces:

```java
final class AetherPairing {
    interface Server {
        AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef);
        AetherApi.Result<AetherApi.Self> self();
    }
    enum Sent { OK, BOT_BLOCKED, FAILED }
    interface Telegram {
        String sessionRef();                       // null when Telegram didn't return the session
        Sent start(String bot, String startParam); // blocking; hides the message
    }
    interface Clock { long now(); void sleep(long millis); }     // milliseconds

    AetherPairing(AetherAccounts accounts, AetherKeys keys, String bot, Clock clock);
    /** Blocking. A second call for an account that is connecting returns at once. */
    void run(long userId, Server server, Telegram telegram);
    /** After a start: asks once about an attempt that was cut off. */
    void resume(long userId, Server server);
}
```

- [x] **Step 1: Write the failing tests** with a fake clock that adds what it sleeps.

```java
@Test
public void connects()                            // register, start, self: pending, pending, active -> CONNECTED
@Test
public void asksOftenThenSlower()                 // 1 s for the first ten, then 3 s; checked by the clock
@Test
public void givesUpWhenTheCodeExpires()           // code_expires_in 120, always pending -> FAILED, EXPIRED
@Test
public void aRestartedServerIsAFailure()          // self: UNKNOWN_DEVICE -> FAILED, EXPIRED
@Test
public void aShortBreakIsNotAFailure()            // self: NETWORK twice, then active -> CONNECTED
@Test
public void withoutTheServerNothingIsSent()       // register: NETWORK -> FAILED, UNREACHABLE; telegram.start isn't called
@Test
public void anotherBotIsRefused()                 // registration names another bot -> FAILED, UNREACHABLE; start isn't called
@Test
public void aBlockedBotHasItsOwnState()
@Test
public void aCodeThatWasNotSent()                 // Sent.FAILED -> FAILED, NOT_DELIVERED
@Test
public void endsInEveryServerState()              // no_account, no_connection, blocked, device_limit
@Test
public void worksWithoutASessionReference()       // null is sent as an empty string
@Test
public void aFailedAttemptLeavesNoKey()
@Test
public void aNewAttemptReplacesTheKey()
@Test
public void resumesOnce()                         // device id is stored: one self; active -> CONNECTED, pending or an error -> NOT_CONNECTED, the key is gone
@Test
public void ignoresASecondTap()
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Name and version for `register` come from the caller's `Server`: the device name of the system settings (`OrbitDevice` shows how it is read; copy the few lines, don't import it), `BuildConfig.MAUVE_VERSION_NAME`, the app language as a two-letter code.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Pair the phone with Aether`

---

### Task 3: The Telegram side

**Files:**
- Create: `aether/TelegramPairing.java`

- [x] **Step 1: `sessionRef`:** `TL_account.getAuthorizations`, the one with `flags & 1`, `AetherSessionRef.of(userId, date_created, api_id)`; null after 10 s or an error.
- [x] **Step 2: `start`:** resolve the bot with `getUserNameResolver()`, remember whether the chat exists (`dialogs_dict` and the message database), send `TL_messages_startBot` with `startParam` yourself. Not through `sendBotStart`: it asks which account to use and swallows the error. `YOU_BLOCKED_USER` and `USER_IS_BLOCKED` are `BOT_BLOCKED`.
- [x] **Step 3: Hide the message.** Take its id from the answer by `random_id`, process the updates, then delete it for both sides. If there was no chat before, delete the empty one too. The person sees neither a new chat nor a notification, and the bot still gets the code: it is delivered before the deletion.
- [x] **Step 4: Build.** The device check is in Task 5.
- [x] **Step 5: Commit** `Send the pairing code to the Aether bot`

---

### Task 4: The page comes alive

**Files:**
- Create: `aether/AetherConnector.java`
- Modify: `aether/ui/AetherActivity.java`, `tg/messenger/ApplicationLoader.java` (`postInitApplication`), `tg/messenger/MessagesController.java` (`performLogout`, next to `OrbitAccounts.onLogout`), `CHANGELOG.md`
- Test: `test/AetherConnectorTest.java`

**Interfaces:**
- Produces, UI thread:

```java
public final class AetherConnector {
    public static void connect(int account);
    public static void devices(int account, Utilities.Callback<List<AetherDevice>> done);      // null for an error
    public static void revoke(int account, String deviceId, Utilities.Callback<Boolean> done); // continues pairing on success
    public static void disconnect(int account);
    public static void refresh(int account);                                                    // asks for the state once
    /** Keys that must still be revoked, with their device ids. Kept until the server answers. */
    static void sendPending();
}
```

- [x] **Step 1: Write the failing tests** for the pending revocations over `FakePreferences`, `FakeKeys` and `FakeAether`:

```java
@Test
public void disconnectForgetsAtOnceAndRevokesLater()   // the server is down: NOT_CONNECTED now; the key is kept aside; sent later, then gone
@Test
public void onlyAcceptedStatesAreRevoked()             // from REVOKED or BLOCKED nothing is queued, the key goes
@Test
public void aKeyThatIsRefusedIsDone()                  // UNKNOWN_DEVICE or DEVICE_STATE: not asked again
@Test
public void connectingAgainKeepsTheOldRevocation()     // the new key has its own alias; the old one is still revoked
```

- [x] **Step 2: Implement.** Keeping an old key aside needs a second alias: `AetherKeys` gets `boolean setAside(long userId)` and `PrivateKey aside(long userId)`. Android Keystore can't rename, so the alias carries a counter that the preferences remember. Pending revocations are sent on the start, on Connect and when the network returns.
- [x] **Step 3: Actions.** Connect, Try again and Connect again call `connect`; Open the bot opens the state's link in the current account (`BotAccountRouter.allowNextOpen`), or the bot itself without one; the page asks `refresh` when it is shown, at most every 10 s, so coming back from the bot updates it.
- [x] **Step 4: The device limit.** The page loads the list, shows the usual loading rows meanwhile and Try again on an error. Revoke asks nothing: the button turns into a spinner, then the state goes back to Connecting by itself. This phone isn't in the list.
  - Left by stage 2a in `AetherActivity`: `deviceLimit` is a constant 5, because `AetherApi.devices` drops the server's `limit`; `updateState` returns early while the state is the same, so a list that arrives later must also call `bindState`; device rows are numbered by position, so derive their ids from the device id, or a revoked row disappears as the last one.
  - The page shows the account of `UserConfig.selectedAccount`. Its actions must use the same one, not `currentAccount` of the fragment.
- [x] **Step 5: Disconnect** with the dialog of the canvas. At once: NOT_CONNECTED.
- [x] **Step 6: Logging out:** revoke if the network allows it within the time Telegram takes to log out, then forget the state and the key. Never delay the logout.
- [x] **Step 7: Run the tests.** Expected: PASS.
- [x] **Step 8: Changelog,** Added: "**Aether:** connect your Aether account in mauve Preferences → Mauve Services → Aether. It takes one tap; mauve sends the bot a code and removes it from the chat."
- [x] **Step 9: Commits:** `Connect Aether from its page`, `Disconnect Aether and revoke its key`

---

### Task 5: Against production

- [x] **Step 1: Check the server first:** `curl -s -o /dev/null -w "%{http_code}" https://aether.xchunk.org/native/v1/devices/self`. Expected: 401 from Aether, not 404 from nginx. If it is 404, stop and tell the owner.
- [ ] **Step 2: Go through the states** and compare each with its board:
  - an account with Aether: Connected within a few seconds; the bot's "Устройства Mauve" lists the phone with its name;
  - no chat with the bot before: none appears, no notification; with a chat: the code isn't in it;
  - an account without Aether: No Aether account; after signing up, Try again connects;
  - Telegram Business switched off for the bot: Not connected to Telegram Business; back on: the page recovers by itself;
  - the bot blocked: Unblock the Aether bot;
  - revoked in the bot: Access was revoked; Connect again works;
  - airplane mode before the tap and in the middle;
  - the app killed while connecting;
  - two accounts, one connected.
- [x] **Step 3: The device limit** without five phones: connect, disconnect without a connection and connect again until the server refuses. Afterwards revoke the extra devices in the bot.
- [x] **Step 4: Search the log** (`adb logcat -d`) for the code, the device id and the start parameter. Expected: nothing.
- [x] **Step 5: Fix what differs,** each fix in its own commit.
- Checked on 2026-12-24 on Waydroid against production. Step 2 stays open for what needs another account or the owner's phone:
  - no chat with the bot before: both accounts had one;
  - No Aether account: both accounts have one;
  - Telegram Business switched on again: the second account shows Not connected to Telegram Business, coming back wasn't tried;
  - logging out with the key revoked;
  - a tap on Revoke that succeeds. Connecting did go on by itself when the extra devices went another way.
- Airplane mode doesn't cut the network of Waydroid. A proxy on this machine that drops the connections to Aether did.

---

### Task 6: The whole stage

- [x] **Step 1: Run** `--tests 'app.exteraless.aether.*'`. Expected: PASS.
- [x] **Step 2: Compare** the signatures of `AetherAccounts` and `AetherSessionRef` with the "Consumed from stage 2" blocks of plans 4, 5 and 7. If you had to change one, change those plans in a commit of their own.
- [x] **Step 3: Go through Review Focus** and write the result into the report.
