# Orbit Page 3: Main Screen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Orbit page shows whether the settings are safe and from which device, saves and restores them, and has the mark, the badge and "Coming soon".

**Architecture:** `OrbitBackup` learns the device name and stops uploading over a copy it hasn't seen. A pure enum, `OrbitPageState`, turns what is known into one of ten states, and `OrbitActivity` draws one card for it. Conflict, Outdated and No connection work here on the plain card; plan 5 brings them to the mockups.

**Tech Stack:** Java 17, Gson, OkHttp, Telegram custom views, JUnit 4 with `FakeServer`.

**Spec:** `docs/superpowers/specs/2026-12-22-orbit-page-design.md`, sections Main screen, Device name, Anti-goals. Mockup: `VariantB`.

**Before:** `2026-12-22-orbit-page-2-connect.md`. **Next:** `2026-12-22-orbit-page-4-nested-screens.md`

## Global Constraints

- Branch `claude/orbit-page`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why.
- English and Russian strings land together in `strings_oe_orbit.xml`.
- **A copy of settings made on another device is never replaced without a choice.**
- The device name is `Build.MODEL`, never the name the person gave the phone.
- Time format follows the app: `LocaleController.formatDateTime(seconds, true)`, first letter capitalized.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `test/` is `TMessagesProj/src/test/java/`.
- Unit tests: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk` on Waydroid.

## A behavior change to know about

Today a device that has saved before merges its settings over whatever is in the cloud, even if another device saved in between (`OrbitBackup.save`, the contract's "Uploading" rule). The spec forbids that, so Task 2 changes it.

One device saves by itself at a time (owner's decision 10). `claiming` in Task 3 tells the two cases of a foreign copy apart: the person has just asked to save here, so they are asked which settings to keep; or another device has updated the copy meanwhile, so auto-save here turns off with one notice.

## Review Focus

- The upload went through but its answer was lost: the device recognizes its own copy and doesn't report another device. (Task 2)
- Copies from 1.0 previews have no device name, and a broken one may hold anything there: only the date is shown, restore works. (Task 1)
- The person switches accounts or the backup account while a check is running: a late answer must not land on the new card. (Task 5)
- A new phone restores the copy while the old one still has auto-save on: the new one takes over without a settings change, the old one stops. (Tasks 2, 3)
- Saving fails because the settings are too large: the card stays on the last good state and a bulletin explains it. (Task 5)

---

### Task 1: The device name in a backup

**Files:**
- Modify: `java/app/exteraless/orbit/OrbitBackup.java`
- Test: `test/app/exteraless/orbit/OrbitBackupTest.java`

**Interfaces:**
- Produces:
  - constructor `OrbitBackup(Transport transport, int versionCode, String versionName, String deviceName, long maxDataBytes)`; `forAccount` passes `Build.MODEL`
  - `static byte[] pack(JsonObject settings, int schemaVersion, String deviceName)`: no `device` for a null or blank name
  - `Result.deviceName` (null when unknown), `Result.versionName` (null when unknown), `Result.dataBytes` (0 when unknown)
  - `meta()` returns `NEWER_FORMAT` by `envelope_version` and `encryption_scheme`; absent fields count as the current format

- [ ] **Step 1: Write the failing tests.** `copyWith(revision, content)` packs any JSON as the content of a copy.

```java
@Test
public void writesTheDeviceName() throws IOException {
    server.answer(404, NOT_FOUND).answer(200, meta(8));
    backup(1000).save(json("{\"known.a\": true}"), KNOWN, 0, false);
    assertEquals("{\"schema_version\":1,\"device\":{\"name\":\"Pixel 8\"},\"settings\":{\"known.a\":true}}", sentContent(1).toString());
}

@Test
public void readsWhoMadeTheCopy() throws IOException {
    server.answer(200, copyWith(7, "{\"schema_version\": 1, \"device\": {\"name\": \" Galaxy Tab S9 \"}, \"settings\": {}}"));
    assertEquals("Galaxy Tab S9", backup(1000).load().deviceName);
}

