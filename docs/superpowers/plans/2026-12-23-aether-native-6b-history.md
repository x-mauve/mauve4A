# Aether Native 6b: Edit History and Removed Messages Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An edited message shows what it said before, and messages removed from mauve can be seen, restored and carried to another phone.

**Architecture:** `AetherHistory` loads and remembers versions in memory; the popup is one view inside the app's own message popup. The list of removed messages of stage 4 gets counting, a file format and merging, all pure; the screen draws it.

**Tech Stack:** Java 17, `ItemOptions`, `UniversalRecyclerView`, Storage Access Framework, Gson, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Edit history, Removed messages, and calls 10 and 11 of Agent's calls.

**Look:** the "Mauve · Aether" canvas, boards `EditHistory`, `HistoryStates`, `HistoryPlan`, `Removed`, `RemovedEmpty`; and `docs/superpowers/tmp/2026-12-23-aether-visual-design.md`. In the three history boards only the popup and the bulletin count, the chat is a placeholder. **If the canvas isn't attached to the session, stop and ask for it.**

**Before:** `2026-12-23-aether-native-6a-account.md`. **Next:** `2026-12-23-aether-native-7-sessions.md`

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in `strings_oe_aether.xml`, with the texts of the visual design word for word.
- **Versions of a message are never written to the disk:** how many a person may see depends on the plan.
- **The exported file has chat ids and message numbers, no texts and no names.** Nothing in it says that a chat is private.
- **A hidden private chat isn't on the Removed messages screen or in any number of removed messages** while its folder is closed. Restore all and Export do include it.
- Server limit for the history: 20 a minute with a burst of 5.
- Classes of `aether/` that `aether/ui/` needs become public with public members; the rest stays package-private.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `tg/` is `java/org/telegram/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/aether/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- Compare every finished screen with its board side by side and list the differences in the report.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The popup is closed while it is loading, or the chat is: nothing appears later, nothing crashes. (Tasks 1, 2)
- A message is edited again after its history was opened: the next opening asks anew. (Task 1)
- Fifty long versions on a small screen: the popup stops at 60% of the height and scrolls. (Task 2)
- A file from another account, a broken one, one from a newer mauve, a photo picked by mistake: each says why, and the list stays as it was. (Tasks 3, 4)
- The same file imported twice, or an old file after a restore: nothing that was restored later goes away again. (Task 3)

---

### Task 1: Loading the history

**Files:**
- Create: `aether/AetherHistory.java`
- Test: `test/AetherHistoryTest.java`

**Interfaces:**
- Consumes: `AetherApi.history`, `AetherApi.History`, `AetherMessage.Version`, `AetherError`.
- Produces:

```java
final class AetherHistory {
    interface Server { AetherApi.Result<AetherApi.History> load(long peer, int messageId); }
    static final int KEPT = 50;                       // messages in memory

    AetherHistory(Server server, Executor background, Executor ui);
    /** @param editDate part of the key: another edit makes the copy old. @return cancels it */
    Runnable load(long userId, long peer, int messageId, int editDate, Utilities.Callback<AetherApi.Result<AetherApi.History>> done);
    void onLogout(long userId);

    /** Whether the menu offers it. */
    static boolean isOffered(boolean live, boolean deleted, boolean hasHistory, int editDate, boolean editHidden);
}
```

- [x] **Step 1: Write the failing tests**

```java
@Test
public void asksOnce()                            // the second load of the same edit: from memory, no request
@Test
public void asksAgainAfterAnotherEdit()
@Test
public void doesNotRememberErrors()
@Test
public void aCancelledLoadSaysNothing()
@Test
public void keepsFiftyMessages()
@Test
public void accountsDoNotMix()
@Test
public void isOfferedForEditedMessages() {
    assertTrue(isOffered(true, false, false, 1764633600, false));    // edited
    assertFalse(isOffered(true, false, false, 0, false));            // never edited
    assertFalse(isOffered(true, false, false, 1764633600, true));    // Telegram hides the edit, as for a reaction
    assertTrue(isOffered(true, true, true, 0, false));               // deleted, the server has history
    assertFalse(isOffered(true, true, false, 0, false));
    assertFalse(isOffered(false, false, true, 1764633600, false));   // not a live chat
}
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Run them. Expected: PASS.
- [x] **Step 4: Commit** `Load the edit history from Aether`

