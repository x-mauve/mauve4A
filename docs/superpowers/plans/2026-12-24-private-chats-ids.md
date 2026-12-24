# Private Chats: IDs, Names and Folder List Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A private folder opens by an ID its owner chose, has an optional name and phrase, and is managed from a list in Preferences.

**Architecture:** `PrivateFolder` and `PrivateFolderStore` get optional fields and stay the only code that knows the format. `PrivateChats` passes the new operations to the screens. One dialog class asks for IDs, names and phrases, and one entry point opens a folder, with its phrase when it has one, for the list, "Open by ID" and the search.

**Tech Stack:** Java 21, Android (minSdk 24), Gson, okio, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-24-private-chats-ids-design.md`. It builds on `2026-12-23-private-chats-design.md`.

## Global Constraints

- Branch `1.0/improve-pc`, from `mauve-1.0`. Push only there. The tasks go in order: they share files and `MAUVE_VERSION_CODE`.
- Atomic commits, short imperative American English messages. Each commit that changes the APK bumps `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one (10265 before this plan). `MAUVE_VERSION_NAME` stays.
- Comments are short American English and explain why.
- ID: 3 to 32 characters. Name: up to 32. Phrase: 4 or more. Counted in code points after outer spaces are dropped.
- IDs and phrases are compared without case; an ID is shown as typed. The ID in code and JSON is `handle`, because `id` is the random internal id.
- `schema_version` stays 1. Unknown fields survive every change.
- IDs, names and phrases never reach logs, crash reports or the network.
- Nothing may tell that folders outside the list exist, except typing the ID of one.
- `minSdk` is 24: no `java.util.Base64`, no `PBKDF2WithHmacSHA256`.
- Edits in Telegram's files stay as small as possible.
- Strings: `strings_oe_privacy.xml` in `values`, `values-ar`, `values-es`, `values-pl-rPL`, `values-ru-rRU`, `values-zh-rCN`, in the commit that first uses them. English and Russian are fixed in Task 3; translate the rest in the tone of their neighbors.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests 'app.exteraless.privatechats.*'`. Never with `NATIVE_TARGET=SKIP`: it turns tests off and still reports success.
- Build check: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:assembleDebug`. Expected: `BUILD SUCCESSFUL`. What a build machine needs is listed under "Sessions" in `docs/superpowers/plans/2026-12-23-private-chats.md`.
- After each task: tick its steps, write differences from the plan in Notes at the end, commit that as docs without a version bump, push.

## Review Focus

1. The keyboard capitalizes the ID or adds a space after it: the folder still opens. Pinned in Tasks 1 and 2.
2. The phrase was hashed by a newer mauve with a method this one doesn't know: the folder stays locked instead of opening as one without a phrase. Pinned in Task 1.
3. Two folders in the document have the same ID, after a future sync: the first opens, both stay hidden, nothing is lost. Pinned in Task 2.
4. A chat is in two folders and one of them is deleted, or the group becomes a supergroup: it stays hidden. Pinned in Task 2.
5. The folder closes by itself, after 5 minutes or with the screen, while one of its dialogs is open: Done changes nothing and doesn't crash. Pinned in Task 2 (operations on a missing folder) and checked in Task 6.

## Files

Paths: `pc/` is `TMessagesProj/src/main/java/app/exteraless/privatechats/`, `tests/` is `TMessagesProj/src/test/java/app/exteraless/privatechats/`, `ui/` and `messenger/` are in `TMessagesProj/src/main/java/org/telegram/`, `settings/` is
`TMessagesProj/src/main/java/app/exteraless/settings/`.

| File | Responsibility |
| --- | --- |
| `pc/FolderText` (new) | What counts as an ID or a name, and when two IDs are the same |
| `pc/PrivateFolder` | One folder: new fields, the phrase as an optional lock |
| `pc/PrivateFolderStore` | All folders: finding by ID, uniqueness, a chat in several folders |
| `pc/PrivateChats` | The same operations for the screens, on the right threads |
| `pc/PrivateInputDialog` | `PhraseDialog` renamed: one text field for an ID, a name or a phrase |
| `pc/FolderEntrance` (new) | Opens a folder, after its phrase if it has one |
| `pc/PrivateFolderActivity` | Settings of the open folder |
| `settings/OpenExteraPrivateChatsActivity` | The list, "New folder", "Open by ID" |
| `ui/DialogsActivity` | Opening from the search, the folder's title |
| `ui/UsersSelectActivity`, `ui/Adapters/SearchAdapterHelper`, `messenger/MessagesController` | "Add chats" with chats from other folders |

