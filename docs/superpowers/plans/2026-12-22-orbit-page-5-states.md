# Orbit Page 5: States and Polish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** No connection, Conflict and Outdated look like the mockups, switched-off modules leave no holes, and the page holds up in every theme, size and bar style.

**Architecture:** Which rows a state shows moves into a pure function, so the combinations are covered by tests. `OrbitHeroView` gets two more looks. The rest is a checklist run on a device, where each defect is fixed in its own commit.

**Tech Stack:** Java 17, Telegram custom views, JUnit 4, Waydroid and one real phone.

**Spec:** `docs/superpowers/specs/2026-12-22-orbit-page-design.md`, sections Main screen, Plans 5. Mockups: `StateOffline`, `StateConflict`, `StateOutdated`.

**Before:** `2026-12-22-orbit-page-4-nested-screens.md`

## Global Constraints

- Branch `claude/orbit-page`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why.
- English and Russian strings land together in `strings_oe_orbit.xml`.
- Colors come from the theme, including the grays of the muted look. No hex values from the mockups.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `test/` is `TMessagesProj/src/test/java/`.
- Unit tests: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk` on Waydroid.
- States that need another server answer are checked against a local Orbit server: `MAUVE_ORBIT_URL` in `local.properties`, minimum version and modules in that server's config. Never on the production server.

## Review Focus

- Connected, but no config is stored: the mark and badge still show their last known values instead of vanishing. (Task 1)
- A module goes off while its nested screen is open: the screen explains it, no crash and no dead switch. (Task 4)
- The page is refreshed from No connection to Saved: the card changes in place, the list doesn't jump. (Task 4)
- A 40-character name, a long device code and Russian texts at the largest font size: nothing is cut in the card, buttons grow or wrap. (Task 5)
- "Use this" is tapped twice quickly: one operation runs. (Task 2)

---

### Task 1: Rows by state

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitPageRows.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`
- Test: `test/app/exteraless/orbit/ui/OrbitPageRowsTest.java`

**Interfaces:**
- Consumes: `OrbitPageState` (plan 3).
- Produces:

```java
final class OrbitPageRows {
    enum Row { AUTO_SAVE, NOT_NOW, MARK_SWITCH, MARK_VALUE, BADGE, COMING_SOON, MY_DATA, MY_DATA_DISABLED, WHAT_YOU_GET, OFF_UNTIL_UPDATE }

    /** @param marksOn false only when a loaded config has the module or feature off; the same for badges */
    static EnumSet<Row> select(OrbitPageState state, boolean marksOn, boolean badgesOn, boolean hasBadge);
}
```

- [ ] **Step 1: Write the failing test**

```java
@Test
public void everydayStates() {
    assertEquals(EnumSet.of(AUTO_SAVE, MARK_SWITCH, BADGE, COMING_SOON, MY_DATA), select(SAVED, true, true, true));
    assertEquals(select(SAVED, true, true, true), select(SAVED_ELSEWHERE, true, true, true));
    assertEquals(EnumSet.of(AUTO_SAVE, MARK_SWITCH, COMING_SOON, MY_DATA), select(EMPTY, true, true, false));
    assertEquals(EnumSet.of(MARK_SWITCH, BADGE, COMING_SOON, MY_DATA), select(BACKUP_OFF, true, true, true));
}

@Test
public void autoSaveWaitsForAChoice() {
    assertEquals(EnumSet.of(NOT_NOW, MARK_SWITCH, BADGE, COMING_SOON, MY_DATA), select(CONFLICT, true, true, true));
    assertFalse(select(NEWER_FORMAT, true, true, true).contains(AUTO_SAVE));
}

@Test
public void withoutAConnectionTheMarkIsOnlyShown() {
    assertEquals(EnumSet.of(AUTO_SAVE, MARK_VALUE, BADGE, COMING_SOON, MY_DATA_DISABLED), select(NO_CONNECTION, true, true, true));
}

@Test
public void switchedOffModulesHideTheirRows() {
    assertEquals(EnumSet.of(AUTO_SAVE, COMING_SOON, MY_DATA), select(SAVED, false, false, true));
}

@Test
public void statesWithTheirOwnList() {
    assertEquals(EnumSet.of(WHAT_YOU_GET), select(FIRST_LAUNCH, true, true, false));
    assertEquals(EnumSet.of(OFF_UNTIL_UPDATE), select(OUTDATED, true, true, true));
}
```