---

### Task 2: The popup

**Files:**
- Create: `aether/ui/AetherHistoryPopup.java`
- Modify: `tg/ui/ChatActivity.java` (the message menu and `OPTION_HISTORY`), `CHANGELOG.md`

**Interfaces:**
- Consumes: `AetherHistory`, `AetherMessageMapper.entities` and `label`, `AetherPlanBulletin`, `AetherFormat.planName`, `AetherOverviewStore.last`.
- Produces: `AetherHistoryPopup.show(ChatActivity chat, ChatMessageCell cell, MessageObject message)`

- [x] **Step 1: The menu item** "Edit history" with `aether_history_24`, in the place stage 3 left empty: before the last item. `isOffered` decides; for a deleted message `hasHistory` comes from `AetherCache.message`, for a held one from its edit date. The old string `EditsHistoryMenuText` goes.
- [x] **Step 2: The popup** is `ItemOptions` over the message cell, so the dimming, the blur and the position are the app's. Inside, one view 280 dp wide: the header, a gap, the content, at most 60% of the screen high. It changes its height smoothly when the content arrives.
- [x] **Step 3: Contents** by the boards: the spinner; versions with "Now" in the accent color and "Until {time}" below; the note after a gap when `truncated`; no versions, which is also what `NOT_FOUND` means; the error with Try again.
  - A version is its text with its formatting, links not clickable, with the attachment line in italics before it when it has one. The time is `editedAt`: the server says when the version stopped being the current one. Another day adds the date.
  - The plan's name in the note comes from the last overview. Without one: "Only the last {50} versions are shown. Higher plans show more." / «Показаны только последние {50} версий. Тарифы выше показывают больше.»
- [x] **Step 4: The plan doesn't include it** (`PLAN_REQUIRED`): the popup closes, the bulletin of `HistoryPlan` shows with the tier and the link of the error.
- [x] **Step 5: Device check:** the other side's and one's own edited message; a deleted one with edits; a photo with an edited caption; a message edited 20 times; a small screen and a large font; an account on a plan without the history; airplane mode; closing at each moment. A copied text of a version isn't needed.
  - Left for after the release, by the owner's decision: albums and a plan without the history.
- [x] **Step 6: Changelog,** in the Aether entry: Edit history in the menu of an edited message. **Commit** `Show the edit history from Aether`

---

### Task 3: The file and the numbers

**Files:**
- Create: `aether/AetherRemovedFile.java`, `aether/AetherRemovedChats.java`
- Modify: `aether/AetherRemoved.java`, `aether/AetherCache.java`, `aether/RoomAetherCache.java`, `test/FakeCache.java`
- Test: `test/AetherRemovedFileTest.java`, `test/AetherRemovedChatsTest.java`

**Interfaces:**
- Consumes: `AetherRemoved` with its records and store.
- Produces:

```java
final class AetherRemovedFile {
    static final int SCHEMA_VERSION = 1;
    enum Problem { NONE, NOT_A_LIST, ANOTHER_ACCOUNT, NEWER }
    static final class Parsed { final Problem problem; final List<AetherRemoved.Message> messages; final List<AetherRemoved.Range> ranges; }

    static String write(long userId, List<AetherRemoved.Message> messages, List<AetherRemoved.Range> ranges);
    static Parsed read(long userId, String json);
}

// AetherRemoved, new
String export(long userId);
/** The later change wins, for messages also over other dates or keys that cover them. @return how many records changed */
int merge(long userId, AetherRemovedFile.Parsed parsed);

// AetherCache, new
interface KeyVisitor { void visit(long peer, int messageId, int date); }
void forEachKey(long userId, KeyVisitor visitor);

final class AetherRemovedChats {
    static final class Chat { final long peer; final int count; }
    /** Chats with removed messages this phone knows, the biggest number first. */
    static List<Chat> list(AetherCache cache, AetherRemoved removed, long userId, LongPredicate isHidden);
    static int total(List<Chat> chats);
}
```

- [x] **Step 1: Write the failing tests**