---

### Task 1: Folder format

**Files:**
- Create: `pc/FolderText.java`, `tests/FolderTextTest.java`
- Modify: `pc/PrivateFolder.java`, `pc/PhraseKey.java`, `pc/PrivateFolderStore.java`, `pc/PrivateChats.java`
- Test: `tests/PrivateFolderTest.java`, `tests/PhraseKeyTest.java`

**Interfaces — produces:**

```java
final class FolderText {
    static final int MIN_ID_LENGTH = 3;
    static final int MAX_LENGTH = 32;            // IDs and names
    static String clean(String text);            // outer spaces dropped, NFC, case kept; "" for null
    static boolean isId(String text);            // 3 to 32 after clean
    static boolean isName(String text);          // 0 to 32 after clean
    static boolean same(String a, String b);     // equal after PhraseKey.normalize; false if either is null
}

final class PhraseKey {
    static final int MIN_LENGTH = 4;             // was 8
    static final int OLD_MIN_LENGTH = 8;         // phrases of folders made before IDs
    static boolean isLongEnough(String text);    // MIN_LENGTH
    static boolean canBeOldPhrase(String text);  // OLD_MIN_LENGTH
}

public final class PrivateFolder {
    public final String handle;                  // null in folders made before IDs
    public final String name;                    // null when there is none
    public final boolean listed;                 // false when the field is missing
    static PrivateFolder create(String handle);  // listed, no phrase; null makes a folder like the old ones: not listed
    public boolean hasPhrase();                  // has "kdf" or "check", readable or not
    boolean matches(String phrase);              // false without a phrase
    PrivateFolder withHandle(String handle);
    PrivateFolder withName(String name);         // blank removes the field
    PrivateFolder withListed(boolean listed);
    PrivateFolder withLock(Lock lock);           // null removes "kdf" and "check"; replaces withPhrase

    /** The stored side of a phrase. Slow to make, so it's made before the store takes its lock. */
    static final class Lock {
        static Lock of(String phrase);           // new salt, ITERATIONS
    }
}
```

- [x] **Step 1: Write the failing tests**

```java
// FolderTextTest
@Test public void idsAreComparedLikeKeyboardsTypeThem() {
    assertTrue(FolderText.same("work", " Work "));
    assertTrue(FolderText.same("мой чай", "Мои\u0306 чаи\u0306"));
    assertFalse(FolderText.same("work", "works"));
    assertFalse(FolderText.same(null, null));
}
@Test public void keepsTheCaseItWasTypedIn() { assertEquals("Work 2", FolderText.clean("  Work 2\u00a0")); }
@Test public void idHas3To32Characters() {
    assertFalse(FolderText.isId(" ab "));
    assertTrue(FolderText.isId("abc"));
    assertTrue(FolderText.isId("😀😀😀"));
    assertTrue(FolderText.isId("a".repeat(32)));
    assertFalse(FolderText.isId("a".repeat(33)));
    assertFalse(FolderText.isId(null));
}
@Test public void nameCanBeEmpty() {
    assertTrue(FolderText.isName("  "));
    assertFalse(FolderText.isName("a".repeat(33)));
}

// PrivateFolderTest: old(PHRASE) is create(null).withLock(Lock.of(PHRASE)); the tests that
// called create(PHRASE) or withPhrase use it and withLock instead
@Test public void newFolderIsListedAndHasNoPhrase() {
    final PrivateFolder folder = reload(PrivateFolder.create(" Work "));
    assertEquals("Work", folder.handle);
    assertNull(folder.name);
    assertTrue(folder.listed);
    assertFalse(folder.hasPhrase());
    assertFalse(folder.matches(""));
    assertFalse(folder.toJson().has("kdf"));
}
@Test public void folderMadeBeforeIdsIsReadAsBefore() {
    final PrivateFolder folder = reload(old(PHRASE).withPeers(PEERS));
    assertNull(folder.handle);
    assertFalse(folder.listed);
    assertTrue(folder.matches(PHRASE));
    assertEquals(PEERS, folder.peers);
}
@Test public void changesKeepEverythingElse() {
    final PrivateFolder folder = reload(PrivateFolder.create("work").withName("Work").withPeers(PEERS)
            .withLock(PrivateFolder.Lock.of("1234")).withListed(false).withHandle("job"));
    assertEquals("job", folder.handle);
    assertEquals("Work", folder.name);
    assertFalse(folder.listed);
    assertTrue(folder.matches("1234"));
    assertEquals(PEERS, folder.peers);
}
@Test public void phraseAndNameCanBeRemoved() {
    final PrivateFolder folder = reload(PrivateFolder.create("work").withName("Work").withLock(PrivateFolder.Lock.of(PHRASE)));
    assertFalse(reload(folder.withLock(null)).hasPhrase());
    assertFalse(folder.withLock(null).toJson().has("check"));
    assertFalse(folder.withName(" ").toJson().has("name"));
}
@Test public void unknownLockIsNotAnOpenFolder() {
    for (String lock : new String[]{"\"kdf\": {\"name\": \"argon2id\"}", "\"kdf\": 5", "\"check\": []"}) {
        final PrivateFolder folder = PrivateFolder.fromJson(JsonParser.parseString(
                "{\"id\": \"a\", \"handle\": \"work\", " + lock + "}").getAsJsonObject());
        assertTrue(lock, folder.hasPhrase());
        assertFalse(lock, folder.matches(PHRASE));
    }
}
@Test public void damagedNewFieldsAreIgnored() {
    final PrivateFolder folder = PrivateFolder.fromJson(JsonParser.parseString(
            "{\"id\": \"a\", \"handle\": {}, \"name\": 5.5, \"listed\": \"x\", \"peers\": [1]}").getAsJsonObject());
    assertNull(folder.handle);
    assertFalse(folder.listed);
    assertEquals(Collections.singleton(1L), folder.peers);
}

// PhraseKeyTest.countsCharactersAfterTrimming
assertFalse(PhraseKey.isLongEnough("  123  "));
assertTrue(PhraseKey.isLongEnough("1234"));
assertFalse(PhraseKey.canBeOldPhrase("  1234567  "));
assertTrue(PhraseKey.canBeOldPhrase("12345678"));
```

