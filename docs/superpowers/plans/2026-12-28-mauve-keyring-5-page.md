# Mauve Keyring 5: Page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Keyring page in every state, the entry history and About look like the canvas. Modes, pause and the slider work; buttons that need a phrase do nothing yet.

**Architecture:** What a state shows is data: `KeyringPageRows.of(snapshot)` picks the hero, the buttons and the groups, and is tested without Android. The views draw it. Everything comes from `Keyring.snapshot`, so later stages change the data and not the page.

**Tech Stack:** Java 17, `ServiceListActivity`, `UniversalRecyclerView`, `Canvas`, JUnit 4.

**Spec:** "Accounts and modes" of the design spec; "Principles" to "Pushed screens" of the visual spec.

**Look:** boards `Main`, `Paused`, `CurrentEmpty`, `Rejected`, `Empty`, `NoLock`, `Menu`, `History`, `About`, `AboutMaster`. **If you can't open the canvas, stop and ask for it.**

**Before:** `…-1-foundation.md`. **Next:** `…-6-protection.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`. Also:

- The page never asks what kind of screen lock there is and never opens the vault. It draws a snapshot.
- Compare each finished screen with its board side by side and list the differences in the report.

## Review Focus

- One account on the phone: no "Other accounts", and no second or third key. (Task 1)
- The page is a tab, the account is switched by a swipe: it shows the other account at once. (Task 4)
- Russian, the largest font, 320 wide: the mode picker and the buttons stay readable and in reach. (Tasks 3, 6)
- The theme changes while the page is open, by itself at night too: every blended color follows. (Tasks 2, 3)
- Midnight passes with the history open, or the phone uses a 12-hour clock. (Task 5)

---

### Task 1: What a state shows

**Files:**
- Create: `keyring/ui/KeyringPageRows.java`
- Test: `test/keyring/ui/KeyringPageRowsTest.java`

**Interfaces:**

```java
/** Which parts of the page a snapshot needs. */
record KeyringPageRows(Hero hero, Buttons buttons, boolean modes, boolean modesEnabled, boolean rejectedNote,
                       boolean pitch, boolean others, boolean confirmation, boolean pause, boolean history,
                       KeyringWarning warning, boolean secondKey, boolean thirdKey) {
    enum Hero { SAVED, PAUSED, NO_PHRASE, REJECTED, EMPTY, PROTECT_FIRST }
    enum Buttons { SHOW_AND_REPLACE, SHOW_AND_NEW, ADD, ADD_OFF }
    static KeyringPageRows of(KeyringSnapshot snapshot);
}
```

- PAUSED wins over SAVED and REJECTED, but not over a missing phrase. PROTECT_FIRST and ADD_OFF belong to `NO_SCREEN_LOCK` and `LOCK_REMOVED`; with `SAVE_AGAIN` the card is there and Add works.

- [ ] **Step 1: Write the failing tests:** one for each of the six boards that checks every field; `oneAccountHasNoOthers`; `theSecondKeyIsAnotherSavedAccount`; `theThirdKeyIsAnAccountWithoutAPhrase`; `saveAgainLetsAdd`; `pausedWithoutAPhraseIsNoPhrase`.
- [ ] **Step 2: Run, implement, run.** Expected: FAIL, then PASS.
- [ ] **Step 3: Commit** `Decide what the Keyring page shows`

### Task 2: The hero

**Files:**
- Create: `keyring/ui/KeyringHeroView.java`, `keyring/ui/KeyringColors.java`
- Test: `test/keyring/ui/KeyringColorsTest.java`

**Interfaces:** `KeyringHeroView.set(KeyringPageRows rows, KeyringSnapshot.Account current, KeyringSnapshot.Account second, boolean animated)`; `KeyringColors` has the blends of the visual spec's table "Colors" as static functions of plain colors.

- [ ] **Step 1: Test and write the blends.** Commit with the view.
- [ ] **Step 2: Draw the keys** by the table "Geometry" and the paths of the boards, scaled as one field of 388 × 280 at the end of the row. `OrbitHeroView` shows how to clip, how to lay out the texts and how to keep them clear of the drawing.
- [ ] **Step 3: States and motion** as in the visual spec. No swing when the page opens or when `SharedConfig.animationsEnabled()` is false.
- [ ] **Step 4: Commit** `Draw the keys of the Keyring page`

