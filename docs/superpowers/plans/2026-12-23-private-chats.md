# Private Chats Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A secret phrase typed into the chat search opens a private folder, and its chats show up nowhere else.

**Architecture:** Plain Java classes hold the folders, the phrase check and the closing rules. `PrivateChats`, one per account, connects them to the app and answers "is this chat hidden". `MessagesController` drops hidden chats while it builds its lists; every other source of chats asks `PrivateChats` itself. The folder is the existing chat list screen with a folder id of its own, like the archive.

**Tech Stack:** Java 21, Android (minSdk 24), Gson, okio, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-private-chats-design.md`

## Sessions

One session per stage, in order, never in parallel: both change the same files and
the same `MAUVE_VERSION_CODE`. The owner's preference is to work without subagents
unless they ask for them.

**To start:**

1. Check out `feat/private-chats`, pull it, and push only there. A cloud session may
   open on another branch.
2. Read `AGENTS.md`, the spec and this plan, including the notes at the end.
3. Compare the ticked steps with `git log mauve-1.0..`. The code wins.
4. Run the unit tests before changing anything, so a broken setup doesn't look like
   a broken change.
5. Stage 2 only: the line "Stage 1 accepted" is in the notes. If it isn't, ask.

**After each task:** tick its steps, and if a name, signature or decision differs from
the plan, write it in the notes. Commit that as docs, without a version bump, and push:
a cloud container doesn't outlive its session.

**To build:** what `.github/workflows/pr.yml` installs. That is JDK 21, Python 3.11 for
Chaquopy, all submodules, and the SDK packages `platforms;android-37.0`,
`build-tools;36.0.0` and `ndk;27.2.12479018`. `local.properties` needs `sdk.dir` and is
never committed.

**Device checks** need an x86_64 build on the owner's Waydroid
(`NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`). Without access to it,
list what wasn't checked instead of calling the stage done.

## Global Constraints

- Branch `feat/private-chats`, from `mauve-1.0`. Not merged or released before stage 2 is done.
- Atomic commits, short imperative American English messages. Each commit that changes the APK bumps `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one. Never touch `MAUVE_VERSION_NAME`.
- Comments are short American English and explain why.
- New code lives in `app.exteraless.privatechats`; screens in `app.exteraless.settings`. Edits in Telegram's files stay as small as possible, for the sake of upstream merges.
- `minSdk` is 24: no `java.util.Base64` and no `PBKDF2WithHmacSHA256` (both need 26). Use okio's `ByteString` and `javax.crypto.Mac`.
- Strings go to `strings_oe_privacy.xml` in `values`, `values-ar`, `values-es`, `values-pl-rPL`, `values-ru-rRU` and `values-zh-rCN`, in the commit that first uses them. English and Russian texts are fixed below.
- Phrase: at least 8 characters, any script, case and outer spaces ignored. Idle timeout: 5 minutes.
- The phrase never reaches logs, preferences, crash reports or the network.
- With no hidden chats every check must cost next to nothing: return the original list, don't copy it.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests 'app.exteraless.privatechats.*'`. Never with `NATIVE_TARGET=SKIP`: it turns tests off and still reports success.
- Build check: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:assembleDebug`. Expected: `BUILD SUCCESSFUL`.

## Review Focus

1. A long video or voice message from the folder, watched without touching the screen: the folder stays open until it ends. Pinned in Task 2.
2. The keyboard capitalizes the phrase or adds a space after it: the folder still opens. Pinned in Task 1.
3. A push starts the app from scratch: the first message from a hidden chat shows no notification. Pinned in Task 2 (ids are ready right after construction) and Task 7.
4. The stored data is damaged, or comes from a newer version: nothing is overwritten and known chats stay hidden. Pinned in Tasks 1 and 2.
5. Editing a chat folder that includes a hidden chat: saving must not drop the chat from it. Pinned in Task 9.

## Files

| File in `app/exteraless/privatechats/` | Responsibility |
| --- | --- |
| `PhraseKey` | Normalizes a phrase, derives its key and check value |
| `PrivateFolder` | One folder, immutable, to and from JSON |
| `PrivateFolderStore` | All folders of an account; the only place that changes them |
| `PrivateFolderSession` | Which folder is open and when it must close |
| `PrivateChats` | The rest of the app talks to this, one per account |
| `PrivateScreen` | Marks fragments that close together with the folder |

Screens: `OpenExteraPrivacyActivity`, `OpenExteraPrivateChatsActivity`, `PrivateFolderActivity`.

---

# Stage 1. The folder works

### Task 1: Phrase and folder

**Files:** Create `PhraseKey.java`, `PrivateFolder.java`; test `PhraseKeyTest.java`, `PrivateFolderTest.java` in `TMessagesProj/src/test/java/app/exteraless/privatechats/`.

**Interfaces — produces:**

```java
final class PhraseKey {
    static final int MIN_LENGTH = 8;                 // code points, after normalize
    static String normalize(String text);            // trim, lower case (Locale.ROOT), NFC
    static boolean isLongEnough(String text);
    static byte[] derive(String phrase, byte[] salt, int iterations); // PBKDF2-HMAC-SHA256, 32 bytes
    static byte[] check(byte[] key);                 // HMAC-SHA256(key, "mauve.private-chats.check.v1")
}

