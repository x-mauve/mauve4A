# Aether Native 5: Background Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deleted messages arrive by themselves, whether their chat is open or not, and the Aether screen says how fresh they are.

**Architecture:** `AetherSync` runs one pass of the feed against interfaces and is tested without Android. `AetherSyncSchedule` decides when the next pass is due. `AetherFeed` ties both to the app: triggers, one pass per account at a time, telling the open chat and the chat list. The Aether screen reads one immutable `AetherSyncStatus`.

**Tech Stack:** Java 17, Room 2.8.4, Telegram settings widgets, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Background sync, Aether screen when connected, and call 6 of Agent's calls.

**Design artifact: required for Task 5.** The owner attaches it to the session. Tasks 1 to 4 don't need it. If it isn't there when Task 5 begins, stop, ask for it, and don't invent a look.

**Before:** `2026-12-23-aether-native-4-chat.md`. **Next:** stage 6, its plan is written from the design artifact.

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in `strings_oe_aether.xml`.
- **No WorkManager and no alarms.** The feed catches up from its cursor whenever the process runs.
- **Messages and the new cursor are saved in one transaction or not at all.**
- Nothing is sent for an account whose state isn't Connected.
- Message texts, chat ids, message ids, cursors and device ids never go to `FileLog`.
- Server limits: 100 events per page, 30 passes a minute with a burst of 10, first page reaches back 3 days and at most 500 messages.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `tg/` is `java/org/telegram/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/aether/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The app is killed between the server's answer and the save: the same page comes again, nothing is lost or doubled. (Task 1)
- The phone was off for a month and the key expired: after connecting again, old chats are asked once more. (Task 1)
- The server's key was rotated and the cursor no longer opens: the feed restarts by itself. (Task 1)
- Somebody deletes 5,000 messages at once with the chat open: the app stays responsive and shows the latest ones. (Task 3)
- The network is down for hours: the pauses grow to an hour and end at once when the network is back. (Tasks 2, 3)

---

### Task 1: One pass

**Files:**
- Create: `aether/AetherSync.java`
- Modify: `aether/AetherCache.java`, `aether/RoomAetherCache.java`, `aether/AetherHttp.java` (`long now()`: the clock with the server's correction), `test/FakeCache.java`
- Test: `test/AetherSyncTest.java`

**Interfaces:**
- Consumes: `AetherApi.Feed`, `AetherApi.Result`, `AetherError`.
- Produces:

```java
// AetherCache, new
static final class SyncState { final String deviceId, cursor; final int epoch; final long lastSuccessAt; final boolean firstPassDone; }
SyncState syncState(long userId);                              // never null
void saveFeed(long userId, List<AetherMessage> messages, SyncState next);   // one transaction
void clear(long userId);                                       // messages, ranges, cursor; keeps the epoch

final class AetherSync {
    static final int MAX_PAGES = 20;
    interface Source { AetherApi.Result<AetherApi.Feed> page(String cursor); }
    static final class Pass {
        final Set<Long> peers;            // chats that got something
        final boolean more;               // stopped at MAX_PAGES
        final AetherError error;          // null when it went well
    }
    AetherSync(AetherCache cache, LongSupplier now);
    Pass run(long userId, String deviceId, Source source);
}
```

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void startsWithoutACursorAndGoesOn() {
    source.answer(feed(List.of(message(7, 1)), "c1", true, 500)).answer(feed(List.of(message(8, 2)), "c2", false, 0));
    Pass pass = sync.run(ME, "d1", source);
    assertEquals(Arrays.asList(null, "c1"), source.cursors);
    assertEquals(Set.of(7L, 8L), pass.peers);
    assertEquals("c2", cache.syncState(ME).cursor);
    assertTrue(cache.syncState(ME).firstPassDone);
}

@Test
public void continuesFromTheSavedCursor()
@Test
public void aFailedSaveDoesNotMoveTheCursor()        // cache.failNext: run throws nothing, the cursor is the old one, error is SERVER
@Test
public void keepsWhatCameBeforeAnError()             // page 1 fine, page 2 NETWORK: cursor c1, error, firstPassDone false
@Test
public void stopsAfterTwentyPages()                  // more is true, 20 requests
@Test
public void anotherDeviceStartsOver()                // the saved deviceId is "d1", run with "d2": the first cursor is null
@Test
public void restartsWhenTheCursorIsRefused() {
    // saved cursor "old"; answers BAD_REQUEST, then a first page: cursors are ["old", null], no error
}
@Test
public void doesNotRestartTwice()                    // BAD_REQUEST without a cursor: error, one request more at most

@Test
public void noGapKeepsTheRanges() {
    // lastSuccessAt 10_000, the new feed's since 9_000: the epoch stays
}
@Test
public void aGapMakesEveryRangeUnasked() {
    // lastSuccessAt 10_000, since 20_000: epoch + 1, the messages stay
}
@Test
public void aSmallClockErrorIsNotAGap()              // since 10_200 with lastSuccessAt 10_000: 300 seconds are allowed
@Test
public void theFirstFeedEverIsNotAGap()              // lastSuccessAt 0
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** `lastSuccessAt` is `now()` taken before the request of the last page, so a deletion that happens meanwhile isn't lost. It is written only when a pass ends without an error and without `more`. The gap is judged on the page that carries `since`.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Commit** `Read the feed of deleted messages`

---

### Task 2: When to sync, and what to say

**Files:**
- Create: `aether/AetherSyncSchedule.java`, `aether/AetherSyncStatus.java`
- Test: `test/AetherSyncScheduleTest.java`

**Interfaces:**
- Produces, both without Android:

```java
/** Milliseconds everywhere. One per account. */
final class AetherSyncSchedule {
    enum Reason { START, RESUME, CONNECTED, NETWORK, TIMER, DELETED, TAP }
    /** How long to wait before a pass, or -1 for none. */
    long delay(Reason reason, long now);
    /** Call after a pass. @return the wait before the next one that nobody has to ask for */
    long finished(Reason reason, AetherSync.Pass pass, long now);
}