- [ ] **Step 2: Run it.** Expected: compilation fails.
- [ ] **Step 3: Implement** and let `OrbitActivity` build its list from it. Without a stored config both flags are `true`: unknown isn't off. In "What you get" the rows of switched-off modules are left out as well.
- [ ] **Step 4: Run it.** Expected: PASS.
- [ ] **Step 5: Commit** `Choose the rows of the Orbit page by state`

---

### Task 2: Conflict

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitChoiceCell.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitHeroView.java`, `java/app/exteraless/orbit/ui/OrbitActivity.java`

**Interfaces:**
- Consumes: `Result.deviceName/updatedAt`, `CloudBackup.lastChanged()` (plan 3), `BackupActions` (plan 2).
- Produces: `OrbitHeroView.Look.ATTENTION`, `OrbitHeroView.setIcon(int res)`; `OrbitChoiceCell.setCloud(String device, long date)`, `setLocal(String device, long date)`, `setListeners(Runnable useCloud, Runnable useLocal)`.

- [ ] **Step 1: Hero look `ATTENTION`:** solid inner ring, the cloud circle on the card color with a 2dp accent border and a red 20dp "!" at its top right corner. Card height 296dp minimum.
- [ ] **Step 2: Two equal columns** in place of the two buttons: icon 26dp (cloud, phone), title, device, date, a 48dp button in the 12% accent color. A missing device or date drops its line; both columns keep the button on one level. Below: the note, its second sentence only with auto-save on, then the Not now row from plan 3, which isn't in the mockup.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitInCloud` | In Orbit | В Orbit |
| `OEOrbitOnDevice` | On this device | На этом устройстве |
| `OEOrbitUseThis` | Use this | Выбрать |
| `OEOrbitConflictNote` | The other copy will be replaced and can't be brought back. | Другая копия будет заменена, вернуть её нельзя. |
| `OEOrbitConflictPaused` | Automatic saving is paused until you choose. | Автосохранение остановлено, пока вы не выберете. |

`OEOrbitUseCloud` and `OEOrbitUseLocal` from plan 3 become the buttons' content descriptions for TalkBack.

- [ ] **Step 3: Behavior:** the copy in Orbit asks first, then restarts the app; this device's copy saves right away. Both buttons and Not now are disabled while either runs.
- [ ] **Step 4: Device check** against the mockup in light and dark, with and without device names. Double tap on "Use this": one `PUT` in the server log.
- [ ] **Step 5: Commit** `Lay out the choice between two backups`

---

### Task 3: No connection and Outdated

**Files:**
- Modify: `java/app/exteraless/orbit/ui/OrbitHeroView.java`, `java/app/exteraless/orbit/ui/OrbitActivity.java`

**Interfaces:**
- Consumes: `OrbitPageRows` (Task 1), `setIcon` (Task 2).
- Produces: `OrbitHeroView.Look.MUTED`.