@Test
public void acceptsCopiesWithoutAUsableName() throws IOException {
    for (String device : new String[]{"", "\"device\": null,", "\"device\": \"Pixel 8\",", "\"device\": {},",
            "\"device\": {\"name\": 5},", "\"device\": {\"name\": \"  \"},"}) {
        server.answer(200, copyWith(7, "{\"schema_version\": 1, " + device + " \"settings\": {\"known.a\": 1}}"));
        OrbitBackup.Result result = backup(1000).load();
        assertEquals(device, OrbitBackup.Status.OK, result.status);
        assertNull(device, result.deviceName);
        assertTrue(device, result.settings.has("known.a"));
    }
}

@Test
public void cutsAnOverlongName() throws IOException {
    server.answer(200, copyWith(7, "{\"schema_version\": 1, \"device\": {\"name\": \"" + "x".repeat(500) + "\"}, \"settings\": {}}"));
    assertEquals(64, backup(1000).load().deviceName.length());
}

@Test
public void describesTheCopyFromItsMetadata() {
    server.answer(200, "{\"revision\": 7, \"updated_at\": \"2026-12-21T09:41:05Z\", \"data_bytes\": 18234, \"envelope_version\": 1,"
            + " \"encryption_scheme\": \"none\", \"written_by\": {\"version_code\": 10200, \"version_name\": \"1.0.0\"}}");
    OrbitBackup.Result result = backup(1000).meta();
    assertEquals(18234, result.dataBytes);
    assertEquals("1.0.0", result.versionName);
}

@Test
public void recognizesANewerFormatFromTheMetadata() {
    server.answer(200, "{\"revision\": 7, \"envelope_version\": 2, \"encryption_scheme\": \"none\"}")
            .answer(200, "{\"revision\": 7, \"envelope_version\": 1, \"encryption_scheme\": \"argon2id-xchacha20poly1305\"}");
    assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).meta().status);
    assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).meta().status);
}
```

- [ ] **Step 2: Run them.** Expected: compilation fails on `deviceName`.
- [ ] **Step 3: Implement** and update the older tests to the new constructor and `pack`.
- [ ] **Step 4: Run `OrbitBackupTest`.** Expected: PASS.
- [ ] **Step 5: Commit** `Save the device name in the backup`

---

### Task 2: Never over a copy this device hasn't seen

**Files:**
- Modify: `java/app/exteraless/orbit/OrbitBackup.java`
- Test: `test/app/exteraless/orbit/OrbitBackupTest.java`

**Interfaces:**
- Consumes: `Result.deviceName` (Task 1).
- Produces:

```java
/** What this device knows about the copy it wrote or restored last. */
public interface Memory {
    long revision();                // 0 for none
    String sentHash();              // of the last upload attempt, null for none
    void onSending(String hash);    // called before every PUT
}

public Result save(JsonObject local, Predicate<String> known, Memory memory, boolean replace);
/** Metadata; a copy from elsewhere is downloaded in full to learn who made it. */
public Result check(Memory memory);
// Result.own: this device wrote or restored exactly this copy
```

The hash is SHA-256 in hex of the bytes in `envelope.data`. The server returns them unchanged.

- [ ] **Step 1: Write the failing tests.** `Remembered` is a small `Memory` in the test with fields.

```java
@Test
public void asksWhenAnotherDeviceSavedInBetween() throws IOException {
    server.answer(200, copy(8, 1, "{\"known.a\": 1}"));
    assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), false).status);
    assertEquals(1, server.requests.size());
}

@Test
public void aLostRaceAsksInsteadOfOverwriting() throws IOException {
    server.answer(200, copy(7, 1, "{}")).answer(412, MISMATCH).answer(200, copy(8, 1, "{\"known.a\": 1}"));
    assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), false).status);
    assertEquals(3, server.requests.size());
}

@Test
public void recognizesItsOwnUploadAfterALostAnswer() throws IOException {
    Remembered memory = new Remembered(7);
    server.answer(200, copy(7, 1, "{}")).answer(500, "{}");
    assertEquals(OrbitBackup.Status.FAILED, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, memory, false).status);
    JsonObject stored = json(meta(8));
    stored.add("envelope", sent(1));
    server.answer(200, stored.toString()).answer(200, meta(9));
    assertEquals(9, backup(1000).save(json("{\"known.a\": 3}"), KNOWN, memory, false).revision);
    assertEquals("\"8\"", server.requests.get(3).header("If-Match"));
}

