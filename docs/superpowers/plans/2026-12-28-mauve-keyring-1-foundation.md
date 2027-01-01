# Mauve Keyring 1: Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keyring has a place in the app: a tab to pick, a row in Mauve Services, an empty page, all texts and icons, and the shared classes the other stages build on.

**Architecture:** The shared names of the overview become real classes. `Keyring` keeps modes, pause and the slider in plain fields for now and knows no phrases; stage 6 replaces that. The tab and the row follow Aether's ones step by step.

**Tech Stack:** Java 17, Kotlin (one config key), Gson, vector drawables, JUnit 4.

**Spec:** both spec files; here above all "Where it lives" and the visual spec's "Icons" and "Texts".

**Look:** boards `Main` (tab icon), `About` (logo).

**Before:** nothing. **Next:** stages 2, 3, 4 and 5, in any order.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`.

## Review Focus

- Someone picked Contacts, Orbit, Aether or Hidden long ago: after the update nothing moves. (Task 5)
- Settings from a backup made before Keyring: the pick of the backup wins. (Task 5)
- A phrase typed on a phone in decomposed Unicode, with a space the keyboard added. (Task 2)
- The phone dies in the middle of writing a file: the old content is still there. (Task 2)
- A Russian plural without its English pair is dropped by the build. (Task 3)

---

### Task 1: Shared names

**Files:**
- Create in `keyring/`: `KeyringMode.java`, `KeyringConfirm.java`, `KeyringProtection.java`, `KeyringWarning.java`, `KeyringEntry.java`, `KeyringSnapshot.java`, `KeyringClock.java`, `Keyring.java`
- Modify: `tg/messenger/NotificationCenter.java` (after `aetherStateDidChange`, ~423)
- Test: `test/keyring/KeyringSnapshotTest.java`

**Interfaces:** as in the overview. `Keyring.snapshot(account)` lists the activated accounts in the order of the account list, the given one as `current`, with `saved = false`.

- [x] **Step 1: Write the failing test** `hasPhrasesLooksAtEveryAccount`: false when nobody has one; true when only one of `others` has.
- [x] **Step 2: Run it.** Expected: compilation fails.
- [x] **Step 3: Implement.** Every setter of `Keyring` posts `keyringDidChange` on the UI thread, also when called from another one.
- [x] **Step 4: Run it.** Expected: PASS.
- [x] **Step 5: Commit** `Add the shared classes of Keyring`

### Task 2: The phrase and the file

**Files:**
- Create: `keyring/KeyringPhrase.java`, `keyring/KeyringFile.java`
- Test: `test/keyring/KeyringPhraseTest.java`, `test/keyring/KeyringFileTest.java`

- [x] **Step 1: Write the failing tests of the phrase.** The first line is the frozen example of Aether (`internal/archivekey/testdata/vectors.json`).

```java
@Test public void hasTheFormOfAether() {
    assertEquals("Ёлка и café", KeyringPhrase.of("\u00a0Е\u0308лка и cafe\u0301 ").toText());
}
@Test public void keepsCaseAndSpacesInside()   // "  Quiet  Harbor " -> "Quiet  Harbor"
@Test public void cutsOnlyUnicodeWhiteSpace() {
    assertEquals("a", KeyringPhrase.of("\u0085\u2003a\u3000").toText());
    assertEquals("a\u200b", KeyringPhrase.of("a\u200b").toText());     // not White_Space
    assertEquals("\u001ca", KeyringPhrase.of("\u001ca").toText());     // isWhitespace() says yes, Unicode no
}
@Test public void refusesEmptyAndTooLong() {
    assertEquals(Problem.EMPTY, KeyringPhrase.check(" \u3000\n"));
    assertEquals(Problem.NONE, KeyringPhrase.check("я".repeat(512)));  // 1024 bytes
    assertEquals(Problem.TOO_LONG, KeyringPhrase.check("я".repeat(512) + "a"));
    assertNull(KeyringPhrase.of(""));
}
@Test public void closingWipes()               // bytes() taken before close() are all zero after; toText() then throws
@Test public void doesNotTellItselfInToString()
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** White space is exactly U+0009–000D, 0020, 0085, 00A0, 1680, 2000–200A, 2028, 2029, 202F, 205F, 3000. Cut first, then NFC. `PhraseKey` of private chats lowers the case, so don't use it.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Write the failing tests of the file:** `readsWhatWasWritten`; `isNullBeforeTheFirstWrite`; `aFailedCheckKeepsTheOldFile` (the check throws, `read()` gives the old data, no temporary file is left); `aLeftTemporaryFileIsIgnored`; `aBrokenFileIsAnIOException`; `makesItsDirectory`.
- [x] **Step 6: Implement:** temporary file next to it, `flush`, `getFD().sync()`, read back, `check`, rename. Run. Expected: PASS.
- [x] **Step 7: Commit** twice: `Add the form of an archive phrase`, `Add a file that is never half written`