- [ ] **Step 1: Hero look `MUTED`:** both rings dashed and gray, gray circles and corner, muted icons. No connection has a crossed-out cloud, Outdated a download arrow.
- [ ] **Step 2: No connection:** buttons Try again (filled) and Restore (disabled); auto-save subtitle `OEOrbitAutoSaveWaits`; the mark row shows On or Off instead of a switch; My data is disabled. Try again shows the app's button spinner and stays for at least 400ms, so a quick failure is still seen as an attempt.
- [ ] **Step 3: Outdated:** button Get the update, note `OEOrbitOutdatedNote`, header `OEOrbitOffUntilUpdate` with three muted rows: Cloud backup, mauve mark, Badges. The menu has no Disconnect.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitAutoSaveWaits` | Continues once Orbit is back | Продолжится, когда Orbit вернётся |
| `OEOrbitMarkStill` | Still visible to others | Другие всё ещё её видят |
| `OEOrbitMarkHidden` | Others don't see it | Другие её не видят |
| `OEOrbitBadgeLast` | Showing the last known one | Показан последний известный |
| `OEOrbitDataNeeds` | Needs a connection to Orbit | Нужна связь с Orbit |
| `OEOrbitOutdatedNote` | Your last backup stays in Orbit. Chats and everything else in mauve work as usual. | Последний бэкап остаётся в Orbit. Чаты и всё остальное в mauve работают как обычно. |
| `OEOrbitOffUntilUpdate` | Off until you update | Выключено до обновления |

- [ ] **Step 4: Device check** against both mockups: airplane mode with a saved copy, with no copy yet, and with auto-save off; a local server with the minimum version above this build.
- [ ] **Step 5: Commit** `Show when Orbit can't be reached` and `Show when mauve is too old for Orbit`

---

### Task 4: Changes while the page is open

**Files:**
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`, `java/app/exteraless/orbit/ui/OrbitBackupActivity.java`, `java/app/exteraless/orbit/ui/OrbitMarkActivity.java`, `java/app/exteraless/orbit/ui/OrbitDataActivity.java`

- [ ] **Step 1: The page** updates through `UniversalAdapter.update(true)` with stable item ids, so rows fade in and out and the scroll position stays. The card changes its texts with the app's usual fade.
- [ ] **Step 2: Nested screens** follow `orbitConfigDidLoad` and `orbitStateDidChange`: Cloud Backup shows the titles of plan 3 for the states without a copy and hides what it can't do; Mark and Badge hides the sections of switched-off modules; My Data closes when its account isn't connected anymore.
- [ ] **Step 3: Device check** with a local server: switch each module off and on again while the page and each nested screen is open, then Refresh. Expected: no crash, no empty section headers, the tab stays where it is. Stop the server: same.
- [ ] **Step 4: Commit** `Keep Orbit screens in step with the server`

---

### Task 5: The checklist

**Files:** whatever the findings need; one commit per fix, message by the fix.

- [ ] **Step 1: Go through the page and the three nested screens** in First launch, Saved, Saved elsewhere, No connection, Conflict and Outdated:

| What | Variants |
|------|----------|
| Theme | light, dark, AMOLED, Material You, a custom accent that is nearly white |
| Bottom bar | regular, iOS style, compact without titles, hidden bar with the drawer |
| Card style | Material 3 rounded sections on and off, smallest and largest section radius |
| Screen | phone, landscape, tablet with two columns, 320dp wide |
| Text | Russian, largest system font, a 40-character name, `SM-X710` as the device |
| Direction | Arabic: the hero is mirrored, digits and dates read correctly |
| Player | mini player over the tab: the last row isn't covered |
| TalkBack | every icon-only control has a name, the hero reads as title and date |

Expected: nothing cut or overlapping, contrast at least 4.5:1 for texts, taps of at least 48dp.

- [ ] **Step 2: Show the owner** screenshots of the five states in light and dark, next to the mockups. Expected: approval or a list of corrections.

- [ ] **Step 3: Russian texts:** read all `OEOrbit*` strings in place on the device. Same terms everywhere: Orbit, метка, бейдж, бэкап.

- [ ] **Step 4: Full pass of the main scenario** on a real phone and Waydroid with one account: fresh install, Connect with auto-save on, change a setting on the phone, wait 60 seconds, Connect on Waydroid with auto-save on and pick From this device, open Orbit on the phone (one notice, switch off), turn the switch on there and pick From Orbit, change a setting, open Orbit on Waydroid (now it stops there), Disconnect, Delete all my data.

- [ ] **Step 5: Final checks.** Run all unit tests, `python3 -m pytest tests/ -q` and a release build with R8. Expected: PASS and BUILD SUCCESSFUL. Read `[Unreleased]` in `CHANGELOG.md` as a user would: one entry per change, no leftovers of the Cloud screen.

- [ ] **Step 6: Commit** `Polish the texts of the Orbit page`, if Steps 3 and 5 changed anything.