public final class AetherSyncStatus {
    public enum Kind { FIRST, SYNCING, FRESH, OFFLINE, STOPPED }
    public final Kind kind;
    public final long lastSuccessAt;      // Unix seconds, 0 for never
    static AetherSyncStatus of(boolean active, boolean running, boolean failed, AetherCache.SyncState state);
}
```

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void aDeletionWaitsForTheServer() {
    assertEquals(3_000, schedule.delay(DELETED, 0));
    assertEquals(15_000, schedule.finished(DELETED, empty(), 0));   // the server didn't know yet
    assertEquals(MINUTES.toMillis(15), schedule.finished(DELETED, empty(), 0));  // only once
}
@Test
public void aDeletionThatArrivedNeedsNoSecondLook()  // finished(DELETED, brought(7)) is 15 minutes
@Test
public void backsOff()                               // failures: 30 s, 2 min, 10 min, 1 h, 1 h; a success starts over
@Test
public void waitsAsLongAsTheServerSays()             // RATE_LIMITED with retry_after 90: 90 s, and no trigger gets in earlier
@Test
public void theNetworkCutsThePauseShort()            // after a NETWORK failure: delay(NETWORK) is 0, delay(TAP) is 0
@Test
public void tappingIsLimited()                       // the second TAP within 10 s: -1
@Test
public void comingBackIsLimited()                    // RESUME within 60 s of a success: -1
@Test
public void goesOnWhenThereIsMore()                  // pass.more: 5 s
@Test
public void namesTheState()                          // every Kind once, FIRST before SYNCING while firstPassDone is false
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** The regular interval is 15 minutes.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Commit** `Decide when to sync deleted messages`

---

### Task 3: In the app

**Files:**
- Create: `aether/AetherFeed.java`
- Modify: `tg/messenger/ApplicationLoader.java` (`postInitApplication`), `tg/ui/LaunchActivity.java` (~7575), `tg/messenger/MessagesController.java`, `aether/AetherAccounts.java`, `tg/messenger/NotificationCenter.java` (`aetherSyncDidChange`), `tg/ui/ChatActivity.java`, `CHANGELOG.md`

**Interfaces:**
- Consumes: Tasks 1 and 2, `AetherChats`, `AetherEmptiedDialogs.refresh`; from stage 2 what plan 4 lists, plus `String AetherAccounts.deviceId(long userId)`, null without a key.
- Produces:

```java
public final class AetherFeed {
    public static void request(int account, AetherSyncSchedule.Reason reason);   // any thread
    public static void onDeleted(int account);                                   // a deletion in a private chat
    public static AetherSyncStatus status(int account);
}
```

  - `NotificationCenter.aetherSyncDidChange`, per account, no arguments, on the UI thread

- [ ] **Step 1: Implement `AetherFeed`.** One pass per account at a time; a request during a pass is remembered and runs after it. Every request first checks `AetherAccounts.isActive`. An error goes to `AetherAccounts.report`; a state that isn't Connected cancels the timers. After a pass: refresh `AetherEmptiedDialogs`, then post `aetherMessagesDidLoad` for the chats that are open. For an open chat without live messages ask `AetherChats.onHistoryLoaded` for the whole chat instead: it shows the latest 200 from the cache.
- [ ] **Step 2: Triggers.** `START` from `postInitApplication`, 5 s after it, so a process woken by a push syncs too. `RESUME` from `LaunchActivity.onResume`, next to `Orbit.onResume()`. `CONNECTED` when `AetherAccounts` moves an account to Connected. `NETWORK` on `didUpdateConnectionState` when the state becomes `ConnectionStateConnected`. `onDeleted` where AyuGram's hook stood in `processUpdateArray`, when `deletedMessages` has the key 0 (private chats come without a dialog id), and for the person's own deletions, which Telegram doesn't report back: at the end of `deleteMessages`, `deleteDialog` and `deleteMessagesRange` for `AetherChats.isLive` chats.
- [ ] **Step 3: Held messages.** A server copy of a message that is held on the screen doesn't replace it: the id is already in the chat. Check that it does replace it after reopening.
- [ ] **Step 4: Device check** with a second account. Expected:
  - with the chat closed, a message deleted by the other side stands in the chat on the next opening, without a request for the range;
  - with the app closed and started again, too;
  - a chat cleared by the person fills again with deleted messages within a few seconds, and stays empty when "Also remove from mauve" was ticked;
  - a chat cleared by the other side stays in the list with its last message as the preview;
  - airplane mode on and off: one pass right after the network is back;
  - 1,000 messages deleted at once: scrolling stays smooth;
  - no request while the account isn't connected.
- [ ] **Step 5: Changelog,** in the Aether entry: deleted messages arrive in the background.
- [ ] **Step 6: Commit** `Sync deleted messages in the background`

---

### Task 4: Clear cache

**Files:**
- Modify: `aether/AetherFeed.java`, `aether/AetherChats.java`
- Test: `test/AetherSyncTest.java`

**Interfaces:**
- Produces: `AetherFeed.clearCache(int account, Runnable done)`: waits for a running pass, clears, then requests a pass with the reason `CONNECTED`

- [ ] **Step 1: Write the failing test:** after `cache.clear` the next pass starts without a cursor, `firstPassDone` is false, and a range that was covered is a hole again. Run it.
- [ ] **Step 2: Implement.** The list of removed messages lives in another database and isn't touched. Run the test. Expected: PASS.
- [ ] **Step 3: Commit** `Add clearing the Aether cache`

---

### Task 5: On the Aether screen (needs the design artifact)

**Files:**
- Modify: the Aether screen of stage 2 in `aether/ui/`, `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`, `strings_oe_aether.xml` in both languages, `CHANGELOG.md`

Look, order and wording follow the artifact. What each part does is fixed here:

- [ ] **Step 1: Sync status** in its four variants, with these meanings and default texts:

| Kind | English | Russian |
|---|---|---|
| `FIRST` | Loading recent deleted messages… | Загружаем недавние удалённые сообщения… |
| `SYNCING` | Syncing… | Синхронизация… |
| `FRESH` | Up to date, %s | Обновлено %s |
| `OFFLINE` | No connection, last synced %s | Нет подключения, последняя синхронизация %s |

`%s` is a relative time from `LocaleController`. The text updates every minute while the screen is open. A tap calls `AetherFeed.request(account, TAP)`. With "MD3 Loaders" on, the indicator is the M3 Expressive one (`M3CircularProgress.STYLE_LOADING_INDICATOR`), otherwise the usual one.
- [ ] **Step 2: Clear cache.** The confirmation says that deleted messages will be downloaded again and that the list of removed ones stays.
- [ ] **Step 3: Appearance of deleted messages:** reply as a quote, translucency, icon instead of the word, the word (only while the icon is off), color. Keys and behavior as before (`replyToDeletedAsQuote`, `translucentDeletedMessages`, `useDeletedIcon`, `customDeletedMark`, `deletedMarkColor`); the text and color dialogs come from `git show bf086a959:TMessagesProj/src/main/java/app/exteraless/settings/OpenExteraAyuMomentsActivity.java`, `showDeletedMarkDialog` and `showDeletedMarkColorPicker`. A change is visible in an open chat without a restart.
- [ ] **Step 4: Links and search.** Links to these rows of AyuMoments open them on the Aether screen; the settings search finds them. Without a configured Aether they lead nowhere and aren't found.
- [ ] **Step 5: Device check:** all four statuses (airplane mode for `OFFLINE`, Clear cache for `FIRST`), light and dark theme, Russian, a large font.
- [ ] **Step 6: Changelog,** Changed: the appearance of deleted messages is now set in Mauve Services → Aether.
- [ ] **Step 7: Commits:** `Show the sync status of Aether`, `Move the look of deleted messages to the Aether screen`

---

### Task 6: The whole stage

- [ ] **Step 1: Run** `--tests 'app.exteraless.aether.*'`. Expected: PASS.
- [ ] **Step 2: Watch the traffic for half an hour** with the app in the background: at most one pass in 15 minutes when nothing is deleted.
- [ ] **Step 3: Go through Review Focus** and write the result into the report.