- [x] **Step 2: Run the unit tests.** Expected: compilation fails on `FolderText`.
- [x] **Step 3: Implement** the interfaces above. `clean` shares the trimming loop of `PhraseKey.normalize`. The JSON fields are `handle`, `name` and `listed`; one of a wrong type reads as missing and stays in the JSON until it's replaced.
- [x] **Step 4: Keep the app as it was for now.** `PrivateFolderStore.create(phrase)` and `changePhrase` use `PrivateFolder.create(null)` and `withLock(Lock.of(phrase))`, with `Lock.of` called before `synchronized`. `PrivateChats.isLongEnough` calls `canBeOldPhrase`. Both go away in Tasks 3 and 4.
- [x] **Step 5: Run the unit tests.** Expected: all pass. Run the build check.
- [x] **Step 6: Commit** `Let a private folder have an ID, a name and no phrase`.

### Task 2: Folder store

**Files:**
- Modify: `pc/PrivateFolderStore.java`
- Test: `tests/PrivateFolderStoreTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces, next to the old methods, which stay until Task 3:

```java
List<PrivateFolder> listed();                         // in the order of the document
PrivateFolder folder(String folderId);                // null for an unknown or null id
PrivateFolder findByHandle(String text);              // instant; the first one when two have the same ID; null if none
boolean hasOldFolders();                              // any folder without an ID
String unlockOld(String phrase);                      // folder id; looks only at folders without an ID; slow
String add(String handle);                            // folder id, or null when the ID is taken
boolean setHandle(String folderId, String handle);    // false when the ID is taken or the folder is gone
void setName(String folderId, String name);
void setListed(String folderId, boolean listed);
boolean checkPhrase(String folderId, String phrase);  // slow
boolean setPhrase(String folderId, String phrase);    // slow; false without an ID or a folder
boolean removePhrase(String folderId);                // false without an ID or a folder
```

An ID is taken when another folder has it, or when it is the phrase of another folder that has no ID yet. The second check is slow, so `add` and `setHandle` belong on the phrase queue. The slow part always runs outside `synchronized`; the check for equal IDs runs inside.

- [x] **Step 1: Write the failing tests for several folders.** `aPeerStaysInOneFolder` is replaced:

```java
@Test public void aPeerCanBeInSeveralFolders() {
    final String a = store.create(FIRST);
    final String b = store.create(SECOND);
    store.addPeers(a, peers(5));
    store.addPeers(b, peers(5, 6));
    assertEquals(setOf(5, 6), store.peers(b));
    store.removePeers(a, peers(5));
    assertEquals("still in the other folder", setOf(5, 6), store.hiddenPeers());
    store.addPeers(a, peers(5));
    store.delete(b);
    assertEquals(setOf(5), store.hiddenPeers());
}
@Test public void upgradedGroupIsReplacedInEveryFolder() {
    final String a = store.create(FIRST);
    final String b = store.create(SECOND);
    store.addPeers(a, peers(-10));
    store.addPeers(b, peers(-10, -20));
    final int before = changes;
    store.replacePeer(-10, -20);
    assertEquals(setOf(-20), store.peers(a));
    assertEquals(setOf(-20), store.peers(b));
    assertEquals("one change, not one per folder", before + 1, changes);
}
```

- [x] **Step 2: Run them, see them fail, then change `addPeers` and `replacePeer`.** `replacePeer` saves once.
- [x] **Step 3: Run the unit tests.** Expected: all pass. **Commit** `Allow a chat in several private folders`.
- [x] **Step 4: Write the failing tests for the new operations.** `ids` is a test helper that maps folders to their `id`.

```java
@Test public void findsAFolderByItsId() {
    final String a = store.add("Work");
    assertEquals(a, store.findByHandle(" work ").id);
    assertNull(store.findByHandle("works"));
    assertNull(store.findByHandle(""));
    assertEquals("Work", open().findByHandle("work").handle);
}
@Test public void anIdIsUnique() {
    final String a = store.add("work");
    assertNull(store.add("WORK"));
    final String b = store.add("home");
    assertFalse(store.setHandle(b, "Work"));
    assertTrue("its own ID in another case", store.setHandle(a, "Work"));
    assertEquals("Work", store.folder(a).handle);
}
@Test public void thePhraseOfAnOldFolderIsNotAnId() {
    final String old = store.create(FIRST);
    assertNull(store.add(FIRST));
    assertTrue("the folder itself may take it", store.setHandle(old, FIRST));
}
@Test public void anIdEndsTheOldWayOfOpening() {
    final String a = store.create(FIRST);
    assertTrue(store.hasOldFolders());
    assertEquals(a, store.unlockOld(FIRST));
    assertTrue(store.setHandle(a, "work"));
    assertFalse(store.hasOldFolders());
    assertNull(store.unlockOld(FIRST));
    assertTrue(store.checkPhrase(a, FIRST));
}
@Test public void anOldFolderKeepsItsPhraseUntilItHasAnId() {
    final String a = store.create(FIRST);
    assertFalse(store.setPhrase(a, SECOND));
    assertFalse(store.removePhrase(a));
    assertEquals(a, store.unlockOld(FIRST));
}
@Test public void phraseIsOptional() {
    final String a = store.add("work");
    assertFalse(store.folder(a).hasPhrase());
    assertFalse(store.checkPhrase(a, "1234"));
    assertTrue(store.setPhrase(a, "1234"));
    assertTrue(store.checkPhrase(a, "1234"));
    assertFalse(store.checkPhrase(a, "4321"));
    assertTrue(store.removePhrase(a));
    assertFalse(store.folder(a).hasPhrase());
}
@Test public void listShowsOnlyListedFolders() {
    store.create(FIRST);
    final String a = store.add("work");
    final String b = store.add("home");
    assertEquals(Arrays.asList(a, b), ids(store.listed()));
    store.setListed(a, false);
    assertEquals(Arrays.asList(b), ids(open().listed()));
    assertEquals("still opens by its ID", a, store.findByHandle("work").id);
}
@Test public void renamingTouchesOneFolderAndReportsOnce() {
    final String a = store.add("work");
    final String b = store.add("home");
    final int before = changes;
    store.setName(a, "Work");
    assertEquals("Work", open().folder(a).name);
    assertNull(store.folder(b).name);
    assertEquals(before + 1, changes);
}
@Test public void equalIdsFromSyncLoseNothing() {
    storage.json = "{\"folders\": [{\"id\": \"a\", \"handle\": \"work\", \"peers\": [1]},"
            + "{\"id\": \"b\", \"handle\": \"Work\", \"peers\": [2]}]}";
    final PrivateFolderStore synced = open();
    assertEquals("a", synced.findByHandle("work").id);
    assertEquals(setOf(1, 2), synced.hiddenPeers());
    assertTrue(synced.setHandle("b", "home"));
    assertEquals("b", synced.findByHandle("home").id);
}
@Test public void changesToAMissingFolderDoNothing() {
    store.setName(null, "x");
    store.setListed("missing", true);
    assertFalse(store.setHandle(null, "work"));
    assertFalse(store.setPhrase("missing", "1234"));
    assertFalse(store.checkPhrase(null, "1234"));
    assertFalse(store.removePhrase(null));
    assertNull(store.folder(null));
    assertEquals(0, changes);
}
```

- [x] **Step 5: Run them, see compilation fail, implement, run again.** Expected: all pass.
- [x] **Step 6: Commit** `Find private folders by ID`. Run the build check.

### Task 3: Folder list and settings

**Files:**
- Rename: `pc/PhraseDialog.java` → `pc/PrivateInputDialog.java`
- Create: `pc/FolderEntrance.java`
- Modify: `pc/PrivateChats.java`, `pc/PrivateFolderActivity.java`, `pc/PrivateFolderStore.java`, `pc/PrivateFolder.java`, `settings/OpenExteraPrivateChatsActivity.java`, `ui/DialogsActivity.java`, six `strings_oe_privacy.xml`, `CHANGELOG.md`
- Test: `tests/PrivateFolderTest.java`, `tests/PrivateFolderStoreTest.java`

**Interfaces:**
- Consumes: Task 2.
- Produces:

```java
public final class PrivateInputDialog {
    /** The callback gets the text and has to call dismiss() or fail(). A second tap on Done does nothing until then. */
    public static void show(BaseFragment fragment, String title, String text, String hint, String value,
                            BiConsumer<PrivateInputDialog, String> done);
    /** Asks for a new phrase and then to repeat it. The callback has to dismiss the dialog. */
    public static void askNewPhrase(BaseFragment fragment, String title, BiConsumer<PrivateInputDialog, String> done);
    public void fail(String error);              // shows it, shakes the field, lets the user try again
    public boolean isShowing();
    public void dismiss();
}