public final class PrivateFolder {
    static final int ITERATIONS = 10_000;            // runs while the user types; about 30 ms on a phone
    public final String id;                          // random UUID
    public final Set<Long> peers;                    // user ids and negative chat ids, unmodifiable
    static PrivateFolder create(String phrase);      // 16 random bytes of salt
    boolean matches(String phrase);                  // MessageDigest.isEqual; false for an unknown kdf
    PrivateFolder withPhrase(String phrase);         // same id and peers, new salt
    PrivateFolder withPeers(Collection<Long> peers);
    JsonObject toJson();
    static PrivateFolder fromJson(JsonObject json);  // null without an id
}
```

Folder format, fields fixed because sync will reuse them:

```json
{"id": "…", "kdf": {"name": "pbkdf2-sha256", "iterations": 10000, "salt": "<base64>"}, "check": "<base64>", "peers": [123, -456]}
```

- [x] **Step 1: Write the failing tests**

```java
// PhraseKeyTest
@Test public void derivesTheStandardVector() {
    assertEquals("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc",
            hex(PhraseKey.derive("passwd", "salt".getBytes(UTF_8), 1)));
}
@Test public void ignoresCaseAndOuterSpaces() {   // salt: bytes 0..15
    assertEquals("0ec389e4c526148d3122582a42f0132142aba53f3e23d7fe8ec87f8f42f61953",
            hex(PhraseKey.derive("  Секретная Фраза ", salt, 10_000)));
}
@Test public void composedAndDecomposedLettersAreTheSame() {
    assertEquals(PhraseKey.normalize("мой чай"), PhraseKey.normalize("мои\u0306 чаи\u0306"));
}
@Test public void countsCharactersAfterTrimming() {
    assertFalse(PhraseKey.isLongEnough("  1234567  "));
    assertTrue(PhraseKey.isLongEnough("12345678"));
}
// PrivateFolderTest
@Test public void matchesOnlyItsPhrase()                    // "correct horse": yes, "correct horses": no
@Test public void survivesJson()                            // same id, peers and match after toJson/fromJson
@Test public void neverStoresThePhrase()                    // toJson().toString() has no "correct horse"
@Test public void keepsUnknownFields()                      // {"color": 3} is still there after withPeers
@Test public void newPhraseReplacesTheOld()                 // same id and peers, old phrase no longer matches
@Test public void unknownKdfKeepsPeersButNeverMatches()     // kdf.name "argon2id"; toJson returns it untouched
```

- [x] **Step 2:** Run the unit tests. Expected: compilation fails, the classes don't exist.
- [x] **Step 3:** Implement both classes. One PBKDF2 block is enough for 32 bytes. Keep the source `JsonObject` in the folder and write known fields over a copy of it, so unknown ones survive.
- [x] **Step 4:** Run the unit tests. Expected: PASS.
- [x] **Step 5:** Commit `Add the private folder format`.

### Task 2: Store and session

**Files:** Create `PrivateFolderStore.java`, `PrivateFolderSession.java`; test `PrivateFolderStoreTest.java`, `PrivateFolderSessionTest.java`.

**Interfaces — consumes:** Task 1. **Produces:**

```java
public final class PrivateFolderStore {
    interface Storage { String read(); void write(String json); }   // null: nothing stored
    PrivateFolderStore(Storage storage, Runnable onChanged);        // reads right away; onChanged after every write
    boolean isEmpty();
    Set<Long> hiddenPeers();                 // immutable snapshot, any thread
    Set<Long> peers(String folderId);        // same
    String unlock(String phrase);            // folder id or null; slow, not for the UI thread
    String create(String phrase);            // folder id
    boolean changePhrase(String folderId, String phrase);  // false if another folder has it
    void delete(String folderId);
    void addPeers(String folderId, Collection<Long> peers);     // skips peers of other folders
    void removePeers(String folderId, Collection<Long> peers);
    void replacePeer(long from, long to);    // a group became a supergroup
    void clear();
}

