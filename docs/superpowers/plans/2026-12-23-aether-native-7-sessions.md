# Aether Native 7: Sessions and Finish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ending a Telegram session takes its Aether key with it, Devices can show only mauve sessions, plugins are kept out of the package, and the whole feature passes in a release build.

**Architecture:** `AetherSessions` matches Telegram sessions with Aether devices by the session reference, in pure functions. `AetherRevocations` is a small persistent queue: what to revoke is written down first and sent when the server answers, so a lost connection changes nothing. Telegram's code calls only `AetherSessions`.

**Tech Stack:** Java 17, Telegram `SessionsActivity`, Python plugin runtime, pytest, JUnit 4, R8.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Sessions and Safety, and Rules for every step.

**Look:** the "Mauve · Aether" canvas, board `Devices`; and `docs/superpowers/tmp/2026-12-23-aether-visual-design.md`. Devices keeps its look: only the checkbox, the label and the two notes are new. For the checks at the end every board counts. **If the canvas isn't attached to the session, stop and ask for it.**

**Before:** every other stage, the last one is `2026-12-23-aether-native-6b-history.md`. **Next:** the owner merges the branch into `mauve-1.0`.

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in `strings_oe_aether.xml`.
- **Nothing here may delay or stop the ending of a Telegram session.** Aether follows it, and an Aether error is never shown there.
- Session references, device ids and session hashes never go to `FileLog`.
- The server lists and revokes devices only for an account that is Connected or at the device limit. At most 5 devices, 12 requests a minute with a burst of 6.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `tg/` is `java/org/telegram/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/aether/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- At the end of the session update the Notion space "Aether Native": "Статус и журнал", and what the checks found in "Открытые вопросы".

**Consumed from stage 2.** `AetherAccounts` as listed in plans 4 and 5, and the reference it already sends when it registers a device:

```java
final class AetherSessionRef {
    /** First 16 hex digits of SHA-256("mauve-native|<userId>|<dateCreated>|<apiId>"). */
    static String of(long userId, int dateCreated, int apiId);
}
```

## Review Focus

- A session is ended while Aether is unreachable: the key is revoked at the next sync, also after a restart. (Task 1)
- "Terminate all other sessions" with a device that has no session reference: it is revoked too. (Task 1)
- A stranger logs in, connects Aether, and the person presses "No, it's not me": that key goes as well. (Tasks 1, 3)
- The filter is on and a login waits for its password: it stays visible, because it may be a stranger. (Task 2)
- Telegram refuses to end a session: its key stays. (Task 3)

---

### Task 1: Matching and revoking

**Files:**
- Create: `aether/AetherSessions.java`, `aether/AetherRevocations.java`
- Modify: `aether/AetherFeed.java`, `aether/AetherAccounts.java` (logout)
- Test: `test/AetherSessionsTest.java`, `test/AetherRevocationsTest.java`

**Interfaces:**
- Consumes: `AetherDevice`, `AetherDevices`, `AetherApi.devices`, `AetherApi.revoke`, `FakePreferences` (`TMessagesProj/src/test/java/app/exteraless/`).
- Produces:

```java
public final class AetherSessions {
    /** The API ID of the build and the one that the person has set. */
    public static Set<Integer> appIds();
    /** Made by this app, or known to Aether. */
    public static boolean isMauve(TLRPC.TL_authorization session, long userId, Set<Integer> appIds, Set<String> refs);
    public static boolean isConnected(TLRPC.TL_authorization session, long userId, Set<String> refs);

    /** Revokes what is still queued. Blocks. */
    static void sendQueued(long userId);

    // For Telegram's code, UI thread, silent
    public static void onEnded(int account, TLRPC.TL_authorization session);
    public static void onEndedAllOthers(int account);
    public static void onLoginDenied(int account, int date);
}

final class AetherRevocations {
    interface Server {
        boolean isThisPhone(String deviceId);          // never revoked
        AetherApi.Result<AetherDevices> devices();     // the list is in it
        AetherApi.Result<Boolean> revoke(String deviceId);
    }
    AetherRevocations(SharedPreferences preferences);
    void addSession(long userId, String ref);
    void addOthers(long userId, long until);       // every other device connected up to then
    void addSince(long userId, long from, long until);  // every other device connected in between
    /** Blocks, unless a pass of the account runs: that one goes round again. What failed stays queued. */
    void send(long userId, Server server);
    void onLogout(long userId);
}
```

- [x] **Step 1: Write the failing tests**

```java
// AetherSessionsTest
@Test
public void knowsMauveByItsApp()                    // api_id == appId without a known reference
@Test
public void knowsMauveByItsKey()                    // another api_id, its reference is in refs
@Test
public void otherAppsAreNotMauve()