public final class FolderEntrance {
    /** Opens the folder, after its phrase if it has one, and then runs opened. */
    public static void enter(BaseFragment from, PrivateFolder folder, Runnable opened);
}

// PrivateChats; callbacks come on the UI thread, slow work goes to the phrase queue
public List<PrivateFolder> listedFolders();
public PrivateFolder findFolder(String id);                  // by the user's ID
public PrivateFolder openFolder();                           // null when none is open
public boolean hasOldFolders();
public static boolean canBeOldPhrase(String text);           // replaces isLongEnough
public boolean open(PrivateFolder folder);                   // false if it now has a phrase or is gone
public void unlock(PrivateFolder folder, String phrase, Consumer<Boolean> done);
public void unlockOld(String phrase, Consumer<Boolean> done); // the present unlock(), over store.unlockOld
public void add(String id, Consumer<Boolean> done);          // creates and opens; false when the ID is taken
// For the open folder; false or nothing when it has closed meanwhile
public void setId(String id, Consumer<Boolean> done);
public void setName(String name);
public void setListed(boolean listed);
public void setPhrase(String phrase, Consumer<Boolean> done);
public boolean removePhrase();
```

- [x] **Step 1: Turn `PhraseDialog` into `PrivateInputDialog`** and move its two callers over without changing what they do. The field keeps its no-suggestions, no-learning and no-autofill flags for every use. Build check, **commit** `Let the private folder dialog ask for any text`.
- [x] **Step 2: Add the `PrivateChats` methods and `FolderEntrance`.** `enter` calls `open` for a folder without a phrase. Otherwise it asks for the phrase, with `OEPrivateChatsWrongPhrase` as the error, and does nothing if the dialog was dismissed while the phrase was checked.
- [x] **Step 3: Rebuild `OpenExteraPrivateChatsActivity`.** Rows: one `TextSettingsCell` for each of `listedFolders()`, a shadow row, "New folder", "Open by ID", the explanation. Without listed folders the list and its shadow row are absent.
  - A folder's label is its name, else its ID, else `OEPrivateChatsFolder`.
  - A tap calls `enter` and then presents `PrivateFolderActivity`.
  - Call `updateRows()` in `onResume` before `super.onResume()`: a folder may have been renamed, taken off the list or deleted.
  - **New folder:** the dialog with title `OEPrivateChatsCreateTitle`, text `OEPrivateChatsIdText` and hint `OEPrivateChatsIdHint`. Text that isn't an ID fails with the hint; `add` returning false fails with `OEPrivateChatsIdTaken`. Then present `PrivateFolderActivity`.
  - **Open by ID:** `findFolder`; found → dismiss and `enter`. Otherwise, with `hasOldFolders()` and `canBeOldPhrase`, `unlockOld`. Nothing found → `OEPrivateChatsIdUnknown`.
- [x] **Step 4: Rebuild the rows of `PrivateFolderActivity`:** open, ID, name, phrase, show in list, delete, explanation, then the present Saved Messages switch and its text. The screen's title is the folder's name, else `OEPrivateChatsFolder`, and follows a rename.
  - Values: the ID or `OEPrivateChatsNotSet`, the name or `OEPrivateChatsNotSet`, `PasswordOn` / `PasswordOff`.
  - ID: the dialog with the current value and the errors from Step 3; its text is `OEPrivateChatsOldIdText` for a folder without an ID and `OEPrivateChatsIdText` for others. Name: the hint `OEPrivateChatsNameHint` is also the error for a longer name.
  - Phrase, folder without an ID: a bulletin with `OEPrivateChatsIdFirst`. Phrase off: `askNewPhrase` with title `OEPrivateChatsSetPhrase`. Phrase on: an `AlertDialog` with the items `OEPrivateChatsChangePhrase` and `OEPrivateChatsRemovePhrase`.
  - Explanation: `OEPrivateChatsOldInfo` for a folder without an ID, else `OEPrivateChatsListedInfo`.
- [x] **Step 5: Show the name in the open folder.** In `DialogsActivity`, next to the present `R.string.OEPrivateChatsFolder` title, use the name from `openFolder()` when there is one.
- [x] **Step 6: Strings.** Remove `OEPrivateChatsOpenOrCreate`, `OEPrivateChatsCreateText` and `OEPrivateChatsPhraseTaken`. Change and add:

| Name, after `OEPrivateChats` | English | Russian |
| --- | --- | --- |
| `Info` (changed) | Chats in a private folder are hidden everywhere else. To open the folder, type its ID in the chat search and tap Search on the keyboard. Folders you keep in the list open from this screen too.\n\nThe chats stay visible on your other devices, and plugins allowed to read chats may see them. A forgotten ID or phrase can't be recovered: only logging out of this account brings the chats back. | Чаты из приватной папки больше нигде не видны. Чтобы открыть папку, введите её ID в поиске по чатам и нажмите «Поиск» на клавиатуре. Папки из списка открываются и с этого экрана.\n\nНа других ваших устройствах эти чаты видны, и их могут увидеть плагины с доступом к чатам. Забытый ID или фразу нельзя восстановить: чаты вернутся, только если выйти из аккаунта. |
| `PhraseHint` (changed) | At least 4 characters | Не меньше 4 символов |
| `DeleteText` (changed) | Its chats will return to the usual lists, except those that are also in another private folder. No messages will be deleted. | Чаты вернутся в обычные списки, кроме тех, что есть и в другой приватной папке. Сообщения не удалятся. |
| `NewFolder` | New folder | Новая папка |
| `OpenById` | Open by ID | Открыть по ID |
| `Id` | ID | ID |
| `IdHint` | 3 to 32 characters | От 3 до 32 символов |
| `IdText` | To open the folder, type this ID in the chat search and tap Search on the keyboard. | Чтобы открыть папку, введите этот ID в поиске по чатам и нажмите «Поиск» на клавиатуре. |
| `OldIdText` | From now on this ID opens the folder in the chat search, and then mauve asks for the phrase. | Теперь папка будет открываться по этому ID в поиске по чатам, а потом mauve спросит фразу. |
| `IdTaken` | Choose another ID | Выберите другой ID |
| `IdUnknown` | No folder with this ID | Папки с таким ID нет |
| `IdFirst` | Set an ID first | Сначала задайте ID |
| `Name` | Name | Название |
| `NameHint` | Up to 32 characters | Не больше 32 символов |
| `NotSet` | Not set | Нет |
| `WrongPhrase` | Wrong phrase | Неверная фраза |
| `SetPhrase` | Set a phrase | Задать фразу |
| `RemovePhrase` | Remove phrase | Убрать фразу |
| `Listed` | Show in list | Показывать в списке |
| `ListedInfo` | A folder outside the list opens only by its ID, and nothing on the Private Chats screen shows that it exists. | Папка вне списка открывается только по ID, и на экране «Приватные чаты» ничто не выдаёт, что она есть. |
| `OldInfo` | This folder was made before IDs. Until you set one, it opens when you type its phrase in the chat search. | Эта папка создана до появления ID. Пока он не задан, папка открывается, если ввести её фразу в поиске по чатам. |

- [x] **Step 7: Remove what nothing uses now:** `create`, `unlock` and `changePhrase` in the store, `create`, `unlock(String, …)` and `changePhrase` in `PrivateChats`. `DialogsActivity` calls `unlockOld`, `hasOldFolders` and `canBeOldPhrase` where it called `unlock`, `hasFolders` and `isLongEnough`. The store tests of the removed methods go too; the others make old folders by writing them to `storage.json`.
- [x] **Step 8: Run the unit tests and the build check.** Then add to `CHANGELOG.md` under Added, and **commit** `Add a list of private folders with IDs and names`:

```
- **Private chats:** Preferences → Privacy → Private Chats now lists your folders.
  Each has an ID that opens it, an optional name, and a phrase only if you want one.
  Turn off Show in list, and only the ID leads to the folder. Folders you already have
  stay out of the list and open by their phrase until you give them an ID.