@Test
public void takesOverAnIdenticalCopyWithoutAsking() throws IOException {
    server.answer(200, copy(8, 1, "{\"known.a\": 2}")).answer(200, meta(9));
    OrbitBackup.Result result = backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(0), false);
    assertEquals(OrbitBackup.Status.OK, result.status);
    assertEquals(9, result.revision);
    assertEquals("\"8\"", server.requests.get(1).header("If-Match"));
}

@Test
public void writesARestoredCopyUnderItsOwnName() throws IOException {
    server.answer(200, copy(8, 1, "{\"known.a\": 2}")).answer(200, meta(9));
    assertEquals(9, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(8), false).revision);
}

@Test
public void checksItsOwnCopyWithoutDownloadingIt() {
    server.answer(200, meta(7));
    assertTrue(backup(1000).check(new Remembered(7)).own);
    assertEquals(1, server.requests.size());
}

@Test
public void learnsWhoMadeAForeignCopy() throws IOException {
    server.answer(200, meta(8)).answer(200, copyWith(8, "{\"schema_version\": 1, \"device\": {\"name\": \"Galaxy Tab S9\"}, \"settings\": {}}"));
    OrbitBackup.Result result = backup(1000).check(new Remembered(7));
    assertFalse(result.own);
    assertEquals("Galaxy Tab S9", result.deviceName);
}

@Test
public void aForeignCopyIsKnownEvenWhenItsDownloadFails() {
    server.answer(200, meta(8)).answer(500, "{}");
    OrbitBackup.Result result = backup(1000).check(new Remembered(7));
    assertEquals(OrbitBackup.Status.OK, result.status);
    assertFalse(result.own);
    assertNull(result.deviceName);
}
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** In `save`, after the fetch: identical settings are never a question, but only a copy whose hash is `sentHash` skips the `PUT`, so that a restored or foreign one gets a new revision and the other device notices. With different settings, a copy that is neither the remembered revision nor the last sent data is `FOREIGN` unless `replace`. A broken copy stays `FOREIGN` without `replace`. The three retries after a `412` remain for `replace` and for an own copy that is still the current one. `FOREIGN` carries the date and device name.
- [ ] **Step 4: Update the older tests:** `mergesAgainAfterLosingARace` and `givesUpAfterThreeLostRaces` now pass `replace = true`; `doesNotUploadWhatIsAlreadyThere` remembers the hash of the stored copy. Run `OrbitBackupTest`. Expected: PASS.
- [ ] **Step 5: Commit** `Never save over an unseen copy of the settings`

---

### Task 3: What the device remembers, and who saves

**Files:**
- Create: `java/app/exteraless/backup/BackupLead.java`
- Modify: `java/app/exteraless/backup/CloudBackup.java`, `java/app/exteraless/backup/BackupActions.java`, both `strings_oe_general.xml`
- Test: `test/app/exteraless/backup/BackupLeadTest.java`

**Interfaces:**
- Consumes: `Memory`, `check`, `Result.own/deviceName` (Tasks 1, 2).
- Produces: `CloudBackup.lastDevice()` (`String`, null when unknown), `CloudBackup.lastChanged()` (`long` ms, 0 when unknown). `CloudBackup.check` runs `OrbitBackup.check`; `isOwnCopy` is gone, callers use `Result.own`.
- Produces: `CloudBackup.isClaiming()`: the person asked to save from this device, so a copy from elsewhere is a question and not a reason to stop.
- Produces:

```java
final class BackupLead {
    /** Whether auto-save here ends because another device has updated the copy. */
    static boolean stopsHere(boolean autoSave, boolean claiming, OrbitBackup.Status status, boolean own);
}
```

- [ ] **Step 1: Preferences** in `mauve_cloud_backup`: `device_<id>` and `hash_<id>` beside `revision_<id>`, and `changed`, one for the device. A save, a restore and a check that recognized the own copy by its hash all update revision, device and time together. `forget` removes all of them.
- [ ] **Step 2: `onSettingChanged`** writes `changed` for every synced key, also with auto-save off: the conflict card needs it.
- [ ] **Step 3: Run all unit tests, compile.** Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 4: Commit** `Remember which device made the last backup`
- [ ] **Step 5: Write the failing test**