### Task 3: Texts

**Files:**
- Create: `res/values/strings_oe_keyring.xml`, `res/values-ru-rRU/strings_oe_keyring.xml`
- Test: `test/keyring/KeyringStringsTest.java`

- [x] **Step 1: Write the failing test,** which reads both XML files: the same keys in both; the same placeholders in every pair; all five forms for `OEKeyringPhrases` and `OEKeyringCloses`.
- [x] **Step 2: Add every text** of the visual spec's "Texts", word for word, in the order of its tables. Escape apostrophes. The Russian forms of the plurals, in the order one, two, few, many, other: «фраза, фразы, фразы, фраз, фразы», «секунду, секунды, секунды, секунд, секунды».
- [x] **Step 3: Run it.** Expected: PASS.
- [x] **Step 4: Commit** `Add the texts of Keyring`

### Task 4: Icons

**Files:**
- Create in `res/drawable/`: every new drawable of the visual spec's "Icons"

- [x] **Step 1: Create them** from the paths on the boards: 24 × 24, stroke 1.7, round caps and joins, black, tinted by the app. `keyring_logo` is 72 × 72 with its own colors. In `tabs_keyring_active_24` the arrows are cut out of the head, so any background shows through.
- [x] **Step 2: Compile.** Expected: BUILD SUCCESSFUL.
- [x] **Step 3: Commit** `Add the icons of Keyring`

### Task 5: The second tab

**Files:**
- Modify: `java/app/exteraless/appearance/SecondTab.java`; `TMessagesProj/src/main/kotlin/app/exteraless/appearance/AppearanceConfig.kt` (~605); `tg/ui/MainTabsActivity.java` (147, 159, 542, 558, 560, 732–742, 1164, 1643, 1944); `tg/ui/Components/glass/GlassTabView.java` (~725); `java/app/exteraless/settings/OpenExteraAppNavigationActivity.java` (584, 596); `java/tw/nekomimi/nekogram/helpers/SettingsBackupHelper.java` (306)
- Create: `keyring/ui/KeyringActivity.java`, an empty `ServiceListActivity` with the title `OEKeyring`
- Test: `test/appearance/SecondTabTest.java`

**Interfaces:**
- Produces: `SecondTab.KEYRING`; `AppearanceConfig.keyringTab`, key `OEAppearanceKeyringTab`, false by default; `SecondTab.replacesKeyring(JsonObject backup)`; `KeyringActivity(Bundle args)` with `hasMainTabs`; `resolve(feedShown, hidden, keyringPreferred, keyringConfigured, aetherPreferred, aetherConfigured, orbitPreferred, orbitConfigured)`
- `choose(KEYRING)` sets its key and leaves the others alone, so a build without Keyring falls back to the pick before. Every other tab clears it. `choose(NONE)` touches none.

- [x] **Step 1: Write the failing tests.** The old ones get `false, true` for Keyring and keep their answers. New: `keyringTakesThePlaceWhenChosen`; `withoutKeyringThePreviousChoiceIsBack` (Aether, then Orbit, then Contacts); `feedAndHiddenWinOverKeyring`; `aBackupWithoutTheKeyDropsKeyring`.
- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement,** following every place that names `AETHER`: `INDEX_KEYRING = 8`, after Aether in the display order; the menus of a long press get "Show Keyring in this tab"; the setting lists Keyring after Aether.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Let Keyring take the second tab`

### Task 6: Mauve Services and search

**Files:**
- Modify: `java/app/exteraless/settings/OpenExteraSettingsActivity.java` (50, 81–87, 119–132, 256, 313, 433); `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java` (86, 168, 225, 344, 590, 616)
- Move: `java/app/exteraless/orbit/ui/OrbitChipsCell.java` to `java/app/exteraless/services/ui/ServiceChipsCell.java`

- [x] **Step 1: The row** after Aether: `tabs_keyring_24`, `OEKeyringName`, `OEKeyringServiceInfo`. Its value is `OEKeyringPaused` when paused, else the number of phrases, else `OEKeyringNotSetUp`. It follows `keyringDidChange`.
- [x] **Step 2: Links and search:** `keyring` opens the page and counts as switched off when `Keyring.isAvailable()` is false.
- [x] **Step 3: Move the chips cell** with `git mv` and a rename, no other change.
- [x] **Step 4: Compile and run** `--tests 'app.exteraless.*'`. Expected: PASS.
- [x] **Step 5: Commit** twice: `Add Keyring to Mauve Services`, `Share the chips of Orbit with other services`

### Task 7: Look at it

- [x] **Step 1, on a device:** the bar is as before the update; Keyring can be picked in the menus and in the setting at once; both icons at 200% next to the board; titles hidden, compact and iOS-style bars. Without a device, list it in the report.

Checked on 2027-01-01 in stage 5: an update from 10410 with Contacts, Orbit, Aether and the hidden tab; the import of a backup made before Keyring; the row, the links, the search and the chips of Orbit.