// AetherRevocationsTest: devices d1 (current), d2 (ref "a", created 100), d3 (ref "", created 200), d4 (ref "b", created 300)
@Test
public void revokesTheDeviceOfASession() {
    queue.addSession(ME, "a");
    queue.send(ME, server);
    assertEquals(List.of("d2"), server.revoked);
    queue.send(ME, server);
    assertEquals(1, server.listed);                 // nothing left to ask about
}
@Test
public void aSessionWithoutAKeyIsDone()             // ref "zzz": listed once, nothing revoked, the queue is empty
@Test
public void neverRevokesThisDevice()                // its own reference, addOthers and addSince: d1 stays
@Test
public void revokesAllOthersWithoutAReferenceToo()  // addOthers(250): d2, d3; d4 was connected later and stays
@Test
public void revokesWhatADeniedLoginConnected()      // addSince(270): d4; addSince(330): d4 too, clocks may differ by 60 s
@Test
public void keepsWhatCouldNotBeSent() {
    server.failRevoking = true;
    queue.addSession(ME, "a");
    queue.send(ME, server);
    server.failRevoking = false;
    new AetherRevocations(preferences).send(ME, server);    // after a restart
    assertEquals(List.of("d2"), server.revoked);
}
@Test
public void aDeviceThatIsGoneIsDone()               // NOT_FOUND on revoke, and Result(false): not queued anymore
@Test
public void accountsDoNotMix()
@Test
public void loggingOutForgetsTheQueue()
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Preferences file `mauve_aether_revocations`, not in the settings backup. The three `on…` methods write to the queue on the calling thread and send in `Aether.execute`; they do nothing for an account without a key. `AetherFeed` calls `send` before every pass. A session without `date_created` isn't queued by reference.
  `AetherFeed` came with stage 5: it calls `AetherSessions.sendQueued(userId)` before every pass, on the thread of the pass.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Revoke Aether keys of ended sessions`

Until Task 3 nothing calls it.

---

### Task 2: Only mauve Sessions

**Files:**
- Modify: `tg/ui/SessionsActivity.java`, `tg/ui/Cells/SessionCell.java`, `strings_oe_aether.xml` in both languages, `CHANGELOG.md`

- [x] **Step 1: Strings** of the section "Devices" of the visual design: `OEAetherOnlyMauve`, `OEAetherSessionConnected`, `OEAetherTerminateNote`, `OEAetherSessionsNote`, `OEAetherNoMauveSessions`.
- [x] **Step 2: The checkbox.** A section of its own over the list, under the header "Active sessions", only for `currentType == 0`, a configured Aether and at least one other session. Off on every opening. When on, the list shows sessions that `isMauve`, connected bots are hidden. "Terminate all other sessions" stays above and still ends all of them. Sessions waiting for a password always stay. With nothing left, `OEAetherNoMauveSessions`.
- [x] **Step 3: One list for rows and taps.** `sessions` stays complete. Every place that turns a position into a session (`position - otherSessionsStartRow`: the click handler, the adapter, the termination code) reads the filtered list, and removals go to both. Check each use of `sessions.get(` and `sessions.size()`.
- [x] **Step 4: The label.** When the account is Connected, ask `AetherApi.devices` once after the sessions are loaded; the rows update when it answers. `SessionCell` gets `setAetherConnected(boolean)` and shows the label as a soft pill with the Aether icon on a line of its own, so the row grows by its height. An error means no labels. This device has it too.
- [x] **Step 5: The notes.** While the account is Connected, the note under "Terminate all other sessions" gets the first one after its own text, and the note under the list the second one.
- [ ] **Step 6: Device check** against the board `Devices`, with mauve and Telegram Desktop on one account. Expected: with the filter Desktop disappears and mauve stays; a tap opens the right session; ending one with the filter on removes the right row; turning the filter off brings the rest back; Web sessions look as before.
- [x] **Step 7: Changelog,** Added: "**Devices:** show only mauve sessions, and see which ones are connected to Aether."
- [x] **Step 8: Commit** `Add a filter for mauve sessions`

---

### Task 3: Ending sessions

**Files:**
- Modify: `tg/ui/SessionsActivity.java`, `tg/messenger/UnconfirmedAuthController.java` (`deny`, ~400), `CHANGELOG.md`

- [x] **Step 1: Call Task 1 only after Telegram confirmed.** `onEnded` in the success branches of the three `resetAuthorization` requests (~535, ~591, ~628). `onEndedAllOthers` in both `resetAuthorizations` answers (~366, ~406) when the response is `TL_boolTrue`, before the check for a closed screen. `onLoginDenied` in `deny` of a login, not of a bot, with the date of that login.
- [ ] **Step 2: Device check** with two phones or a phone and Waydroid, both connected. Expected:
  - ending the other's session: the other logs out, and `GET /devices` no longer lists it (the label and the count in the Aether bot);
  - the same in airplane mode right after Telegram confirmed: revoked after the network returns;
  - ending all others leaves this phone connected;
  - logging out here removes this device from the bot's list.
- [x] **Step 3: Changelog,** in the Aether entry: ending a session in Devices also closes its access to Aether.
- [x] **Step 4: Commit** `End Aether access together with the session`

---

### Task 4: Plugins

**Files:**
- Modify: `java/app/exteraless/plugins/PluginSinkGate.java` (`DENIED_CLASSES`), `TMessagesProj/src/main/python/extera_utils/plugin_loader.py` (`_JAVA_CLASS_DENIED_PREFIXES`), `tests/test_reflection_gate.py`

- [x] **Step 1: Write the failing test.** Add `app.exteraless.aether.AetherApi` and `app.exteraless.aether.ui.RemoveFromMauveCheck` to the targets of `test_interior_targets_denied_for_plugin_frames`. Run `python3 -m pytest tests/test_reflection_gate.py -q`. Expected: FAIL.
- [x] **Step 2: Add the prefix `app.exteraless.aether.`** to both lists. Run it. Expected: PASS.
- [x] **Step 3: Check what else holds the data.** The two databases and the two preference files are in directories `audit_gate.py` already closes (`_SEALED_DIRS`). Add a test with the path of `mauve-aether` next to the existing ones for `databases`.
  Only writing was closed: a plugin with the permission for files could read them. Now it needs the one for messages, as for Telegram's own database.
- [ ] **Step 4: Device check:** a test plugin with `from app.exteraless.aether import AetherApi` gets an ImportError and the app goes on; a plugin from the catalog that was fine before still loads.
- [x] **Step 5: Run all plugin tests:** `python3 -m pytest tests/ -q`. Expected: the same result as before the task, plus the new cases.
- [x] **Step 6: Commit** `Close the Aether package to plugins`

---

### Task 5: Release build

- [x] **Step 1: Check the build values.** `AETHER_NATIVE_SERVER_KEYS` reaches a release build made by CI: either its default in `TMessagesProj/build.gradle` has the production key, or the repository's `LOCAL_PROPERTIES` secret does. Only the owner can see the secret; ask. Without the key the released app has no Aether and nothing else shows it.
  The default has the key, and it is in the dex. `LOCAL_PROPERTIES` was last changed on 2026-10-26, before Aether Native existed, and an empty value falls back to the default.
- [x] **Step 2: Build** `./gradlew :TMessagesProj:assembleRelease -x :TMessagesProj:uploadCrashlyticsMappingFileRelease`. Without `-x` the build sends the mapping file to Firebase. Expected: SUCCESSFUL.
- [x] **Step 3: Install it over the previous mauve release** on a phone or, with `NATIVE_TARGET=x86_64`, on Waydroid. The debug and release signatures differ, so don't uninstall the owner's app to make room: ask first. Expected: the update keeps accounts and settings, the AyuGram tables and attachments are gone, connecting works.
  On Waydroid over a debug build of the same signature. The step from the published `1.0.0-preview.1` was done on a clean emulator with made-up AyuGram rows and files, without an account.
- [x] **Step 4: Search the log** of that session (`adb logcat -d`) for the pairing code, the device id, a known chat id and a word from a deleted message. Expected: nothing.

---

### Task 6: Manual checks

Write the result of every line into the report. A failure becomes its own fix with its own commit, or an open question in Notion when it is the owner's call.

**Shortened by the owner on 2026-12-26.** Most of these checks happen after the release, in everyday use, and what they find is fixed in Mauve 1.1. The lines stay open because none was done in full. Checked before the release, on Waydroid against production:

- connecting, disconnecting and connecting again, with Orbit connected all the time;
- messages deleted by the other side and by oneself, with the tick and without, a second Delete, restoring one chat and all, export, an erased list and its import;
- deletions made without a connection to Aether, a restart meanwhile, Try again; Clear cache;
- the dialogs for deleting in a group, a channel, a secret chat and Saved Messages have no tick of Aether, and a message deleted in a secret chat goes away;
- every screen in the light theme in English and in the dark theme in Russian, next to its board.

- [ ] **Connecting:** a new account; a blocked bot; an account without Aether; Aether without a Business connection; a sixth device; the network off in the middle; the app killed in the middle; a second Telegram account next to the first; the code message isn't left in the chat with the bot.
- [ ] **States:** revoke this phone in the bot, then return to mauve: Revoked, old deleted messages still visible, Connect again works.
- [ ] **Chats:** text with every kind of formatting, each attachment type, a reply, a forward, an album, an edited message; both the other side's and one's own; a chat with a bot; scrolling through a year of history; jumping to a date and to a search result.
- [ ] **Removing:** a message, several, days, clearing, deleting a chat, each with the tick and without; restoring one chat and all; export, import on the same account, import of another account's file.
- [ ] **Sync:** a day offline; airplane mode; Clear cache; the phone's clock wrong by a day.
- [ ] **History and settings:** an edited message, a deleted edited one, one without history, a plan that doesn't include it; each Aether setting changed here and seen in the bot.
- [ ] **Not touched:** groups, channels, secret chats, Saved Messages and the Telegram service chat behave as in Telegram; Orbit connects and disconnects independently; private chats don't show up on the Aether screens while hidden; Ghost Mode and the other Privacy options work.
- [ ] **Canvas:** every board of the "Mauve · Aether" canvas next to its screen, all 27; each difference is either in the table "Where the app differs from the canvas" or gets fixed.
- [ ] **Looks:** light, dark and a custom theme, Russian and English, a large font, a tablet width, right-to-left.

---

### Task 7: Closing

- [x] **Step 1: Changelog.** Read the whole `[Unreleased]` as one text: one Aether entry under Added, the AyuGram list of the spec's "What goes away with AyuGram" under Removed, nothing about fixes to things that were never released.
- [x] **Step 2: Documents.** `README.md` mentions Aether if it describes the features AyuGram gave; `AGENTS.md` lists the package `app/exteraless/aether/` only if it lists its neighbors by name.
- [x] **Step 3: Leftovers.** `git grep -in "TODO\|FIXME" -- '*aether*'` is empty; every string in `strings_oe_aether.xml` is used and exists in both languages; `git log mauve-1.0..` has no commit that changes the APK without its version code.
- [x] **Step 4: Commit** `Describe Aether in the changelog`
- [x] **Step 5: Delete the temporary design spec.** Only when nothing on the canvas is left to fix: move to the main spec what is still worth knowing (the table of colors and the one of differences), change its section Design so that it doesn't name the file, then `git rm -r docs/superpowers/tmp`. **Commit** `Remove the temporary design of Aether`
- [ ] **Step 6: Hand over** with superpowers:finishing-a-development-branch. Merging and pushing are the owner's decision.

---

## Review of the whole feature, 2026-12-26

One fresh reviewer read `mauve-1.0...claude/aether-7b-release`. Nothing critical. Fixed, each in a commit of its own:

- after `no_connection` or `blocked` nothing asked the server again until the Aether page was opened;
- two requests that failed to sign within a moment cost the phone its key;
- one's own deleted message could be edited, by the up arrow of a keyboard or in a checklist;
- a plugin without permissions could copy the databases of Aether through the app's own code;
- chats that the other side had emptied before the update came back empty.

Two leftovers of plan 4 are fixed as well: buttons, polls and reactions of a held message, and the promise in a topic of a bot.

Small things that nobody fixed:

- A portion of a chat that failed to load isn't asked again until the chat is reopened or scrolled.
- The cache of an account stays on the disk if the app dies in the middle of logging out.
- The SQL of the Room databases and their migration, `AetherEmptiedDialogs` and `TelegramPairing.hide` have no automated tests, only device checks.
