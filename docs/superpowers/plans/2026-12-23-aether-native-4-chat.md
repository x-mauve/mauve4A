# Aether Native 4: Deleted Messages in Chats Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deleted messages from Aether stand in their places in private chats, stay in place when deleted while the chat is open, and can be removed from mauve.

**Architecture:** Three layers. Pure logic without Android: `AetherRanges` (which parts of a chat are still to be asked), `AetherMessageMapper` (server message to Telegram message), `AetherRemoved` (what the person removed). Storage behind interfaces with Room implementations, so the logic is tested with in-memory fakes. `AetherChats` is the only class the Telegram code talks to.

**Tech Stack:** Java 17, Room 2.8.4, Telegram chat screen and dialogs, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Deleted messages in a chat, A message deleted in the open chat, Own deletions and removing.

**Look:** the "Mauve · Aether" canvas, boards `ChatDeleted`, `DeleteDialog` and `Dialogs`; and `docs/superpowers/tmp/2026-12-23-aether-visual-design.md`. The chat on them is a placeholder: take the checkbox, the line under it and the dialogs. **If the canvas isn't attached to the session, stop and ask for it.**

**Before:** stages 1, 2a, 2b and 3. **Next:** `2026-12-23-aether-native-5-sync.md`

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in `strings_oe_aether.xml` (created in stage 2).
- **Content of a message reaches the disk only from the server's answer.** A message held in the open chat is never written to the cache.
- **Aether is used only in private chats with people and bots.** Never in Saved Messages, secret chats, the Telegram service chat, the replies chat and the verification codes chat.
- Texts of messages, chat ids and message ids never go to `FileLog`.
- Texts come word for word from the visual design.
- Classes of `aether/` that `aether/ui/` needs become public with public members; the rest stays package-private.
- Both databases export their schemas to `TMessagesProj/schemas` from version 1.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `tg/` is `java/org/telegram/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/aether/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks. `TLRPC` objects can be created in unit tests; `MessageObject` and anything that needs a context can't.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`. Native must be on in production and the account connected.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

**Until stage 5 there is no feed.** A message deleted after its range was asked shows up only in the open chat, as a held one, and is missing after reopening. Clear the app's `mauve-aether` database between checks. This is expected here; don't work around it.

**Consumed from stage 2** (package `app.exteraless.aether`). If the names differ there, use those of the code:

```java
public final class AetherAccounts {
    static AetherAccounts get();
    boolean isActive(long userId);                       // the state is "Connected"
    AetherHttp.Signer signer(long userId);               // null without a key
    // After every request, with the deviceId of its signer; error is null when it worked. Moves the state when the server says so
    void report(long userId, String deviceId, AetherError error);
    void onLogout(int account);                          // stage 4 adds its own data to it
}
```

## Review Focus

- The person scrolls up fast through a long chat: no gap between portions, no double request, no message twice. (Tasks 1, 4, 5)
- The server's answer arrives after the person left the chat or switched the account: saved, not shown elsewhere. (Task 5)
- A message was deleted, removed from mauve, and the same range is loaded again: it stays away. (Tasks 3, 4)
- A deleted message has formatting, emoji and an attachment at once: the attachment line shifts the formatting correctly. (Task 2)
- The person closes the delete dialog without deleting, with the checkbox ticked: nothing is removed. (Task 7)

---

### Task 1: Ranges

**Files:**
- Create: `aether/AetherRanges.java`
- Test: `test/AetherRangesTest.java`

**Interfaces:**
- Produces, all static, over inclusive message id ranges:

```java
final class AetherRanges {
    static final int OPEN = Integer.MAX_VALUE;          // no upper end
    static final class Range { final int min, max; Range(int min, int max); /* equals, hashCode, toString */ }

    /** The parts of [min, max] that aren't covered, from newest to oldest. */
    static List<Range> holes(List<Range> covered, int min, int max);
    /** covered with one more range, sorted and merged with its neighbors. */
    static List<Range> add(List<Range> covered, Range range);
    /**
     * What a loaded portion of history stands for. Zero ids mean "none".
     * The screen is what stood there before the portion, without the portion itself.
     * @return null when the portion says nothing about any range
     */
    static Range portion(int batchMin, int batchMax, int screenMin, int screenMax, boolean reachedStart, boolean reachedEnd);
}
```

- [x] **Step 1: Write the failing tests**

```java
@Test
public void asksOnlyForWhatIsMissing() {
    List<Range> covered = List.of(new Range(10, 20), new Range(40, 50));
    assertEquals(List.of(new Range(51, 60), new Range(21, 39), new Range(5, 9)), holes(covered, 5, 60));
    assertEquals(List.of(), holes(covered, 12, 18));
    assertEquals(List.of(new Range(1, 9)), holes(List.of(new Range(10, OPEN)), 1, OPEN));
}

@Test
public void mergesNeighbors() {
    assertEquals(List.of(new Range(1, 30)), add(List.of(new Range(1, 10), new Range(21, 30)), new Range(11, 20)));
    assertEquals(List.of(new Range(1, OPEN)), add(List.of(new Range(5, OPEN)), new Range(1, 4)));
    assertEquals(List.of(new Range(1, 2), new Range(4, 5)), add(List.of(new Range(1, 2)), new Range(4, 5)));
}

@Test
public void opensAtTheBottom() {
    // Messages deleted after the newest live one have greater ids
    assertEquals(new Range(100, OPEN), portion(100, 200, 0, 0, false, true));
}

@Test
public void joinsWhatIsAlreadyOnTheScreen() {
    assertEquals(new Range(50, 99), portion(50, 95, 100, 200, false, false));    // scrolled up
    assertEquals(new Range(201, 260), portion(205, 260, 100, 200, false, false)); // scrolled down
}

@Test
public void goesToTheVeryStart() {
    assertEquals(new Range(1, 99), portion(50, 95, 100, 200, true, false));
    assertEquals(new Range(1, 99), portion(0, 0, 100, 200, true, false));
}

@Test
public void anEmptyChatIsOneRange() {
    assertEquals(new Range(1, OPEN), portion(0, 0, 0, 0, true, true));
}

@Test
public void nothingIsKnownFromAnEmptyPortion() {
    assertNull(portion(0, 0, 0, 0, false, true));
    assertNull(portion(0, 0, 100, 200, false, false));
}
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Mind `OPEN + 1`.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Work out which deleted messages are still to be asked for`

---

### Task 2: From the server's message to Telegram's

**Files:**
- Create: `aether/AetherMessageMapper.java`
- Modify: `aether/AetherMessage.java` (`static JsonArray toJson(List<Entity> entities)`, the inverse of `parseEntities`)
- Test: `test/AetherMessageMapperTest.java`

**Interfaces:**
- Produces:

```java
final class AetherMessageMapper {
    /** @param label the localized name of an attachment type */
    static TLRPC.TL_message map(AetherMessage message, Function<String, String> label);
    static ArrayList<TLRPC.MessageEntity> entities(List<AetherMessage.Entity> entities, int shift);
    static String label(String mediaType);      // from strings
    static int labelResource(String mediaType); // the string of label, for tests
}
```

- [x] **Step 1: Write the failing tests**