```

- [x] **Step 9: Make the phrase harder to guess.** Test first, then `ITERATIONS = 200_000`, then **commit** `Hash private folder phrases with more iterations`:

```java
@Test public void newPhrasesAreHashedLongerThanOldOnes() {
    final JsonObject json = PrivateFolder.create("work").withLock(PrivateFolder.Lock.of(PHRASE)).toJson();
    assertEquals(200_000, json.getAsJsonObject("kdf").get("iterations").getAsInt());
    // Made by 1.0.0-preview.1 with 10,000 iterations
    assertTrue(PrivateFolder.fromJson(JsonParser.parseString(OLD_JSON).getAsJsonObject()).matches(PHRASE));
}
```

`OLD_JSON` is a folder written by the code before this step.

### Task 4: Opening from the search

**Files:**
- Modify: `ui/DialogsActivity.java`, `pc/PrivateChats.java`, `CHANGELOG.md`

**Interfaces:**
- Consumes: `findFolder`, `hasOldFolders`, `canBeOldPhrase`, `unlockOld`, `FolderEntrance.enter`, `PrivateScreens.openFolder`.

- [x] **Step 1: Hold the ID back.** In the search listener's `onTextChanged`, for the main chat list only (`isMainFolderList() && searchString == null`, as now): when `findFolder(text)` isn't null, return without calling `search(text)`. The old phrase check comes after it and stays as it is.
- [x] **Step 2: Open on Search.** Set an editor action listener on `fragmentSearchField.editText`; it has none today. It acts on `IME_ACTION_SEARCH` and on Enter pressed down on a hardware keyboard, under the same condition as Step 1. When `findFolder` finds a folder, it calls `enter`, and then `actionBar.closeSearchField()` and `PrivateScreens.openFolder(...)`, as the old phrase does, and returns true. Otherwise it returns false, so the button does what it did.
- [x] **Step 3: Remove `PrivateChats.hasFolders`** if nothing uses it.
- [x] **Step 4: Run the unit tests and the build check.** Add to `CHANGELOG.md` under Changed, and **commit** `Open private folders by ID from the search`:

```
- **Private chats:** to open a folder, type its ID in the chat search and tap Search on
  the keyboard. If the folder has a phrase, mauve asks for it next.