```java
@Test
public void stopsWhenAnotherDeviceSaved() {
    assertTrue(stopsHere(true, false, Status.OK, false));
    assertTrue(stopsHere(true, false, Status.FOREIGN, false));
}

@Test
public void asksInsteadWhileThePersonWantsToSaveHere() {
    assertFalse(stopsHere(true, true, Status.OK, false));
    assertFalse(stopsHere(true, true, Status.FOREIGN, false));
}

@Test
public void keepsSavingOtherwise() {
    assertFalse(stopsHere(true, false, Status.OK, true));
    for (Status status : new Status[]{Status.EMPTY, Status.FAILED, Status.NEWER_FORMAT, Status.TOO_LARGE}) {
        assertFalse(stopsHere(true, false, status, false));
    }
}

@Test
public void hasNothingToStopWithAutoSaveOff() {
    assertFalse(stopsHere(false, false, Status.OK, false));
}
```

- [ ] **Step 6: Run it.** Expected: compilation fails.
- [ ] **Step 7: Implement** `stopsHere` and the preference `claiming`:
  - `setAutoSync(true)` sets `claiming` and `pending`, so a restart after a restore still ends in an upload. `setAutoSync(false)` clears `claiming`; it is also what Not now does.
  - An upload the person started sets `claiming` when the answer is `FOREIGN`. Auto-save never sets it.
  - Remembering a revision, `forget` and a check with `own` clear it. `restore` with auto-save on sets `pending`.
  - After every check and every automatic upload `stopsHere` decides; if it says so, auto-save turns off, the notice is shown and `orbitStateDidChange` is posted. The switch is off afterwards, so the notice can't repeat.
- [ ] **Step 8: The notice** is a bulletin with the title `OEOrbitAutoSaveOff` and `OEOrbitMovedTo`, or `OEOrbitMovedElsewhere` without a name. An automatic upload that meets a foreign copy while `claiming` keeps today's bulletin, once per app start, with `OECloudAutoSyncForeign` reworded: "Orbit has settings from another device. Open Orbit to choose which ones to keep." / «В Orbit есть настройки с другого устройства. Откройте Orbit и выберите, какие оставить.»

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitAutoSaveOff` | Automatic saving is off | Автосохранение выключено |
| `OEOrbitMovedTo` | The backup was updated from %1$s. To save from this device again, turn automatic saving on in Orbit. | Бэкап обновлён с %1$s. Чтобы снова сохранять с этого устройства, включите автосохранение в Orbit. |
| `OEOrbitMovedElsewhere` | The backup was updated from another device. To save from this device again, turn automatic saving on in Orbit. | Бэкап обновлён с другого устройства. Чтобы снова сохранять с этого устройства, включите автосохранение в Orbit. |

- [ ] **Step 9: Run all unit tests, compile.** Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 10: Commit** `Let one device at a time save by itself`

---

### Task 4: One state for the page

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitPageState.java`
- Test: `test/app/exteraless/orbit/ui/OrbitPageStateTest.java`

**Interfaces:**
- Produces:

```java
public enum OrbitPageState {
    OUTDATED, FIRST_LAUNCH, NO_CONNECTION, BACKUP_OFF, CHECKING, NEWER_FORMAT, CONFLICT, SAVED_ELSEWHERE, EMPTY, SAVED;

    /**
     * @param cloud    the last answer about the copy, null while waiting for the first one
     * @param claiming see CloudBackup.isClaiming()
     */
    static OrbitPageState select(boolean belowMinimum, boolean connected, boolean hasConfig,
                                 boolean backupOn, OrbitBackup.Status cloud, boolean own, boolean claiming);
}
```

- [ ] **Step 1: Write the failing test:** one method per row of the spec's table, plus the order.