```java
@Test
public void fillsTheBasics() {
    // peer 7, from 7, id 4521, not out, date, edit_date, text
    assertTrue(m.ayuDeleted);
    assertEquals(7, m.dialog_id);
    assertEquals(7, m.peer_id.user_id);
    assertEquals(7, m.from_id.user_id);
    assertFalse(m.unread);
    assertTrue(m.media instanceof TLRPC.TL_messageMediaEmpty);
}

@Test
public void mapsEveryEntityOfTheContract()   // all 19 types to their classes, see the table
@Test
public void skipsAnUnknownEntityAndKeepsTheText()
@Test
public void putsTheAttachmentBeforeTheText() {
    // "photo" labeled "Photo", text "look 👀 here" with "here" bold at offset 8, length 4
    assertEquals("Photo\nlook 👀 here", m.message);
    assertTrue(m.entities.get(0) instanceof TLRPC.TL_messageEntityItalic);
    assertEquals(0, m.entities.get(0).offset);
    assertEquals(5, m.entities.get(0).length);
    assertEquals(14, m.entities.get(1).offset);
}

@Test
public void anAttachmentAloneIsTheWholeText()   // "Photo", one italic entity, no line break
@Test
public void linksAReply()                       // reply_to.reply_to_msg_id and flag 8; no header for 0
@Test
public void readsAForwardFromAUserAChannelAGroupAndAHiddenOne() {
    // 5 -> user 5; -1001234567890 -> channel 1234567890; -42 -> chat 42; 0 with a name -> from_name
}
@Test
public void ignoresTheAlbum()                   // grouped_id "123": m.grouped_id == 0
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Flags: 2 out, 4 forward, 8 reply, 128 entities, 256 from, 32768 edited.

| Contract | `TLRPC` |
|---|---|
| `mention`, `hashtag`, `cashtag`, `bot_command`, `url`, `email`, `phone_number` | `TL_messageEntityMention`, `Hashtag`, `Cashtag`, `BotCommand`, `Url`, `Email`, `Phone` |
| `bold`, `italic`, `underline`, `strikethrough`, `spoiler`, `code` | `Bold`, `Italic`, `Underline`, `Strike`, `Spoiler`, `Code` |
| `blockquote`, `expandable_blockquote` | `Blockquote`, the second with `collapsed = true` |
| `pre`, `text_link`, `text_mention`, `custom_emoji` | `Pre` (`language`), `TextUrl` (`url`), `MentionName` (`user_id`), `CustomEmoji` (`document_id`) |

Labels: `AttachPhoto`, `AttachVideo`, `AttachMusic` (audio), `AttachGif` (animation), `AttachDocument`, `AttachAudio` (voice), `AttachRound` (video_note), `AttachSticker`; for `other` and unknown types a new string "Attachment" / «Вложение».
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Turn messages from Aether into Telegram messages`

---

### Task 3: Removed messages

**Files:**
- Create: `aether/AetherRemoved.java`, `aether/RemovedDatabase.java` (Room, name `mauve-removed-messages`, version 1, with its two entities, DAO and the `Store` over it)
- Test: `test/AetherRemovedTest.java`, `test/FakeRemovedStore.java`

**Interfaces:**
- Produces:

```java
final class AetherRemoved {
    /** Equal keys: userId, peer, id. */
    static final class Message { final long peer; final int id; final boolean removed; final long changedAt; }
    /** Dates, both ends included. Equal keys: userId, peer, from, to. */
    static final class Range { final long peer; final int from, to; final boolean removed; final long changedAt; }

    interface Store {
        List<Message> messages(long userId);
        List<Range> ranges(long userId);
        void put(long userId, List<Message> messages, List<Range> ranges);   // one transaction, replaces by key
        void deleteAccount(long userId);
    }

    AetherRemoved(Store store, LongSupplier clockSeconds);
    AetherRemoved(Store store, LongSupplier clockSeconds, Executor writer);  // for tests: one by one, in order
    static AetherRemoved get();
    void remove(long userId, long peer, Collection<Integer> ids);
    void removeDates(long userId, long peer, int from, int to);
    boolean isRemoved(long userId, long peer, int messageId, int date);      // fast, UI thread
    void restore(long userId, long peer);
    void restoreAll(long userId);
    void onLogout(long userId);
}
```

  - Restoring rewrites records with `removed = false` and a new `changedAt`, it never erases them. Stage 6 adds the screen, export and import on top.