```

### Task 5: Chats from other folders in "Add chats"

**Files:**
- Modify: `pc/PrivateChats.java`, `messenger/MessagesController.java`, `ui/UsersSelectActivity.java`, `ui/Adapters/SearchAdapterHelper.java`, `CHANGELOG.md`

**Interfaces — produces:**

```java
// PrivateChats
public boolean canAdd(long dialogId);                          // canHide, a folder is open, and the chat isn't in it
// MessagesController, next to getAllDialogs(), which leaves hidden chats out
public ArrayList<TLRPC.Dialog> getDialogsForPrivateFolder();   // allDialogs that pass canAdd
// SearchAdapterHelper, asked by isShown()
protected boolean showsHidden();                               // false
```

- [x] **Step 1: Implement.** With `TYPE_PRIVATE_FOLDER`, `UsersSelectActivity` takes its chats from `getDialogsForPrivateFolder()`, its `SearchAdapterHelper` returns true from `showsHidden()`, and its `filter` is `canAdd`. All other types stay as they are.
- [x] **Step 2: Check who else overrides `SearchAdapterHelper`.** Expected: nobody else returns true from `showsHidden()`, so hidden chats show up in no other search.
- [x] **Step 3: Run the unit tests and the build check.** Add to `CHANGELOG.md` under Added, and **commit** `Add chats from other private folders`:

```
- **Private chats:** a chat can be in several private folders. "Add chats" also shows
  chats that are already in your other private folders.