```java
@Test
public void followsTheSpecTable() {
    assertEquals(OUTDATED, select(true, true, true, true, Status.OK, true, false));
    assertEquals(FIRST_LAUNCH, select(false, false, true, true, null, false, false));
    assertEquals(NO_CONNECTION, select(false, true, false, false, null, false, false));
    assertEquals(NO_CONNECTION, select(false, true, true, true, Status.FAILED, false, false));
    assertEquals(BACKUP_OFF, select(false, true, true, false, null, false, false));
    assertEquals(CHECKING, select(false, true, true, true, null, false, false));
    assertEquals(NEWER_FORMAT, select(false, true, true, true, Status.NEWER_FORMAT, false, false));
    assertEquals(CONFLICT, select(false, true, true, true, Status.OK, false, true));
    assertEquals(CONFLICT, select(false, true, true, true, Status.FOREIGN, false, true));
    assertEquals(SAVED_ELSEWHERE, select(false, true, true, true, Status.OK, false, false));
    assertEquals(SAVED_ELSEWHERE, select(false, true, true, true, Status.FOREIGN, false, false));
    assertEquals(EMPTY, select(false, true, true, true, Status.EMPTY, false, false));
    assertEquals(SAVED, select(false, true, true, true, Status.OK, true, false));
}

@Test
public void theFirstMatchWins() {
    assertEquals(OUTDATED, select(true, false, true, false, null, false, false));
    assertEquals(FIRST_LAUNCH, select(false, false, false, false, Status.FAILED, false, false));
    assertEquals(BACKUP_OFF, select(false, true, true, false, Status.OK, true, false));
}
```

- [ ] **Step 2: Run it.** Expected: compilation fails.
- [ ] **Step 3: Implement.** A failed check made before the backup was switched off must not hide `BACKUP_OFF`: the page drops its last answer when the config changes.
- [ ] **Step 4: Run it.** Expected: PASS.
- [ ] **Step 5: Commit** `Decide what the Orbit page shows`

---

### Task 5: The backup card

**Files:**
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`, `java/app/exteraless/orbit/ui/OrbitHeroView.java`
- Create: `java/app/exteraless/orbit/ui/OrbitButtonsCell.java`

**Interfaces:**
- Consumes: `OrbitPageState.select` (Task 4), `BackupActions` (plan 2), `CloudBackup.lastDevice/lastSynced/lastChanged/isClaiming` (Task 3).
- Produces: `OrbitButtonsCell` with one or two 48dp buttons: `setPrimary(CharSequence, int icon, Runnable)`, `setSecondary(CharSequence, int icon, Runnable)`, `setEnabled(boolean primary, boolean secondary)`; `OrbitActivity.updateState()`.

- [ ] **Step 1: Checking.** The page checks when it is opened, on `orbitStateDidChange` and `orbitConfigDidLoad`, on Refresh and Try again; opening it again within 30 seconds reuses the answer. `CHECKING` is shown only before the first answer, later checks keep the card. Each check has a number; an answer with an old number, or for another account, is dropped.

- [ ] **Step 2: The card** per state. Buttons: Saved and Saved elsewhere have Save now (`filled`) and Restore; Empty has Save now; Conflict has `OEOrbitUseCloud` and `OEOrbitUseLocal`, and a `OEOrbitNotNow` row under the card; No connection has Try again; Newer format and Outdated have Get the update (`SupportedVersions.openRelease`); the rest have none. The Save automatically row is under the card in Saved, Saved elsewhere, Empty, Checking and No connection; in Saved elsewhere its subtitle is `OEOrbitAutoSaveHere`.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitSaved` | Settings saved | Настройки сохранены |
| `OEOrbitSavedFrom` | %1$s from %2$s | %1$s, %2$s |
| `OEOrbitKeptIn` | Kept in the account of %1$s | Хранится в аккаунте %1$s |
| `OEOrbitEmpty` | No backup yet | Бэкапа пока нет |
| `OEOrbitEmptyText` | Save your settings to restore them on any device with this account. | Сохраните настройки, чтобы восстановить их на любом устройстве с этим аккаунтом. |
| `OEOrbitChecking` | Checking your backup… | Проверяем бэкап… |
| `OEOrbitBackupOff` | Cloud backup is off for now | Облачный бэкап пока выключен |
| `OEOrbitBackupOffText` | Your settings stay on this device, and your backup stays in Orbit. | Настройки остаются на этом устройстве, а бэкап в Orbit. |
| `OEOrbitNewer` | This backup needs a newer mauve | Для этого бэкапа нужен mauve новее |
| `OEOrbitNewerText` | It was made by a newer version. Nothing is saved over it until you update. | Он сделан более новой версией. Пока вы не обновитесь, он останется нетронутым. |
| `OEOrbitConflict` | Which settings to keep? | Какие настройки оставить? |
| `OEOrbitConflictText` | The backup in Orbit was made on another device. Nothing is overwritten until you choose. | Бэкап в Orbit сделан на другом устройстве. Пока вы не выберете, ничего не изменится. |
| `OEOrbitUseCloud` | From Orbit | Из Orbit |
| `OEOrbitUseLocal` | From this device | С этого устройства |
| `OEOrbitNotNow` | Not now | Не сейчас |
| `OEOrbitAutoSaveHere` | Turn on to save from this device | Включите, чтобы сохранять с этого устройства |
| `OEOrbitLastSaved` | Last saved %1$s. | Последнее сохранение: %1$s. |
| `OEOrbitChangesWait` | New changes wait on this device until Orbit is back. | Новые изменения подождут на этом устройстве, пока Orbit не вернётся. |
| `OEOrbitNoConnection` | No connection | Нет связи |
| `OEOrbitTryAgain` | Try again | Повторить |
| `OEOrbitOutdated` | Update mauve | Обновите mauve |
| `OEOrbitOutdatedText` | Mauve %1$s is too old for Orbit. You need version %2$s or newer. | Mauve %1$s слишком старый для Orbit. Нужна версия %2$s или новее. |
| `OEOrbitUpdateNeeded` | Update needed | Нужно обновление |
| `OEOrbitGetUpdate` | Get the update | Обновить mauve |
| `OEOrbitSaveNow` | Save now | Сохранить |
| `OEOrbitRestore` | Restore | Восстановить |
| `OEOrbitSaving` | Saving… | Сохранение… |