- [x] **Step 1: Write the failing tests**

```java
@Test
public void removesOneMessage()                     // others of the chat and the same id in another chat stay
@Test
public void removesByDates() {
    removed.removeDates(ME, PEER, 0, 1000);
    assertTrue(removed.isRemoved(ME, PEER, 5, 1000));
    assertFalse(removed.isRemoved(ME, PEER, 6, 1001));
}
@Test
public void restoresOneChat()                       // messages and ranges of that chat only
@Test
public void restoringKeepsTheRecords() {
    removed.remove(ME, PEER, List.of(5));
    clock.now = 2000;
    removed.restore(ME, PEER);
    Message record = store.messages(ME).get(0);
    assertFalse(record.removed);
    assertEquals(2000, record.changedAt);
}
@Test
public void canBeRemovedAgain()                     // after restoring: removed, a newer changedAt, still one record
@Test
public void accountsDoNotMix()
@Test
public void survivesARestart()                      // a new AetherRemoved over the same store
@Test
public void loggingOutForgetsTheAccount()
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** The records of an account are kept in memory after the first use; writes go to the store in the background in order.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Remember messages removed from mauve`

---

### Task 4: Cache and the chat's range

**Files:**
- Create: `aether/AetherCache.java` (interface), `aether/AetherDatabase.java` (Room, name `mauve-aether`, version 1, entities and DAO), `aether/RoomAetherCache.java`, `aether/AetherChatWindow.java`
- Test: `test/AetherChatWindowTest.java`, `test/FakeCache.java`

**Interfaces:**
- Consumes: `AetherRanges`, `AetherRemoved`, `AetherApi.Window`.
- Produces:

```java
interface AetherCache {
    List<AetherMessage> messages(long userId, long peer, int minId, int maxId);        // ascending
    List<AetherMessage> latest(long userId, long peer, int limit);                     // the newest ones, ascending
    List<AetherMessage> older(long userId, long peer, int beforeId, int limit);        // newest first
    AetherMessage message(long userId, long peer, int messageId);                      // null for none
    int epoch(long userId);
    List<AetherRanges.Range> covered(long userId, long peer);                          // of the current epoch
    /** Messages and the covered range in one transaction, under the epoch the request started in. */
    void saveWindow(long userId, long peer, AetherRanges.Range answered, List<AetherMessage> messages, int epoch);
    void deleteAccount(long userId);
}

final class RoomAetherCache implements AetherCache {
    static AetherCache get();                                                          // one for the whole app
}

final class AetherChatWindow {
    interface Source { AetherApi.Result<AetherApi.Window> ask(long peer, int minId, int maxId); }
    interface Sink { void show(long peer, List<AetherMessage> messages); }

    AetherChatWindow(AetherCache cache, AetherRemoved removed);
    /**
     * Blocking. Shows what is cached, then asks for the rest and shows that.
     * @param source null to show the cache only
     * @return what stopped it; null when nothing did, also after ten cut answers in a row: the rest stays not covered
     */
    AetherError load(long userId, long peer, AetherRanges.Range range, boolean emptyChat, Source source, Sink sink);
}
```

  - Tables: `deleted_message` (key `userId, peer, messageId`; the fields of `AetherMessage`, entities as JSON text), `covered_range` (key `userId, peer, minId`; `maxId`, `epoch`), `sync_state` (key `userId`; `deviceId`, `cursor`, `epoch`, `lastSuccessAt`, `firstPassDone`). The last one is used from stage 5 and is created now to avoid a migration.

- [x] **Step 1: Write the failing tests.** `source` records its calls and answers from a queue.