```

### Task 6: Device check

Needs a build on the owner's Waydroid or phone: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, installed over 1.0.0-preview.1 with at least one private folder made there. Without a device, list what wasn't checked and leave the steps open.

- [ ] **Old folder:** after the update it isn't in the list and opens by its phrase in the search. "Open by ID" accepts the phrase. Phrase in its settings asks for an ID first. With an ID, typing the phrase no longer opens it; the ID does, then the phrase.
- [ ] **New folder:** it appears in the list with its ID, then with its name. The name is the title of the folder and of its settings, also after a restart.
- [ ] **Search:** with the ID `work`, typing `workshop` searches as usual. `Work ` and Search opens the folder. A wrong phrase shows an error, the right one opens. An unknown word and Search does what it did before. Check the on-screen keyboard and a hardware Enter.
- [ ] **List:** with Show in list off, the folder is gone from the screen, and with no listed folders only the two buttons and the explanation stay.
- [ ] **Two folders:** "Add chats" in one shows chats of the other, but not its own. After removing the chat from one, it's still hidden. After deleting both, it's back.
- [ ] **Closing:** open the ID, name and phrase dialogs of a folder and turn the screen off. The folder is closed, nothing crashes, nothing has changed.
- [ ] **Look:** a 32-character ID and name, the longest translations, a dark theme, a tablet width.
- [ ] Fix each defect in its own commit, with a test when the cause is in plain Java.

## Notes

### Task 1, 2026-12-24

- A blank `handle` or `name` in the JSON reads as missing, like one of a wrong type.
- `PhraseKey.trim` holds the loop that `clean` and `normalize` share.

### Task 2, 2026-12-24

- The store itself refuses an ID or a phrase of the wrong length, though the dialogs
  check it first. A folder without an ID, or locked with a phrase too short to match,
  couldn't be opened again.

### Task 3, 2026-12-24

- `PrivateInputDialog.askId` checks the length of an ID for both screens that ask for
  one. `PrivateChats.openFolderTitle()` is the name or "Private folder", also for both.
- `add`, `unlock` and `unlockOld` answer true for a right ID or phrase even when they
  don't open the folder. That happens when the account changed or the screen went off
  while the phrase was hashed: with the screen off nothing would close the folder. The
  screens then find no open folder and don't show up.
- A change that was confirmed with Done before the folder closed is still saved.
- The phrase dialog of `FolderEntrance` doesn't show the folder's name or a hint about
  the length: whoever knows only the ID would learn the name.
- In the commit that turned `PhraseDialog` into `PrivateInputDialog`, a taken phrase was
  reported in the dialog that repeats it, not in a new one. The next commit removed both.

### Task 4, 2026-12-24

- `DialogsActivity.findPrivateFolder` holds the condition that Steps 1 and 2 share.
- The number pad's Enter counts as Enter too.

### Task 5, 2026-12-24

- `SearchAdapterHelper` has three overriding classes. Only the one in
  `UsersSelectActivity` returns true from `showsHidden()`, and only for private folders.

Tasks 1–5 are built, and all 382 unit tests of the project pass. No device was attached,
so task 6 stays open.

### Review, 2026-12-24

A fresh reviewer read the whole branch and found nothing critical or important. Three of
the minor findings were fixed at the owner's request:

- The ID no longer stays in the search field after the phrase dialog is canceled or the
  screen goes off. `DialogsActivity.clearPrivateFolderId` runs when a dialog closes and
  when the screen pauses, so leaving the app or the tab clears it too.
- The dialog that gives an old folder an ID warns not to type the phrase in the search
  anymore. `OEPrivateChatsOldIdText` differs from the table in task 3.
- While `PrivateInputDialog` waits for an answer, Done shows progress, both buttons are
  off, and Back and a tap outside don't close it.

Left as they are:

- "Open by ID" takes a little longer to refuse a text of 8 or more characters when there
  is a folder without an ID.
- The Polish "po ID" is colloquial, and only tests use `PrivateFolderStore.isEmpty()`.

Two defects from before this branch were fixed at the owner's request:

- When the stored document couldn't be parsed, nothing was hidden, and the next change
  overwrote it. The store now keeps a copy in a preferences file of its own and restores
  the folders from it, also when the main file is gone. The damaged text is kept under
  `damaged_<user id>`. If both are damaged, the chats still can't be hidden. Logging out
  deletes everything.
- Touches and keys in an `AlertDialog` or a `BottomSheet`, and typing in
  `PrivateInputDialog`, now extend the 5 minutes after which a folder closes. Popup menus
  and dialogs of other classes still don't.