```java
@Test
public void writesTheFormatOfTheSpec()            // equals the JSON of the spec's example, keys and types
@Test
public void readsItsOwnFile()
@Test
public void refusesWhatItCannotRead()             // "", "<html>", "[]", {} and a list without schema_version: NOT_A_LIST
@Test
public void refusesAnotherAccount()
@Test
public void refusesANewerFormat()                 // schema_version 2: NEWER, even with another user_id
@Test
public void skipsBrokenRecords()                  // a record without a peer or with a negative id: the rest is read
@Test
public void theLaterChangeWins() {
    // here: 5 restored at 2000. The file: 5 removed at 1000, 6 removed at 1000 -> 5 stays restored, 6 is removed, 1 record changed
}
@Test
public void mergingTwiceChangesNothing()
@Test
public void restoredRecordsTravelToo()            // the file has removed: false records, so another phone restores as well
@Test
public void countsWhatThisPhoneKnows()            // a removed id that isn't in the cache doesn't count; a range counts every message in it once
@Test
public void leavesOutHiddenChats()
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** A future sync through Orbit will send the same JSON, so nothing about files goes into `AetherRemovedFile`. Counting runs in the background.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Export and merge the list of removed messages`

---

### Task 4: The Removed messages screen

**Files:**
- Create: `aether/ui/AetherRemovedActivity.java`
- Modify: `aether/ui/AetherDeletedActivity.java` (stage 5: the row and its number), `aether/AetherChats.java`, `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`, `CHANGELOG.md`

**Interfaces:**
- Consumes: Task 3, `ServiceRowCell.Factory.asButton`.
- Produces: `AetherChats.onRemovedChanged(int account, Collection<Long> peers)`: a chat that is open under the settings shows restored messages at once and drops the ones that an imported list removes. The screen works through `AetherRemovedList`

- [x] **Step 1: The screen** by the boards `Removed` and `RemovedEmpty`. The card with the number, Restore all, chats with avatar, name, number and Restore, Export and Import, the note. A chat whose person isn't known has the usual "Deleted Account". The list updates in place after Restore; the last one turns the screen into the empty one.
- [x] **Step 2: Restore all asks first,** because it can't be undone in one tap: "Restore all removed messages?" / «Вернуть все убранные сообщения?», "They return to their places in chats." / «Они вернутся на свои места в чатах.». Restore of one chat doesn't ask. Hidden chats are restored too, without a word about them.
- [x] **Step 3: Export** writes `mauve-removed-messages-<date>.json` into the cache directory and opens the share sheet (`ShareUtil.shareFile`). It is offered only when there is a record, shown or not.
- [x] **Step 4: Import** opens the system's file picker, reads at most 5 MB in the background, merges, and says what happened:

| Result | English | Russian |
|---|---|---|
| Merged | {N} changes added | Добавлено изменений: {N} |
| Nothing new | Everything in this file is already here | Всё из этого файла уже есть |
| `NOT_A_LIST` | This isn't a list of removed messages | Это не список убранных сообщений |
| `ANOTHER_ACCOUNT` | This file is from another Telegram account | Этот файл от другого аккаунта Telegram |
| `NEWER` | This file needs a newer mauve | Для этого файла нужен mauve новее |

- [x] **Step 5: Number on the row** "Removed messages" of the Deleted messages screen: the same total, nothing for zero.
- [x] **Step 6: Device check** against both boards: remove in two chats, restore one, then all; the chat below shows them at once; export, clear the app's `mauve-removed-messages` database, import; a file of another account; a hidden private chat with its folder closed and open; logging out empties the list.
  - Logging out wasn't done on the device, only in `AetherRemovedTest`. The export opens the app's own chat picker, and that closes the chat under the settings, as any sharing does.
- [x] **Step 7: Changelog,** in the Aether entry: removed messages can be restored, exported and imported. **Commit** `Add the Removed messages screen`

---

### Task 5: The whole stage

- [x] **Step 1: Run** `--tests 'app.exteraless.aether.*'`. Expected: PASS.
- [x] **Step 2: Compare** all five boards with screenshots, light and dark, English and Russian, with a large font.
  - Not compared: `HistoryPlan`, and the cut and empty states of `HistoryStates`. They need another plan or another message, see Task 2.
- [x] **Step 3: Go through Review Focus** and write the result into the report.
  - The review found four things, all fixed: an emptied chat didn't return to the chat list with its restored messages; private chats could stay on the screen for a moment after their folder closed; an unreadable cache looked like nothing removed; an import could outlive a logout.