`OEOrbitChangesWait` is shown only with auto-save on. `OEOrbitUnreachable` from plan 1 is the No connection title. While saving or restoring the title is `OEOrbitSaving` or `OECloudRestoring` and both buttons are disabled.

- [ ] **Step 3: Auto-save switch.** Turning it on, and `BackupStep.ASK` after Connect, call `setAutoSync(true)` and then `upload(false)`: an own or identical copy is saved, `FOREIGN` turns the card into Conflict. Save now does the same without the switch. Not now calls `setAutoSync(false)` and leaves the copy alone; `askWhatToKeep` stays for the old Cloud screen only and goes with it in plan 4. Tapping the hero opens the old Cloud screen until plan 4.

- [ ] **Step 4: Device check.** Expected:
  - Save now: "Saving…", then "Today at … from <model>".
  - Second install or a cleared `mauve_cloud_backup` file: Saved elsewhere with the device name. Save now or the switch: Conflict; From this device asks nothing more and saves; From Orbit asks and restarts the app.
  - Conflict with auto-save on, then a settings change and 60 seconds: the copy in Orbit keeps its revision. After an app restart the question is still there; Not now shows Saved elsewhere with the switch off.
  - Auto-save on two devices: a change on the second one, then opening Orbit on the first: one notice, the switch is off, the card names the second device and asks nothing. The same without opening Orbit, by a settings change and 60 seconds.
  - Connect with auto-save on, then From Orbit: within about a minute after the restart, without any change, the copy has a new revision and this device's name.
  - Backup account A, page of account B: "Kept in the account of A".
  - Switching the backup account during a check on a slow network: no flash of the other account's copy.
  - `max_data_bytes` lowered on a test server: bulletin `OECloudTooLarge`, the card doesn't change.

- [ ] **Step 5: Commit** `Show the state of the backup on the Orbit page`

---

### Task 6: Mark, badge and Coming soon

**Files:**
- Create: `java/app/exteraless/badges/OwnBadge.java`, `java/app/exteraless/orbit/ui/OrbitChipsCell.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`, `java/app/exteraless/orbit/OrbitAccounts.java` (`forget`)