```java
@Test
public void showsTheCacheBeforeAsking() {
    cache.saveWindow(ME, PEER, new Range(10, 20), List.of(message(15)), 0);
    source.answer(window(List.of(message(25)), 30, false));
    window.load(ME, PEER, new Range(10, 30), false, source, sink);
    assertEquals(List.of(List.of(15), List.of(25)), sink.shownIds);
    assertEquals(List.of("21-30"), source.asked);
}

@Test
public void doesNotAskTwice()                 // the second load of the same range: no request, the cache is shown

@Test
public void anEmptyAnswerCountsAsAsked()

@Test
public void continuesACutAnswer() {
    source.answer(window(ids(1, 200), 200, true)).answer(window(ids(201, 250), 500, false));
    window.load(ME, PEER, new Range(1, 500), false, source, sink);
    assertEquals(List.of("1-500", "201-500"), source.asked);
    assertEquals(List.of(new Range(1, 500)), cache.covered(ME, PEER));
}

@Test
public void stopsAfterTenAnswersInARow()      // always truncated: 10 requests, the covered part is what was answered

@Test
public void keepsWhatItGotWhenTheConnectionBreaks()  // second answer NETWORK: the first is covered, load returns the error

@Test
public void withoutASourceOnlyTheCacheIsShown()     // null source: shown, nothing covered, no error

@Test
public void skipsRemovedMessages()            // from the cache and from the answer; they are still saved

@Test
public void showsTheLatestInAnEmptyChat() {
    // 300 cached messages, emptyChat: the newest 200 are shown, once, after everything was asked
}

@Test
public void aNewEpochAsksAgain()              // covered under epoch 0, the cache is at epoch 1: asked once more
@Test
public void anAnswerFromAnOldEpochCoversNothing()   // the epoch changes inside ask(): messages saved, the range isn't covered
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** `RoomAetherCache` allows main thread queries, like `AyuData`: reply quotes read one message on the UI thread. Coverage is rewritten as the merged list of `AetherRanges.add`.
- [x] **Step 4: Run them.** Expected: PASS. Check that `TMessagesProj/schemas/app.exteraless.aether.AetherDatabase/1.json` and the one of `RemovedDatabase` are generated and add them to the commit.
- [x] **Step 5: Commit** `Cache deleted messages from Aether`

---

### Task 5: In the chat

**Files:**
- Create: `aether/AetherChats.java`
- Modify: `tg/ui/ChatActivity.java`, `tg/messenger/NotificationCenter.java` (`aetherMessagesDidLoad`, next to `orbitStateDidChange`), `tg/messenger/MessagesStorage.java`, `aether/AetherAccounts.java` (logout), `CHANGELOG.md`
- Test: `test/AetherChatsTest.java`

**Interfaces:**
- Produces, the only entry for Telegram's code:

```java
public final class AetherChats {
    public static boolean isSupported(long dialogId, long selfId);                 // pure
    public static boolean isLive(int account, long dialogId);                      // supported and connected
    /** Call on the UI thread after a portion of history is on the screen. */
    public static void onHistoryLoaded(int account, long dialogId, int batchMin, int batchMax,
            int screenMin, int screenMax, boolean reachedStart, boolean reachedEnd, boolean emptyChat);
    public static boolean keepsInPlace(int account, MessageObject message);
    public static void setOpen(int account, long dialogId, boolean open);
    /** Files of messages held on the screen must survive. dialogId is 0 when Telegram didn't say. */
    public static boolean keepsFiles(int account, long dialogId);
    public static boolean isKnownDeleted(int account, long dialogId, int messageId);
}
```

  - `NotificationCenter.aetherMessagesDidLoad`, per account: `long dialogId, ArrayList<MessageObject> messages`, newest first

**From Tasks 1–4, mind here:**

- `screenMin` and `screenMax` are the ids before the portion was added. With the portion counted in, a hole between it and the old messages is never asked for.
- `isRemoved` is checked when `Sink.show` is called. Check it once more on the UI thread: the person may have removed the message on the way there.
- `AetherCache.saveWindow` can't tell that the account has logged out. A `Source` whose account is gone returns a failure even if an answer came, and `deleteAccount` runs after the running requests of the account.
- `Sink.show` gets the messages in ascending order, at most 200 at a time and as many times as needed. `aetherMessagesDidLoad` posts them newest first.
- An empty portion with both ends reached gives the whole chat, because its direction is unknown. Nothing covered is asked again, but the cached messages come again: drop the ids the chat has before building `MessageObject`s.
- A message without a text and an attachment is mapped to an empty one. The old hook skipped such messages.
- In a chat with live messages, more than 2,000 deletions in one portion fill it from the oldest, 2,000 per opening. In an emptied chat the latest 200 are found at once.

- [x] **Step 1: Write the failing test for `isSupported`:** a person and a bot yes; a group, a channel, a secret chat, oneself, 777000, 42777, the replies chat (`UserObject.isReplyUser`) and `UserObject.VERIFY` no. Run it: compilation fails.
- [x] **Step 2: Implement `AetherChats`.** Requests of one chat run one after another, different chats don't wait for each other. After `AetherChatWindow.show`, build `MessageObject`s as `AyuHistoryHook.doHookAsync` did (`git show bf086a959:TMessagesProj/src/main/java/com/radolyn/ayugram/proprietary/AyuHistoryHook.java`): load missing users and chats from storage, `setIsRead`, `setContentIsRead`, link replies among the loaded ones and, new here, to cached deleted messages, then post. What `load` returns goes to `AetherAccounts.report`, null when it worked. When the account isn't connected, the source is null.
- [x] **Step 3: Call it from `ChatActivity.didReceivedNotification_messagesDidLoad`.** Take the smallest and greatest positive ids of `messArr` where the old hook stood (before "for (int a = 0; a < messArr.size(); a++) … replyMessageObject"), and call `onHistoryLoaded` after `endReached` and `forwardEndReached` are final (after the `load_type == 1` branch, ~24500). Only for `chatMode == 0`, not in a thread, with `loadIndex == 0`. Screen ids are those of live messages, without `isAyuDeleted()` ones.
- [x] **Step 4: Show them.** The handler of `aetherMessagesDidLoad` drops ids the chat already has and ids outside the loaded part of the history (they come with their own portion), then calls `processNewMessages(messages, false)` and links replies like the code left in `replyMessagesDidLoad`; move that code into one method for both. The branch for deleted messages in `didReceiveNewMessages` (~25140) has no caller anymore: remove it.
- [x] **Step 5: Hold deleted messages.** In `processDeletedMessages`, after the pinned message block and before the message is taken out: if `keepsInPlace`, set `messageOwner.ayuDeleted = true`, update its row, and go on to the next id. `keepsInPlace` is true for a live chat, a positive id, a sent message with content (`action == null`), without a self-destruct timer (`ttl <= 0`, not `isVoiceOnce`, not `isRoundOnce`), not removed. If a held message was selected, leave the selection mode; if it was being edited, close the edit panel.
- [x] **Step 6: Keep its files.** `markMessagesAsDeleted` (`MessagesStorage` ~16722): `deleteFiles = deleteFilesOrig && !AetherChats.keepsFiles(...)`. `ChatActivity` calls `setOpen` when it is shown and closed.
- [x] **Step 7: The bulletin "Message not found"** (~24449) isn't shown when `isKnownDeleted`.
- [x] **Step 8: Logging out** deletes the account's cache and removed messages, in `AetherAccounts.onLogout`.
- [x] **Step 9: Device check** with a second account and messages deleted before the chat was opened. Expected:
  - they stand between the right messages, with the mark, after opening and while scrolling up; no jumps of the list;
  - the second opening shows them without a request (watch the log for the route name) and in airplane mode;
  - with the chat open, a message deleted by the other side stays and gets the mark; its photo still opens; after reopening it is gone (no feed yet);
  - a photo with a caption shows "Photo" in italics and the caption with its formatting;
  - Saved Messages, a group and a secret chat make no requests;
  - after Disconnect the cached messages are still there.
- [x] **Step 10: Commit** `Show deleted messages from Aether in private chats`

---

### Task 6: Replies and emptied chats

**Files:**
- Create: `aether/AetherEmptiedDialogs.java`
- Modify: `java/app/exteraless/chats/DeletedReplyQuote.java`, `tg/messenger/MessagesController.java`

**Interfaces:**
- Produces:

```java
public final class AetherEmptiedDialogs {
    /** @return true when the chat stays in the list */
    public static boolean onEmptied(int account, long dialogId);
    public static void forget(int account, long dialogId);
    public static void restore(int account);
    static void refresh(int account, Collection<Long> peers);   // stage 5: the feed brought messages
}
```

- [x] **Step 1: `DeletedReplyQuote`.** `rewrite` also accepts a source that `AetherChats.isKnownDeleted` confirms: it may have been deleted while the reply was being written. `findOriginal` gets its search back over `AetherCache.message` and `older(…, 300)`: the same author when it is known, and a text that contains the quote. Compare with the mapped text, so an attachment line matches too.
- [x] **Step 2: Emptied chats.** Bring `AyuDeletedDialogs` back from `git show bf086a959:TMessagesProj/src/main/java/com/radolyn/ayugram/messages/AyuDeletedDialogs.java` as `AetherEmptiedDialogs` with these changes: enabled for `AetherChats.isLive`; the last message is the newest cached one that isn't removed; without one the chat stays with its last date and no preview until `refresh`; the table `DeletedDialog` is still the one in `AyuDatabase`. Hooks in `MessagesController`: at the start of `deleteDialog` `if (onlyHistory == 3 && first == 1 && AetherEmptiedDialogs.onEmptied(currentAccount, did)) return;` and `forget` for `onlyHistory` 0 and 1, `restore` where it was (~12378), `addRestoredDialog` as it was.
- [ ] **Step 3: Device check.** Expected: replying to a deleted message sends its quote, tapping the quote scrolls to it; a chat the other side cleared stays in the list, also after a restart; a chat deleted by the person leaves the list.
- [x] **Step 4: Commit** `Keep reply quotes and emptied chats working with Aether`

---

### Task 7: Removing from Mauve

**Files:**
- Create: `aether/ui/RemoveFromMauveCheck.java`
- Modify: `tg/ui/Components/AlertsCreator.java`, `tg/ui/DialogsActivity.java` (~10034), `tg/ui/CalendarActivity.java` (441, 1075), `tg/ui/ChatActivity.java`, `strings_oe_aether.xml` in both languages, `CHANGELOG.md`

**Interfaces:**
- Consumes: `AetherRemoved`, `AetherChats.isLive`, `AetherChats.isSupported`.
- Produces:

```java
public final class RemoveFromMauveCheck {
    /** Null when none of the chats is live: there is nothing to offer. */
    public static RemoveFromMauveCheck forChats(int account, long... dialogIds);
    public RemoveFromMauveCheck dates(int from, int to);          // the whole chat up to now by default
    public CheckBoxCell createCell(Context context, Theme.ResourcesProvider resourcesProvider);
    /** The line under the checkbox, for deleting messages only. */
    public TextView createNote(Context context, Theme.ResourcesProvider resourcesProvider);
    public boolean isChecked();
    /** Removes when checked, then runs next. */
    public MessagesStorage.BooleanCallback wrap(MessagesStorage.BooleanCallback next);
}
```

- [x] **Step 1: Strings** of the section "Dialogs, DeleteDialog" of the visual design: `OEAetherAlsoRemove`, `OEAetherAlsoRemoveNote`, `OEAetherRemoveTitle`, `OEAetherRemoveText` with a plural form for several, `OEAetherRemove`.
- [x] **Step 2: Deleting messages** (`createDeleteMessagesAlert`). The cell stands where "Keep locally" was, under "Also delete for …", unchecked on every opening, with the note below it. On Delete with it checked: `AetherRemoved.remove` for the selected ids before `deleteMessages`, so `keepsInPlace` already says no and the messages leave the screen.
- [x] **Step 3: Already deleted messages.** If everything selected `isAyuDeleted()`, the dialog is `OEAetherRemoveTitle` and `OEAetherRemoveText` with Remove and Cancel, without checkboxes; it works in `isSupported` chats even when Aether isn't connected. Remove records the ids and takes them off the screen by posting `NotificationCenter.messagesDeleted` for this chat; Telegram isn't asked. In a mixed selection the deleted ones are always removed and the rest follow the checkbox.
- [x] **Step 4: Clearing and deleting chats.** `createClearOrDeleteDialogAlert` and `createClearDaysDialogAlert` for a user, `createClearOrDeleteDialogsAlert` for the selected chats. The cell stands under "Also delete for …", as on the board, without the note; the measured height counts both. Wrap `onProcessRunnable` once at the first opening: the second confirmation of the same dialog must keep the choice and shows no cell. The calendar passes `dates(dateSelectedStart, dateSelectedEnd + 86400)`, every other caller the whole chat. For several chats, only the live ones are recorded.
- [x] **Step 5: Device check.** Expected: delete without the tick: the message stays with the mark; a second Delete explains and removes it; with the tick it goes at once; clearing a chat with the tick leaves it empty after reopening; Cancel with the tick changes nothing; a group's dialog has no such line; the dialogs match the boards `DeleteDialog` and `Dialogs` and fit on a small screen with a large font in both languages.
- [x] **Step 6: Changelog,** Added: "**Aether:** messages deleted in private chats stay in their places, whoever deleted them. Tick "Also remove from mauve" while deleting, or delete such a message once more, to take it off this device." Fold it into the entry of stage 2 if that one already describes deleted messages.
- [x] **Step 7: Commit** `Let people remove deleted messages from mauve`

---

### Task 8: The whole stage

- [x] **Step 1: Run** `--tests 'app.exteraless.aether.*'` and `python3 -m pytest tests/ -q`. Expected: PASS, and the same pytest result as after stage 3.
- [x] **Step 2: Release build:** `./gradlew :TMessagesProj:minifyReleaseWithR8 -x :TMessagesProj:uploadCrashlyticsMappingFileRelease`. Expected: SUCCESSFUL; Room finds both databases by their generated names, so look for `AetherDatabase_Impl` and `RemovedDatabase_Impl` in `mapping.txt`.
- [x] **Step 3: Go through Review Focus** on the device and write the result into the report.

---

## Device check of 2026-12-24

Tasks 5–8 ran on Waydroid against production, with two accounts of the owner. The final review found four important problems, all fixed in commits of their own.

- **Not seen on the device:** a chat really cleared by the other side, its restart, and a chat deleted by the person (Task 6, Step 3), because the owner's test chat must not be cleared. A simulation in memory passed. An emptied chat that leaves the list after a second Delete on its last message. The server's answer that comes after the chat is closed: it always came earlier, unit tests cover it.
- **Fast scrolling** was checked in a chat of about 85 messages: two requests, one covered range, no gap.
- **R8:** the build didn't rewrite `mapping.txt`, so both `_Impl` names were checked in `seeds.txt` and in the dex.

Small things the review found and nobody fixed:

- Cached messages wait in the chat's queue behind a slow request.
- `AetherLeftovers` pages through everything removed, on the UI thread when a chat is emptied.
- The chat with the Aether bot may stay in the list after connecting, if the state turns Connected before the chat is dropped.
- An old deleted message can replace the draft bubble of a bot that streams its answer.
- Buttons, polls and reactions of a held message still send requests.
- A short quote finds the newest message that contains it, not the one that equals it.
- In a bot chat with topics the dialog promises that the message stays, and it doesn't.
- Logging out creates the database of removed messages for people who never used Aether.