final class PrivateFolderSession {
    static final long IDLE_TIMEOUT_MS = 5 * 60_000;
    PrivateFolderSession(LongSupplier clock);
    void open(String folderId);
    void close();
    String openFolderId();                   // null when closed
    void touch();
    long idleTimeLeft(boolean busy);         // 0: close now. busy restarts the countdown
}
```

Document: `{"schema_version": 1, "folders": [ … ]}`.

- [x] **Step 1: Write the failing tests**

```java
// PrivateFolderStoreTest, over an in-memory Storage
@Test public void hiddenPeersAreReadyAfterConstruction()    // a new store over the same storage has them
@Test public void eachPhraseOpensItsOwnFolder()
@Test public void aPeerStaysInOneFolder()                   // adding 5 to B when A has it changes nothing
@Test public void changePhraseRefusesAnothersPhrase()       // returns false, both old phrases still work
@Test public void deleteReturnsItsPeers()                   // hiddenPeers() loses only that folder's
@Test public void upgradedGroupStaysHidden()                // replacePeer(-10, -20): -20 in, -10 out
@Test public void everyChangeIsReportedOnce()               // and a no-op addPeers isn't reported
@Test public void unknownDocumentFieldsSurviveAChange()
@Test public void damagedDataIsKeptUntilTheUserChangesSomething() // "{oops": isEmpty(), storage untouched
// PrivateFolderSessionTest, with a hand-driven clock
@Test public void closesAfterFiveMinutesWithoutTouches()    // 299_999 ms: 1 left; 300_000 ms: 0
@Test public void touchRestartsTheCountdown()
@Test public void playbackHoldsTheCountdown()               // idleTimeLeft(true) at 10 min: full; then 5 more min: 0
@Test public void aClosedSessionHasNoFolder()
```

- [x] **Step 2:** Run the unit tests. Expected: compilation fails.
- [x] **Step 3:** Implement. Folders live in a volatile immutable list; writers are synchronized. `unlock` works on a snapshot without holding the lock.
- [x] **Step 4:** Run the unit tests. Expected: PASS.
- [x] **Step 5:** Commit `Add the private folder store and session`.

### Task 3: Leave the chat lists and counters

**Files:**
- Create: `PrivateChats.java`
- Modify in `org/telegram/messenger/`: `MessagesController.java` (`sortDialogs`, `getDialogs`, `getAllDialogs`, `isDialogsEndReached`, `isServerDialogsEndReached`, `loadDialogs`, `loadPinnedDialogs`, `reorderPinnedDialogs`, `putChat`, `putEncryptedChat`, `performLogout`), `MessagesStorage.java` (`calcUnreadCounters`, `updateFiltersReadCounter`)
- Modify: `com/radolyn/ayugram/messages/AyuDeletedDialogs.java:203`

**Interfaces — consumes:** Task 2. **Produces:**

```java
public final class PrivateChats {
    public static final int FOLDER_ID = -1;            // folder id of the open private folder
    public static PrivateChats getInstance(int account);
    public boolean isActive();                         // at least one chat is hidden
    public boolean hasFolders();
    public boolean isHidden(long dialogId);            // any thread, secret chats too
    public boolean isInOpenFolder(long dialogId);
    public boolean isOpen();
    public static boolean canHide(int account, long dialogId);
    public <T> ArrayList<T> visible(ArrayList<T> items, ToLongFunction<T> dialogId); // same list if nothing is hidden
    public void unlock(String phrase, Consumer<Boolean> done);  // background check, UI thread result
    public void create(String phrase, Runnable done);
    public void changePhrase(String phrase, Consumer<Boolean> done);  // of the open folder
    public void deleteFolder();                        // the open one
    public void addChats(Collection<Long> dialogIds);
    public void removeChats(Collection<Long> dialogIds);
    public void close();
    public void onLogout();
}
```

Preferences file `mauve_private_chats`: key `folders_<user id>` holds the document, `secret_chats_<user id>` maps secret chat ids to their user. It isn't listed in `EtgBackup`, `SettingsBackupHelper` or `CloudSettings`, and must not be.

- [x] **Step 1:** Implement `PrivateChats` without the UI parts. `canHide` refuses the user's own id, 777000, `UserObject.VERIFY`, folder rows and communities. A secret chat is hidden when its user is: record it when the user is hidden (`SELECT uid FROM enc_chats WHERE user = ?`) and in `putEncryptedChat`. Create the store on first access and synchronously, because a push may be the first caller.
- [x] **Step 2:** `sortDialogs`: skip hidden chats in the chat folder loop and at the top of the main loop, after the check for migrated groups. Those of the open folder go to `dialogsByFolder` under `FOLDER_ID`.
- [x] **Step 3:** `getAllDialogs()` returns `visible(allDialogs, …)`. This covers about 15 pickers and plugins at once. `AyuDeletedDialogs` is the only caller that writes to the result: give it `MessagesController.addRestoredDialog(TLRPC.Dialog)`.
- [x] **Step 4:** For `FOLDER_ID`, `getDialogs` returns an empty list while the folder is closed, both `…EndReached` methods return true, and loading and pin methods return at once: this id must never reach the server.
- [x] **Step 5:** On unlock, load the folder's missing chats with `MessagesStorage.loadDialogFromCache`, then `loadUnknownDialog`; a chat that still has no dialog gets `putStubDialog`, or it could never be taken out again.
- [x] **Step 6:** Skip hidden ids in the cursor loop of `calcUnreadCounters` and at the start of the loop in `updateFiltersReadCounter`. Add `MessagesStorage.recalcUnreadCounters()`: reset `pendingUnreadCount` of every folder to -1, call `calcUnreadCounters(false)`, publish as `resetAllUnreadCounters` does.
- [x] **Step 7:** Every store change re-sorts, recalculates the counters and posts `dialogsNeedReload`. `putChat` with `migrated_to` calls `replacePeer`. `performLogout` calls `onLogout()` before `clearConfig()`, while the user id is still known.
- [x] **Step 8:** Build check and unit tests. Commit as three: `Track hidden chats per account`, `Leave hidden chats out of chat lists`, `Leave hidden chats out of unread counters`.

### Task 4: Folder screen

**Files:** Modify `org/telegram/ui/DialogsActivity.java`, `org/telegram/ui/Adapters/DialogsAdapter.java`, `org/telegram/ui/UsersSelectActivity.java`; create `PrivateScreen.java` and the strings files.

**Interfaces — consumes:** Task 3. **Produces:** `interface PrivateScreen { boolean isPrivateScreen(); }`, implemented by `DialogsActivity` (true for `FOLDER_ID`) and `PrivateFolderActivity`; `UsersSelectActivity.TYPE_PRIVATE_FOLDER = 3`; `PrivateChats.screenCreated()` and `screenDestroyed()`: the folder closes when the last private screen is gone.

- [x] **Step 1:** `DialogsActivity` with `folderId == FOLDER_ID`: title `OEPrivateChatsFolder`, no search, no swipe actions, a plus button in the action bar. Go through each `folderId != 0` branch: the archive title, "unarchive" and "leave when empty" must not apply, and an empty folder stays open.
- [x] **Step 2:** Selection menu and long press preview: hide pin, archive and "add to folder"; show `OEPrivateChatsRemove` in place of `removeFromFolderItem`.
- [x] **Step 3:** The plus button opens `UsersSelectActivity(TYPE_PRIVATE_FOLDER)`: no chat type rows, no size limit, only chats that pass `canHide`, title `OEPrivateChatsAdd`.
- [x] **Step 4:** Empty state: `OEPrivateChatsEmpty` and `OEPrivateChatsEmptyText`.
- [x] **Step 5:** Build check. Commit `Add the private folder screen`.

### Task 5: Privacy and Private Chats settings

**Files:** Create the three screens; modify `OpenExteraSettingsActivity.java` (row after `appearanceRow`, icon `msg_secret`), `SettingsRegistry.java` (`buildIcons`), `SettingsHelper.java` (search list and a `privacy` link).

- [x] **Step 1:** `OpenExteraPrivacyActivity`, modeled on `OpenExteraPlayerActivity`: key `exteraless_privacy`, search guid 30000, prefix `OEPrivacy`, one row `OEPrivateChats`. No existing setting moves here.
- [x] **Step 2:** `OpenExteraPrivateChatsActivity`: one row `OEPrivateChatsOpenOrCreate` and the info text. It must not read `hasFolders()`: the screen looks the same in every state.
- [x] **Step 3:** The phrase dialog has a single line field with `IME_FLAG_NO_PERSONALIZED_LEARNING` and suggestions off. A known phrase opens `PrivateFolderActivity`. An unknown one asks to repeat it, then creates the folder and opens its screen.
- [x] **Step 4:** `PrivateFolderActivity`: `OEPrivateChatsOpen`, `OEPrivateChatsChangePhrase` (asks twice; on false shows `OEPrivateChatsPhraseTaken`), `OEPrivateChatsDelete` with a confirmation.
- [x] **Step 5:** Build check. Commit as two: `Add the Privacy settings screen`, `Add private chats settings`.

### Task 6: Opening by phrase and closing

**Files:** Modify `DialogsActivity.java` (search field `onTextChanged`), `LaunchActivity.java`, `ScreenReceiver.java`, `PrivateChats.java`.

- [x] **Step 1:** In the main chat list only, text that `isLongEnough` goes through `unlock` before `searchViewPager.onTextChanged`, and only if `hasFolders()`. On a match clear the field, close the search and present the folder. Otherwise pass the text on, but only if it is still the text in the field: a slow check must not bring back old results.
- [x] **Step 2:** `LaunchActivity`: `onUserInteraction` calls `touch()`. A delayed check and `onResume` call `idleTimeLeft`; busy means that something from the folder is playing or a call with one of its chats is on. `ACTION_SCREEN_OFF` closes at once.
- [x] **Step 3:** Closing removes every fragment from the first `PrivateScreen` up in all three layouts, and any `ChatActivity` or `ProfileActivity` of a hidden chat; closes `PhotoViewer` and the story viewer; stops playback if `isHidden` for the playing message. `getDialogs` checks the session itself, because `sortDialogs` does nothing while the app is paused.
- [x] **Step 4:** A `FlagSecureReason` on the main window, active while a folder is open.
- [x] **Step 5:** `onSaveInstanceState` saves nothing for a hidden chat, or a restart would open it.
- [x] **Step 6:** Build check. Commit as two: `Open a private folder from the chat search`, `Close the private folder when idle or locked`.
- [x] **Step 7: Stage check on a device.** Create two folders with one chat each. Verify: the chats leave All Chats, chat folders, the archive, their counters and the forward list; each phrase opens its own folder, capitalized too; a wrong phrase searches; Back, screen off and 5 idle minutes close it; a chat open at that moment closes too; a 6-minute video doesn't; after a restart the chats are still hidden; deleting a folder brings its chat back. **Stop here and let the owner try it.** Once they accept it, add "Stage 1 accepted" with the date to the notes.

---

# Stage 2. Nothing shows through

### Task 7: Notifications and calls

**Files:** Modify `NotificationsController.java` (`processNewMessages`, `processLoadedUnreadMessages`, `processDialogsUpdateRead`, `getTotalAllUnreadCount`), `MessagesController.java` (`TL_updatePhoneCall`), `PrivateChats.java`.

- [x] **Step 1:** `processNewMessages` drops messages and stories of hidden chats before anything else, including its conference call block. Count down `countDownLatch` when nothing is left. The other three skip hidden ids; the badge loops read `allDialogs` directly, so filter them there.
- [x] **Step 2:** Hiding a chat calls `removeNotificationsForDialog` and `updateBadge()`.
- [x] **Step 3:** `phoneCallRequested`: if `call.admin_id` is hidden and its folder is closed, `continue` before the busy check: nothing is sent, so the caller hears it ring.
- [x] **Step 4:** Build check. Commit as two: `Keep hidden chats out of notifications`, `Ignore calls from hidden chats`.
- [x] **Step 5:** Device: a message to a hidden chat with the app killed, in the background and open: no notification, no badge. A call with the folder closed: silence, the caller hears ringing. With it open: it rings.

### Task 8: Search, contacts and sharing

**Files:** Modify `MessagesStorage.localSearch`, `SearchAdapterHelper` (the four `filter` checks in `queryServerSearch`), `DialogsSearchAdapter` (messages, recent), `FilteredSearchView`, `SearchDownloadsContainer`, `ContactsController`, `MediaDataController` (hints, `buildShortcuts`), `BirthdayController`.

- [x] **Step 1:** Filter at the sources: at the end of `localSearch`, inside `queryServerSearch`, where message results are added, and in `loadRecentSearch`.
- [x] **Step 2:** `ContactsController.getVisibleContacts()` for the 15 files that show `contacts`; build `usersSectionsDict` and `usersMutualSectionsDict` from it. `contacts` and `contactsDict` stay complete, since other code relies on them.
- [x] **Step 3:** `MediaDataController.getVisibleHints()` for every file that shows `hints`, and for `buildShortcuts`. Hiding or returning a chat rebuilds shortcuts and contact sections.
- [x] **Step 4:** Build check. Commit as three: `Leave hidden chats out of search`, `Leave hidden chats out of contacts`, `Leave hidden chats out of frequent contacts and shortcuts`.
- [x] **Step 5:** Device: search a hidden chat by name, username, phone and message text; check Contacts, New Group, Forward, the system share sheet and the launcher icon menu.

### Task 9: Everything else that lists chats

**Files:** Modify `StoriesController` (`getDialogListStories`, `getHiddenList`, `hasStories`), `MessagesStorage.getWidgetDialogs`, `CallLogActivity`, `CacheControlActivity`, `NotificationsSettingsActivity.loadExceptions`, `FilterCreateActivity`, `FeedChannelRegistry.rebuild`, `FeedUnreadTracker`, `BookmarkManagerActivity`.

- [x] **Step 1:** Filter each one. In `getWidgetDialogs` also skip hidden ids in the default top 10 query, and refresh the widgets when a chat is hidden. `CacheControlActivity` counts hidden chats under its existing "other chats" group, so the total still adds up.
- [x] **Step 2:** `FilterCreateActivity` only skips drawing hidden chats: `alwaysShow` and `neverShow` stay as they are.
- [x] **Step 3:** Audit. `grep -rnE "\ballDialogs\b|dialogs_dict|\.contacts\b|\.hints\b|FROM dialogs"` over `org`, `app`, `tw` and `com`: each place that shows a chat is filtered or already gets filtered data. Fix what is left, one commit per area.
- [x] **Step 4:** Build check. Commit by area: `Leave hidden chats out of stories`, `… of widgets`, `… of the call log`, `… of settings lists`, `… of the feed and bookmarks`.
- [x] **Step 5:** Device: check each list. Edit a chat folder that includes a hidden chat, save it, delete the private folder: the chat is still in the chat folder.

### Task 10: Changelog

- [x] **Step 1:** Under `[Unreleased]`, `Added`:

> - **Private chats:** type a secret phrase in the chat search to open a folder whose
>   chats show up nowhere else: not in lists, search, notifications or widgets. Set
>   it up in Preferences → Privacy.

- [x] **Step 2:** Run all unit tests and the build check. Commit `Add private chats to the changelog`, without a version bump.
- [x] **Step 3:** Full pass over the spec on a device, then hand the branch to the owner.

---

## Texts

| Key | English | Russian |
| --- | --- | --- |
| `OEPrivacy` | Privacy | Приватность |
| `OEPrivateChats` | Private Chats | Приватные чаты |
| `OEPrivateChatsOpenOrCreate` | Open or create a folder | Открыть или создать папку |
| `OEPrivateChatsInfo` | Chats in a private folder are hidden everywhere else. To open the folder, type its phrase in the chat search.\n\nThe chats stay visible on your other devices, and plugins allowed to read chats may see them. A forgotten phrase can't be recovered: only logging out of this account brings the chats back. | Чаты из приватной папки больше нигде не видны. Чтобы открыть папку, введите её фразу в поиске по чатам.\n\nНа других ваших устройствах эти чаты видны, и их могут увидеть плагины с доступом к чатам. Забытую фразу нельзя восстановить: чаты вернутся, только если выйти из аккаунта. |
| `OEPrivateChatsPhrase` | Secret phrase | Секретная фраза |
| `OEPrivateChatsPhraseHint` | At least 8 characters | Не меньше 8 символов |
| `OEPrivateChatsCreateTitle` | New private folder | Новая приватная папка |
| `OEPrivateChatsCreateText` | No folder has this phrase. Repeat it to create one. | Папки с такой фразой нет. Повторите фразу, чтобы создать папку. |
| `OEPrivateChatsMismatch` | The phrases don't match | Фразы не совпадают |
| `OEPrivateChatsPhraseTaken` | Choose another phrase | Выберите другую фразу |
| `OEPrivateChatsFolder` | Private folder | Приватная папка |
| `OEPrivateChatsOpen` | Open folder | Открыть папку |
| `OEPrivateChatsChangePhrase` | Change phrase | Сменить фразу |
| `OEPrivateChatsPhraseChanged` | Phrase changed | Фраза изменена |
| `OEPrivateChatsDelete` | Delete folder | Удалить папку |
| `OEPrivateChatsDeleteText` | Its chats will return to the usual lists. No messages will be deleted. | Чаты вернутся в обычные списки. Сообщения не удалятся. |
| `OEPrivateChatsAdd` | Add chats | Добавить чаты |
| `OEPrivateChatsRemove` | Remove from folder | Убрать из папки |
| `OEPrivateChatsEmpty` | No chats here yet | Здесь пока нет чатов |
| `OEPrivateChatsEmptyText` | Tap + to add chats. They will disappear everywhere else. | Нажмите +, чтобы добавить чаты. В других местах они исчезнут. |

---

## Notes between sessions

### Stage 1, 2026-12-23

Stage 1 accepted, 2026-12-23. The owner said so when stage 2 started.

Tasks 1–6 are written, built and unit tested. Nothing in the notes says which checks
of task 6 step 7 were done on a device, so that step stays open.

Different from the plan:

- **Chat lists.** `reorderPinnedDialogs` adds hidden pinned chats to the order it
  sends, or the server would unpin them. The Archive row goes away when all archived
  chats are private. Collapsed communities don't count hidden chats. The folder is
  sorted by date and ignores pins.
- **Counters.** There is no `recalcUnreadCounters()`: `resetAllUnreadCounters(false)`
  on the storage queue does the same.
- **Groups.** After an upgrade the old group stays hidden through `migrated_to`.
- **Logout.** `onLogout` is also called in `ConnectionsManager.onLogout` and on a
  `SESSION_REVOKE` push, which clear the config before `performLogout`.
- **Missing chats** get an empty row at once and are then loaded from the cache or the
  server. The row goes when the chat leaves the folder.
- **More classes.** `PhraseDialog` asks for a phrase, `PrivateScreens` presents the
  folder and closes everything that belongs to it. `UsersSelectActivity` is a
  `PrivateScreen` too when it picks chats for the folder.
- **Closing.** In each layout everything from the first private screen or hidden chat
  up is removed, again every 200 ms while a swipe or an animation holds it. The photo
  viewer and the message field count as touches, since `onUserInteraction` misses them.
- **Texts.** `OEPrivateChatsRepeatPhrase` ("Repeat the phrase") is new.
- **Task 5 commits** go the other way around, or the first wouldn't compile.
- `ab5b2b43` and `af2c08bc` don't compile on their own; skip them in a bisect.

For stage 2:

- `BackButtonMenuRecent` lists recently opened chats and isn't in any task.
- The hand-made music queue can hold tracks from hidden chats.
- A chat deleted from inside the folder shows up there again as an empty row after the
  folder is reopened, until it's removed from the folder.
- On tablets, a screen opened over a hidden chat that isn't a profile (group settings,
  for example) stays in the upper layout when the folder closes.

For the build machine: `:media:lib-effect-ndk` needs `ndk;28.2.13676358`, and
`gradle/gradle-daemon-jvm.properties` asks for a JetBrains JDK from `api.foojay.io`.

### Stage 2, 2026-12-23

No device or emulator was attached, so the device steps (task 7 step 5, task 8 step 5)
stay open, and so do task 9 step 5 and task 10 step 3. The code is built and unit tested.

Different from the plan, task 7:

- **Ignored calls** still send `phone.receivedCall`. With nothing sent, as step 3 says,
  the caller's app never gets to "Ringing", and the spec wants the caller to hear it ring.
- **Conference calls** are filtered in `VoIPGroupNotification.request`, which also covers
  the push. They ring while the folder is open.
- **Secret chat pushes** don't say which chat they are for. With a hidden secret chat they
  all stay silent, and a visible secret chat notifies once its message arrives.
- **Returned chats** reload unread messages, or the badge would miss them until a restart.
- The sound a message makes in an open chat isn't played in a hidden one.

Different from the plan, task 8:

- **Pages of hidden results.** Search asks for the next page by itself when a page holds
  hidden chats alone, up to 10 in a row (`HiddenPages`). Offsets count hidden messages.
- **More searches.** Hashtags, public posts, the Apps and Channels tabs, music and file
  pickers, and the downloads icon are filtered too.
- **Phone book.** The contact picker in the attach menu shows the phone book with Telegram
  users mixed in, so it's filtered separately from `getVisibleContacts()`.
- **Close friends.** Saving the list keeps the hidden ones.
- **Bots.** Inline bots, guest bots and recent mini apps go through
  `MediaDataController.visible()`.
- **Pinned shortcuts** that the user put on the home screen stay: an app can't remove them.

Different from the plan, task 9:

- **Widgets.** A widget whose chosen chats are all hidden stays empty instead of showing
  the default top chats. Its settings don't list hidden chats, but saving keeps them,
  unless the list is cleared. The channel feed widget is empty for a hidden channel.
- **Chat folders.** Invite links made from a folder leave hidden chats out. Links that
  already share one keep it.
- **More settings lists.** Exceptions for keeping media and for saving to the gallery are
  filtered too. "Delete all exceptions" leaves the hidden ones.
- **Calls tab.** Active voice chats and people in group calls are filtered as well.
- **From the audit:** birthdays, recently opened chats, story search by hashtag and the
  Android Auto music library.

Still shows hidden chats, and isn't in the spec:

- blocked users, privacy exceptions, and recipients in Telegram Business settings;
- the media tabs of Storage Usage. They show the files, but not which chat they are from;
- the player and its queue, when a track comes from a hidden chat;
- the bar about sharing live location;
- contacts that Telegram syncs to the phone's own address book.

Found in the self-review and fixed: a page of hidden files alone stopped the file picker,
another account could take over the launcher menu, and a file in Storage Usage could open
its hidden chat.

### Saved Messages, 2026-12-23

Added after stage 2 at the owner's request, see "Saved Messages" in the spec. Built and
unit tested.

- `isHidden` also covers hidden Saved Messages, `isPrivate` only private folders. Stories,
  the call log, sharing and the screens that close with a folder ask `isPrivate`.
- The Settings tab already had a menu on a long press, so Saved Messages are an item in it.
- With "Hide All tab" on, holding the title in a folder first returns to all chats, as before.
- Messages forwarded from private chats stay visible inside Saved Messages. Only the rows
  of the Chats tab are left out.

### Accepted, 2026-12-23

The owner tested private chats and hiding Saved Messages on a device and said that
everything works. The branch goes into `mauve-1.0`.
