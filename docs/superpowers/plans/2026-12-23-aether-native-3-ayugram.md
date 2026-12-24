# Aether Native 3: Cutting Out AyuGram Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** mauve no longer intercepts or stores anybody's messages. The rendering of deleted messages stays, without a source, until stage 4. What remains of AyuMoments lives in Privacy.

**Architecture:** Work goes from the outside in, so every commit builds: screens and menus first, then the hooks, then the media branches, then the storage classes with a migration that drops their tables, then the settings. `TLRPC.Message.ayuDeleted` and everything that draws by it is left alone.

**Tech Stack:** Java 17, Kotlin (`NaConfig`), Room 2.8.4 migration, Telegram settings screens, JUnit 4, pytest.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections What goes away with AyuGram and Privacy screen.

**Look:** nothing from the canvas. Privacy keeps the look it has.

**Before:** `2026-12-23-aether-native-1-foundation.md`; stage 2 may still be missing, nothing here depends on it. **Next:** `2026-12-23-aether-native-4-chat.md`

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`, in the commit that makes them.
- Comments: American English, short, about why. No "removed X" comments. Delete the `// --- AyuGram hook` markers together with what they mark.
- English and Russian strings change together. Delete a string only when `grep -rn "R.string.<name>\|\"<name>\"" TMessagesProj/src/main` finds no other use: `getString(config.getKey())` looks some up by name.
- **Stays as it is:** `TLRPC.Message.ayuDeleted`, `MessageObject.isAyuDeleted()` and every check of it in `ChatActivity`, `ChatMessageCell`, `ChatMessageTransitionParams`, `TimeStringHelper`; `AyuGhostUtils`, `AyuGhostPreferences`, `AyuSpyController`, `LastSeenHelper`, `AyuFilter`, `GhostModeActivity`; `AyuConstants.OPTION_HISTORY` and `OPTION_READ_MESSAGE`.
- **Saved data is erased on update, without export** (the owner's decision of 2026-11-15). Erase only the three tables and the app's own `Saved Attachments` folder, never its parent or siblings.
- Line numbers are those of `bf086a959`. Find a place by the code quoted here if they moved.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `tg/` is `java/org/telegram/`, `ayu/` is `java/com/radolyn/ayugram/`, `test/` is `TMessagesProj/src/test/java/`.
- After every commit: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:assembleDebug` builds, and `python3 -m pytest tests/ -q` gives the same result as before the stage (write that result down first).
- Unit tests need `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`: with `SKIP` the test tasks are disabled.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The person updates with thousands of saved messages and an open chat full of them: no crash, the chat opens without them. (Task 5)
- `Downloads/mauve` holds files the person saved on purpose: only `Saved Attachments` inside it goes. (Task 5)
- View-once photos and voice messages: opening one now spends it, as in Telegram. (Task 4)
- Somebody deletes a message that is playing or open in the viewer: the player and the viewer react as in Telegram. (Task 4)
- "Protect Privacy settings" is on, and a link or the settings search leads to Ghost Mode's row: the screen lock is asked first. (Task 6)

---

### Task 1: Screens and menu items

**Files:**
- Delete: `ayu/ui/AyuViewDeleted.java`, `ayu/ui/AyuMessageHistory.java`, `ayu/ui/DummyView.java`, `ayu/messages/AyuForwardLoader.java`, `java/tw/nekomimi/nekogram/menu/saveDeleted/SaveExclusionPopupWrapper.java`
- Modify: `tg/ui/ChatActivity.java`, `tg/ui/ProfileActivity.java`, `java/tw/nekomimi/nekogram/ui/BookmarksActivity.java`, `java/tw/nekomimi/nekogram/settings/NekoChatSettingsActivity.java`, `java/app/exteraless/settings/OpenExteraChatsActivity.java`, `CHANGELOG.md`

- [x] **Step 1: Write down** what `git show HEAD:<ayu/ui/AyuMessageHistory.java>` line 739 (`createMessageObject`) does. Stage 6 rebuilds it for the history popup from git; nothing has to be kept here.
- [x] **Step 2: `ChatActivity`.**
  - Menu: `nkbtn_viewDeleted` and `nkbtn_clearDeleted` (5222–5223, 49607–49627) with their ids
  - Message menu: the edit history block (34848–34858) and the TTL block (34860–34879); handlers `OPTION_HISTORY`, `OPTION_TTL`, `OPTION_TTL_SAVE` (37396–37517). `OPTION_READ_MESSAGE` stays. Keep the constant `OPTION_HISTORY`, stage 6 uses it
  - Forwarding as a copy (14128–14139): only the plain `sendMessagesAsCopy` call remains
  - Opening a database file from a chat (46979–46987)
- [x] **Step 3: `ProfileActivity`:** `createSaveExclusionItem` (13411–13420) and its calls. The Ghost Mode exclusion next to it stays.
- [x] **Step 4: `BookmarksActivity`:** `hasAyuDeletedContent` and the branch at 219–230. A bookmark without a local message gets the placeholder it already has.
- [x] **Step 5: Settings:** the switches for both chat menu items in `NekoChatSettingsActivity` and `OpenExteraChatsActivity`; `chatMenuItemViewDeleted` and `chatMenuItemClearDeleted` in `NaConfig.kt` (1032–1042).
- [x] **Step 6: Strings** that lost their last use, in both languages: among them `ViewDeleted`, `ClearDeleted`, `ClearDeletedAlertMessage`, `BurnTtlMessage`, `SaveDeletedExclusionMenu`, `SaveEditedExclusionMenu`, `SaveDeletedExcluded`, `SaveExceptionsIncluded`, `OEAyuForwardLoading*`, `OEAyuForwardLoadFailed`. `EditsHistoryMenuText` stays for stage 6.
- [ ] **Step 7: Build, device check.** Expected: the chat menu has no "View Deleted" and "Clear Deleted"; the message menu of a deleted message opens; forwarding a photo from a protected chat as a copy works; Bookmarks open.
- [x] **Step 8: Commit** `Remove the screens of locally saved messages`

---

### Task 2: Interception

**Files:**
- Modify in `tg/messenger/`: `MessagesController.java`, `MessagesStorage.java`, `SecretChatHelper.java`, `SendMessagesHelper.java`; in `tg/ui/`: `ChatActivity.java`, `Components/AlertsCreator.java`, `Components/DeleteMessagesBottomSheet.java`; `java/tw/nekomimi/nekogram/helpers/MessageHelper.java`, `java/app/exteraless/chats/DeletedReplyQuote.java`
- Delete: `ayu/messages/AyuDeletedDialogs.java`

**Interfaces:**
- Produces for stage 4: `ChatActivity` without a history hook, `processDeletedMessages` that removes every message as in Telegram, `DeletedReplyQuote.findOriginal` that answers 0.

- [x] **Step 1: `MessagesController`.**
  - `deleteMessages`: the hook at 7588–7661 and `ayuDeletedMessagesCount` where it is used below (7717–7720)
  - `deleteDialog` 8442–8450: both `AyuDeletedDialogs` branches, so `onlyHistory == 3` goes on as in Telegram; `restore` at 12378; `addRestoredDialog` (8004) loses its last caller and goes too. Stage 4 brings this feature back from git on the new cache
  - `processUpdateArray` 18652–18695: the whole block. The `AyuSpyController` call at 20201 stays
- [x] **Step 2: `MessagesStorage`:** 5663–5669, 15838–15850, 15858–15862, 17723–17727 (`AyuFilter.onMessageEdited` right below stays), and `shouldSaveMedia` at 16723: the parameter becomes `deleteFiles` again.
- [x] **Step 3: `SecretChatHelper`:** 259 (the discarded chat is always deleted), 1153–1161 (flush right away), `saveAllMessagesFromEncryptedChat` (2075–2106).
- [x] **Step 4: `AlertsCreator`:** 7728–7743, 8113–8136 (the "Keep locally" checkbox), every `keepLocally` branch in `deleteAction` and the notifications after it (8138–8260). `DeleteMessagesBottomSheet` 1276–1284, `SendMessagesHelper` 1721, `MessageHelper` 642, `ChatActivity` 38535: the `permitDeleteMessage` calls. The string `DeleteKeepLocally` goes; stage 4 adds its own.
- [x] **Step 5: `ChatActivity`:** `hookDeletedHistory` (23451–23460), the history hook (23983–24107), both observers of the two AyuGram notifications (1500–1501, 3470–3471) and their handlers (27864–27900), the check at 29808–29812 with only its "deleted" path left, `isAyuDeletedMessageId` at 24449 (the bulletin shows again). The branch at 25140 for `ayuDeleted` messages stays until stage 4, which replaces it. The reply fix at 26632–26645 loses its condition and runs when `loadedMessages` has an `isAyuDeleted()` message.
- [x] **Step 6: `DeletedReplyQuote`:** `rewrite` relies on `source.isAyuDeleted()` alone; `findOriginal` returns 0 after its first checks. In `ChatActivity` 5902 and 51668 only `getReplyToDeletedAsQuote()` decides.
- [ ] **Step 7: Build, device check** with a second account. Expected: a message deleted by the other side disappears at once; deleting one's own works with and without "for both"; clearing a chat works; a secret chat ended by the other side leaves the list; editing changes the text in place.
- [x] **Step 8: Commit** `Stop intercepting deleted and edited messages`

---

### Task 3: Media branches

**Files:**
- Modify in `tg/messenger/`: `FileLoader.java`, `ImageLoader.java`, `ImageLocation.java`, `MediaController.java`, `DownloadController.java`; `tg/ui/SecretMediaViewer.java`, `java/tw/nekomimi/nekogram/helpers/MessageHelper.java`
- Delete: `ayu/utils/AyuFileLocation.java`

- [x] **Step 1: Remove** `AyuFileLocation` handling (`FileLoader` 1468–1480, `ImageLocation` 142 and 363), the `DELETED_MEDIA_LOADED_NOTIFICATION` posts with the `ayuDeleted` variable that feeds them (`ImageLoader` 1769–1777, 2307, 2315, 2333–2335; `MediaController` 4120–4123, 4220–4223), the lookup in `Saved Attachments` (`MessageHelper` 137–147).
- [x] **Step 2: `SecretMediaViewer`** 1526–1533 and 1551–1558: play and show the `.enc` file directly, as Telegram does; no decrypted copy is written.
- [x] **Step 3: `DownloadController`** 1593: `isAyuDeleted()` stays, because a deleted message has no file to download.
- [ ] **Step 4: Build, device check.** Expected: photos, videos and voice messages load and play; a view-once photo and video open; "Save to gallery" works.
- [x] **Step 5: Commit** `Stop keeping files of deleted messages`

---

### Task 4: Behavior that depended on saving

**Files:**
- Modify: `tg/ui/PhotoViewer.java`, `tg/messenger/ChatObject.java`, `tg/messenger/MediaController.java`, `tg/ui/ChatActivity.java`, `CHANGELOG.md`

Each of these returned early while saving was on. The condition goes, the original Telegram path stays:

- [x] **Step 1:** `PhotoViewer` 4727 (closes a deleted photo); `ChatObject.isNotInChat` 1971–1977 (forbidden, kicked and deactivated chats count again); `MediaController` 1960–1968 (the queue and the player drop a deleted track); `ChatActivity` 17859 and 17895 (view-once media is spent on opening; the `force` parameters lose their purpose, remove them if nothing else passes one); `ChatActivity` 25919 (the "banned" alert shows).
- [x] **Step 2: Check nothing is left:**

```bash
grep -rnE "getEnableSaveDeletedMessages|getEnableSaveEditsHistory" TMessagesProj/src/main --include=*.java | grep -v "settings/\|com/radolyn"
```

Expected: no output.

- [ ] **Step 3: Device check.** Expected: a view-once voice message from another account plays once and is gone; a deleted photo open in the viewer closes; a playing voice message stops when deleted.
- [x] **Step 4: Commit** `Treat deleted and view-once messages as Telegram does`

---

### Task 5: Storage

**Files:**
- Delete in `ayu/`: `messages/AyuMessagesController.java`, `messages/AyuSavePreferences.java`, `proprietary/AyuHistoryHook.java`, `proprietary/AyuMessageUtils.java`, `AyuUtils.java`, `database/dao/DeletedMessageDao.java`, `database/dao/EditedMessageDao.java`, `database/entities/{AyuMessageBase,DeletedMessage,DeletedMessageFull,DeletedMessageReaction,EditedMessage}.java`; `java/app/exteraless/backup/AyuDatabaseImport.java`
- Modify: `ayu/database/AyuDatabase.java`, `ayu/database/AyuData.java`, `ayu/utils/AyuState.java`, `ayu/AyuConstants.java`, `java/app/exteraless/orbit/OrbitFeatures.java`, `java/tw/nekomimi/nekogram/helpers/SettingsBackupHelper.java`, `CHANGELOG.md`
- Create: `java/app/exteraless/chats/OldAttachments.java`, `TMessagesProj/schemas/com.radolyn.ayugram.database.AyuDatabase/28.json` (generated)
- Test: `test/app/exteraless/chats/OldAttachmentsTest.java`

**Interfaces:**
- Produces:

```java
/** Erases the files the old local saving left in Downloads, once. */
public final class OldAttachments {
    public static void eraseOnce();                 // any thread, works in the background
    static boolean erase(File folder);              // true when the folder is gone
}
```

- [x] **Step 1: Write the failing test** with `TemporaryFolder`:

```java
@Test
public void erasesTheFolderWithEverythingInIt()   // nested folder, ".nomedia": true, the folder doesn't exist

@Test
public void leavesWhatIsNextToIt() {
    File parent = folder.newFolder("mauve");
    File kept = new File(parent, "photo.jpg");
    assertTrue(kept.createNewFile());
    File saved = new File(parent, "Saved Attachments");
    assertTrue(saved.mkdir());
    assertTrue(OldAttachments.erase(saved));
    assertTrue(kept.exists());
}

@Test
public void doesNotFollowASymbolicLink()          // a link inside pointing to a sibling folder: the sibling's files stay

@Test
public void nothingToEraseCountsAsDone()          // a folder that doesn't exist: true
```

- [x] **Step 2: Run it.** Expected: compilation fails.
- [x] **Step 3: Implement.** `eraseOnce` takes `Downloads/<NekoConfig.customSavePath>/Saved Attachments`, the folder `AyuMessagesController` used, and remembers success in the preference file `mauve_old_attachments`. Without storage access nothing is erased and the next start tries again. Call it from `LaunchActivity.onResume` next to `OrbitFeatures`' neighbors (~7575).
- [x] **Step 4: Run it.** Expected: PASS.
- [x] **Step 5: Before deleting the classes,** install the last commit of `mauve-1.0` on Waydroid, let it save a few deleted and edited messages with a photo, note a local last seen, and put a file of your own into `Downloads/mauve`.
- [x] **Step 6: Delete the classes, version 28.** `AyuDatabase` keeps `LastSeenEntity`, `SpyMessageRead`, `SpyMessageContentsRead`, `DeletedDialog`. `MIGRATION_27_28` runs `DROP TABLE IF EXISTS` for `DeletedMessageReaction`, `DeletedMessage`, `EditedMessage`, in this order because of the foreign key. `DROP TABLE` leaves the pages in the file: after the first opening at version 28 run `VACUUM` once, outside a transaction. `AyuData` loses export, import, sizes and both DAOs.
- [x] **Step 7: Trim the rest.** `AyuState` keeps `allowReadPacket` only. `AyuConstants` keeps `OPTION_HISTORY`, `OPTION_READ_MESSAGE`, `AYU_DATABASE`, and `APP_NAME` if something still uses it. `SettingsBackupHelper` 236 loses the exclusion prefix; an old backup that has those keys must still restore. `OrbitFeatures.BACKUP_AYU_IMPORT` goes.
- [x] **Step 8: Update the device from the build of Step 5.** Expected: no crash; `adb shell run-as org.xchunk.mauve` shows no deleted tables in `ayu-data` and a smaller file; the last seen is still there; `Saved Attachments` is gone and your file isn't.
- [x] **Step 9: Commit** `Erase locally saved messages`

---

### Task 6: What remains goes to Privacy

**Files:**
- Delete: `java/app/exteraless/settings/OpenExteraAyuMomentsActivity.java`
- Modify: `java/app/exteraless/settings/OpenExteraPrivacyActivity.java`, `java/app/exteraless/settings/OpenExteraOtherActivity.java`, `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`, `java/tw/nekomimi/nekogram/settings/NekoExperimentalSettingsActivity.java`, `TMessagesProj/src/main/kotlin/xyz/nextalone/nagram/NaConfig.kt`, strings, `CHANGELOG.md`

**Interfaces:**
- Produces: rows of `OpenExteraPrivacyActivity` with the keys they had in AyuMoments: `ayuGhost`, `AskBeforeOpeningStory`, `SaveLocalLastSeen`, `OEAyuSaveReadDate`, `RegexFilters`, `ForwardProtectedAsCopy`

- [x] **Step 1: Rows in Privacy** after Saved Messages and before "Protect Privacy settings", in three groups with dividers: Ghost Mode, Ask before opening story; local last seen, read date; regex filters, forward protected as copy. Titles, subtitles and behavior are those of `OpenExteraAyuMomentsActivity` (`onItemClick` 238–255 and the binding at 706–757), including the tap zones of the regex row: the switch toggles, the text opens the list.
- [x] **Step 2: Remove the AyuMoments row** from Other (81, 134, 216, 539–541, 587) and the screen with "Disable all" and its helpers.
- [x] **Step 3: Links and search in `SettingsHelper`.** `ayumoments` (315) and `exteraless_ayumoments` (391) open Privacy; the search list (527) loses the screen; the `OEAyu:` title aliases (59–61) become `OEPrivacy:ayuGhost`. A link to a row that is gone opens Privacy without an error.
- [x] **Step 4: `NekoExperimentalSettingsActivity`:** the whole Ayu section (143–173 and its header), `exportAyuDB`, `refreshAyuDataSize`, `checkSaveDeletedRows`, `checkSaveBotMsgRows`, `checkUseDeletedIconRows`, the media dialog, the selector color, and their entries in the `removeAll` list.
- [x] **Step 5: `NaConfig`:** remove `enableSaveDeletedMessages`, `enableSaveEditsHistory`, `saveDeletedExceptionsMode`, `saveEditedExceptionsMode`, `saveInArchivedChats`, `messageSavingSaveMedia`, the five `saveMediaIn…`, `saveDeletedMessageForBot`, `saveDeletedMessageForBotUser`, the three `saveDeletedIn…`. **Keep** `translucentDeletedMessages`, `useDeletedIcon`, `customDeletedMark`, `deletedMarkColor`, `replyToDeletedAsQuote`: stage 5 gives them the Deleted messages screen of Aether, until then they keep their values.
- [x] **Step 6: Strings** without a use, in both languages, and `CHANGELOG.md`. Under Removed, one entry per point of the spec's list "What goes away with AyuGram" that a person would notice; under Changed: "AyuMoments is gone from Preferences → Other. Ghost Mode, local last seen, read dates and regex filters are now in Preferences → Privacy."
- [ ] **Step 7: Device check.** Expected: each moved switch keeps the value it had before the update; Ghost Mode's exclusions work; a link to an AyuMoments row, copied before the update, opens Privacy, and asks for the screen lock when it is protected; the settings search for "ghost" leads to the row; restoring a settings backup made before this stage works.
- [x] **Step 8: Commit** `Move the remaining AyuMoments settings to Privacy`

---

### Task 7: Plugins and the final check

**Files:**
- Modify: `TMessagesProj/src/main/python/extera_utils/plugin_loader.py` (444–445), `tests/test_reflection_gate.py` (249–276) if a listed class is gone, `tests/baselines/*.json` only for a class that really disappeared

- [x] **Step 1: Keep the rules.** `com.radolyn.ayugram.database.` and `com.radolyn.ayugram.messages.` still hold last seen and read dates, so both stay behind `messages.read`. The test checks names, not classes: it passes unchanged unless it imports something.
- [x] **Step 2: Run** `python3 -m pytest tests/ -q`. Expected: the result written down before the stage. If plugins of the corpus use a deleted class, list them in the report and leave the decision to the owner; don't add an empty stand-in.
- [x] **Step 3: Check nothing is left:**

```bash
grep -rnE "AyuMessagesController|AyuSavePreferences|AyuHistoryHook|AyuMessageUtils|AyuFileLocation|AyuForwardLoader|AyuMessageHistory|AyuViewDeleted|AyuDatabaseImport|MESSAGES_DELETED_NOTIFICATION|DELETED_MEDIA_LOADED|permitDeleteMessage" TMessagesProj/src/main --include=*.java --include=*.kt
```

Expected: no output.

- [x] **Step 4: Release build with R8,** without sending its mapping anywhere: `./gradlew :TMessagesProj:minifyReleaseWithR8 -x :TMessagesProj:uploadCrashlyticsMappingFileRelease`. Expected: SUCCESSFUL.
- [ ] **Step 5: Device check** of the whole list in the spec's "Stay" line: Ghost Mode, last seen, read dates, regex filters.
- [x] **Step 6: Commit** if anything changed: `Update plugin checks after removing local saving`

---

## Device check of 2026-12-24

The unticked device steps were done in part, with one account on Waydroid. The messages for Task 5 came from a test database of 11,000 rows, put in with the old import.

- **Checked:** the chat menu without its two items; a video plays in the chat and in the viewer; Ghost Mode and the regex filters open from Privacy; the switches of the filters and of protected chats kept their values; old AyuMoments links and the settings search lead to Privacy.
- **Checked with a second account, together with stage 4b:** a voice message that is playing stops and a photo or a video open in the viewer closes when the other side deletes it; a view-once photo and voice message are spent after one use, a view-once video after its viewer closes, and an unopened one leaves the chat when it is deleted; a secret chat ended by the other side leaves the list; a photo from a protected chat goes as a copy without an author, and doesn't go at all with the switch off.
- **Left, on a phone:** that a view-once video plays. On this Waydroid a new player with the system decoder shows no frames, a normal video opened from the profile stands at 00:00 too.
- **Left:** clearing a whole chat; last seen and read dates being saved.
- **Left, with one account:** Bookmarks; "Save to gallery"; Ghost Mode's exclusions; a link to Privacy under the screen lock; restoring a settings backup made before this stage.