### Task 3: The mode picker and the slider

**Files:**
- Create: `keyring/ui/KeyringModePicker.java`, `keyring/ui/KeyringConfirmCell.java`

**Interfaces:** `KeyringModePicker(Context, Theme.ResourcesProvider)` with `set(KeyringMode mode, boolean paused, boolean animated)` and `setOnPick(Utilities.Callback<KeyringMode>)`, used again in the sheets of stage 7; `KeyringConfirmCell` with `set(KeyringConfirm confirm)` and `setOnChange(Utilities.Callback<KeyringConfirm>)`.

- [ ] **Step 1: The picker** by the visual spec, title and explanation included. TalkBack says "Ask first, selected, 2 of 3".
- [ ] **Step 2: The slider cell** on `SlideChooseView`: six stops without labels over them, the ends below, the value on the right. If `SlideChooseView` can't hide its labels, add an option to it that is off by default. It reports only when the finger is up, so a drag writes the file once.
- [ ] **Step 3: Commit** `Add the mode picker and the confirmation slider`

### Task 4: The page

**Files:**
- Modify: `keyring/ui/KeyringActivity.java`

**Interfaces:**
- Produces: `KeyringActivity.onAction(Action action, KeyringSnapshot.Account account)` with `enum Action { ADD, SHOW, REPLACE, OPEN_ACCOUNT, REMOVE, CLEAR, PROTECT }`, which does nothing until stage 7

- [ ] **Step 1: Assemble the groups** in the order of the visual spec, "The page". `CurrentEmpty` for the current account without a phrase while another has one, `Empty` when nobody has.
- [ ] **Step 2: Menu** as on `Menu`, through the menu of `simpleActionBar`, as in `OrbitActivity.createMenu`.
- [ ] **Step 3: Updates:** the page follows `keyringDidChange`, `mainUserInfoChanged` and the change of the account, and `onResume` takes a new snapshot. Rows change in place with the list's animation.
- [ ] **Step 4: Compile, commit** `Add the Keyring page`

### Task 5: History and About

**Files:**
- Create: `keyring/ui/KeyringHistoryActivity.java`, `keyring/ui/KeyringAboutActivity.java`, `keyring/ui/KeyringText.java`
- Modify: `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`: `keyring_history` and `keyring_about` next to `keyring`
- Test: `test/keyring/ui/KeyringTextTest.java`

**Interfaces:** `KeyringText.day(long time, long now, TimeZone zone, Formats formats)`, `KeyringText.when(…)` ("today at 18:20:41"), where `Formats` hands in the texts and date formats of `LocaleController`, so tests need no Android.

- [ ] **Step 1: Write the failing tests:** `sameDayIsToday`, `theNightBeforeIsYesterday` (23:59 and 00:01), `olderDaysHaveADate`, `anotherYearShowsTheYear`, `followsTheTimeZone`.
- [ ] **Step 2: Run, implement, run.** Expected: FAIL, then PASS.
- [ ] **Step 3: The two screens** by "Pushed screens". About follows the protection of the snapshot; Change master password and Use the screen lock instead do nothing until stage 7. Clear history asks first, as on `Dialogs`.
- [ ] **Step 4: Commit** `Add the entry history and About of Keyring`

### Task 6: Look at every state

- [ ] **Step 1, on a device:** make `Keyring.snapshot` and `Keyring.history` return each board's data in turn, as a change that isn't committed. Put each screenshot next to its board.
- [ ] **Step 2:** the same for a dark theme, a theme with a red accent, Russian, the largest font, 320 dp, landscape, RTL, each style of the switch and the slider, each divider style.
- [ ] **Step 3:** `git diff` is clean of the temporary change. Run `--tests 'app.exteraless.*'`. Expected: PASS.
- [ ] **Step 4: Go through Review Focus** and write the result into the report.