**Interfaces:**
- Produces: `OwnBadge.lastKnown(long userId)` (`BadgeDTO` or null), `OwnBadge.refresh(long userId)`, `OwnBadge.forget(long userId)`; preference file `mauve_own_badge`.

- [ ] **Step 1: Own badge.** `refresh` looks up the one id with `OrbitLookup.load`, only for a connected account with badges on, independent of whether the person wants to see other people's badges. It posts `orbitStateDidChange` when the answer changed. An answer without a badge clears the stored one; a failed request leaves it.

- [ ] **Step 2: "How others see you"**, for connected accounts. Mark row: `msg_exteraless_seal`, subtitle, switch over `OpenExteraConfig.showClientMark` and `ClientMarkSync.onSwitchChanged()`. Badge row only when `lastKnown` isn't null: `BadgeDTO.getText()` on the right, cut at the end, at most half the row. A switched-off module (`ClientMarkSync.isAvailable()`, badges feature) hides its row, and the header goes when both are hidden.

- [ ] **Step 3: "Coming soon":** a card of chips, not clickable: Backup encryption, Updates through Orbit, Crash reports, Verified plugins, Sticker sync. In First launch and Outdated it isn't shown.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitHowOthers` | How others see you | Как вас видят другие |
| `OEOrbitMarkInfo` | Others see that you use mauve | Другие видят, что вы пользуетесь mauve |
| `OEOrbitMarkInfoAll` | Others see that you use mauve, for all connected accounts | Другие видят, что вы пользуетесь mauve, для всех подключённых аккаунтов |
| `OEOrbitBadge` | Badge | Бейдж |
| `OEOrbitBadgeInfo` | Shown next to your name | Виден рядом с вашим именем |
| `OEOrbitComingSoon` | Coming soon | Скоро |
| `OEOrbitSoonEncryption` | Backup encryption | Шифрование бэкапа |
| `OEOrbitSoonUpdates` | Updates through Orbit | Обновления через Orbit |
| `OEOrbitSoonCrashes` | Crash reports | Отчёты о сбоях |
| `OEOrbitSoonPlugins` | Verified plugins | Проверенные плагины |
| `OEOrbitSoonStickers` | Sticker sync | Синхронизация стикеров |

- [ ] **Step 4: Device check.** Expected: the switch here and in General stay in step; two connected accounts change the subtitle; an account without a badge has no Badge row; turning the mark module off on a test server hides the row without closing the page.

- [ ] **Step 5: Commit** `Show the own badge and mark on the Orbit page` and `List what is coming to Orbit`

---

### Task 7: The contract and the changelog

**Files:**
- Modify: `docs/api-v1.md` in the Orbit server repository; `CHANGELOG.md` here

- [ ] **Step 1: Contract**, on a new branch from `dev` in the server repository, one commit, docs only, not pushed:
  - "Settings inside `data`": `device` in the example and a table row: "Optional. `name` is the model of the device that wrote the copy, at most 64 characters. Clients show it and must accept a copy without it. Never the name the user gave the device".
  - "Client sync rules", Uploading: a client writes over the copy only if it wrote or restored that copy last, or the user chose to replace it. `412` means reading the copy again under the same rule, not merging over it. When automatic saving meets a copy from another device, it turns off on this client until the user turns it on again.
  - "Client sync rules", Turning backup on and Restoring: a client that saves automatically writes the copy once after restoring it, so the device that saved before notices.
  - "Client token lifecycle": log in when the user connects the account, not when a feature first needs a token.
  - "Client mark": on by default from the moment of connecting.
  - "Deleting user data": after `204` the account is not connected anymore; the switch itself stays.
- [ ] **Step 2: Commit** there: `Describe the device name and connecting in the contract`
- [ ] **Step 3: Changelog**, in the Cloud backup entry: "The Orbit page shows when and on which device the last copy was made. One device saves automatically at a time: when another one updates the copy, saving turns off here and mauve tells you".
- [ ] **Step 4: Run all unit tests.** Expected: PASS.
- [ ] **Step 5: Commit** `Mention the backup device in the changelog`
