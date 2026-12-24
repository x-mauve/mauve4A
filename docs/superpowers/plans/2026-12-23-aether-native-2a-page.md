# Aether Native 2a: Page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Aether page exists as a row in Mauve Services and as a second tab, and shows every state of the canvas. Nothing is connected yet.

**Architecture:** What a state shows is data: `AetherPageContent.of(state)` returns title, text, badge, buttons and note, and is tested without Android. `AetherActivity` draws it. The list screen, the row and the buttons that Orbit already has move to a shared package, because Aether must not import Orbit. `SecondTab` gets a fourth choice.

**Tech Stack:** Java 17, Telegram's `UniversalRecyclerView` and `MainTabsActivity`, vector drawables, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Availability, States, Aether page when connected.

**Look:** the "Mauve · Aether" canvas, boards `Services`, `NotConnected`, `Connecting`, `ConnectError`, `BotBlocked`, `NoAccount`, `NoBusiness`, `Blocked`, `Revoked`, `UpdateNeeded`, `DeviceLimit`, `Main`; and `docs/superpowers/tmp/2026-12-23-aether-visual-design.md`. **If the canvas isn't attached to the session, stop and ask for it.**

**Before:** `2026-12-23-aether-native-1-foundation.md`. **Next:** `2026-12-23-aether-native-2b-connect.md`

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in the new `strings_oe_aether.xml` of `values` and `values-ru-rRU`, with the texts of the visual design word for word.
- **No request leaves the phone in this stage.** Without a configured Aether (`Aether.isConfigured()`) there is no row, no tab and no search result.
- **`app.exteraless.aether` and `app.exteraless.orbit` don't import each other.** What both need lives in `app.exteraless.services.ui`.
- Orbit's page looks and works exactly as before.
- Classes of `aether/` that `aether/ui/` needs become public with public members; the rest stays package-private.
- Follow the person's settings: divider style, section radius, tab titles, bottom bar style, switch and loader styles.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `tg/` is `java/org/telegram/`, `res/` is `TMessagesProj/src/main/res/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`. `AETHER_NATIVE_SERVER_KEYS` in `local.properties` needs any valid entry, or the page doesn't exist.
- Compare every finished screen with its board side by side and list the differences in the report.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The person picked Contacts or Hidden long ago: after the update nothing moves in the bottom bar. (Task 3)
- Settings restored from a backup made before this version, or carried to a build without Aether: the bar falls back to what was picked before. (Task 3)
- The page is open as a tab and the person hides that tab from its own menu: no crash, the bar rebuilds. (Task 3)
- A long Russian text with a large font on a small screen: the state screen scrolls, the button stays reachable. (Task 4)
- The account is switched while the page is open: it shows the state of the new account. (Task 4)

---

### Task 1: Shared parts out of Orbit

**Files:**
- Move: `java/app/exteraless/orbit/ui/OrbitRowCell.java` to `java/app/exteraless/services/ui/ServiceRowCell.java`, `OrbitButtonsCell.java` to `ServiceButtonsCell.java`
- Create: `java/app/exteraless/services/ui/ServiceListActivity.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitListActivity.java` and every user of the moved classes

**Interfaces:**
- Produces: `ServiceListActivity extends BaseFragment` with everything of `OrbitListActivity` that doesn't know Orbit: `title()`, `fillItems`, `onItemClick`, `createViews`, `update()`, `hasBackButton()`, `bottomOverlay()`, `updateListPadding()`. `OrbitListActivity` extends it and keeps its observers, `isConnected()` and `backupUserId()`.
- `ServiceRowCell.Factory.asButton(int id, int icon, CharSequence title, CharSequence subtitle, CharSequence button, boolean red)`: a row with a small pill button; `isOnButton(float x)` next to `isOnSwitch`. `asDanger(int id, int icon, CharSequence title, CharSequence subtitle)`: red icon and title.

- [x] **Step 1: Move and rename** with `git mv`, no other change. Build.
- [x] **Step 2: Split the list screen.** Build, run `--tests 'app.exteraless.orbit.*'`. Expected: PASS.
- [x] **Step 3: Device check:** every Orbit screen looks as before.
- [x] **Step 4: Commit** `Share the list screen of Orbit with other services`
- [ ] **Step 5: Add `asButton` and `asDanger`** with the sizes of the visual design. **Commit** `Add rows with a button to service screens`

---

### Task 2: Icons and the logo

**Files:**
- Create in `res/drawable/`: every drawable of the table "Icons" in the visual design
- Create: `aether/ui/AetherLogoView.java`

**Interfaces:**
- Produces:

```java
/** The logo, 96 dp, with an optional badge in its corner or a turning ring around it. */
final class AetherLogoView extends View {
    AetherLogoView(Context context, Theme.ResourcesProvider resourcesProvider);
    void setBadge(int icon, boolean red);     // 0 for none
    void setLoading(boolean loading);         // the view grows by 12 dp on each side
}
```

- [ ] **Step 1: Create the drawables** from the paths in the table. Compare each with the canvas at 200%.
- [ ] **Step 2: Implement `AetherLogoView`.** The ring around the badge has the color of the page's background, so it works on any theme.
- [ ] **Step 3: Commit** `Add the Aether icons`

---

### Task 3: The second tab

**Files:**
- Modify: `java/app/exteraless/appearance/SecondTab.java`, `TMessagesProj/src/main/kotlin/app/exteraless/appearance/AppearanceConfig.kt` (~509), `tg/ui/MainTabsActivity.java`, `tg/ui/Components/glass/GlassTabView.java` (~683), `java/app/exteraless/settings/OpenExteraAppNavigationActivity.java` (174, 380–395, 549–565)
- Create: `aether/ui/AetherActivity.java`, an empty page with the logo and the title
- Test: `test/appearance/SecondTabTest.java`

**Interfaces:**
- Produces: `SecondTab.AETHER`; `AppearanceConfig.aetherTab`, a new Boolean key `OEAppearanceAetherTab`, false by default; `static SecondTab resolve(boolean feedShown, boolean hidden, boolean aetherPreferred, boolean aetherConfigured, boolean orbitPreferred, boolean orbitConfigured)`; `AetherActivity(Bundle args)` with `hasMainTabs`, like `OrbitActivity`
- `choose(AETHER)` sets the new key and leaves the choice between Orbit and Contacts alone. `choose(ORBIT)` and `choose(CONTACTS)` clear it. `choose(NONE)` touches neither, as today.

- [ ] **Step 1: Write the failing tests.** The old ones get the two new arguments, `false, true`, and keep their answers.

```java
@Test
public void orbitIsStillTheDefault()              // resolve(false, false, false, true, true, true) == ORBIT
@Test
public void aetherTakesThePlaceWhenChosen()       // resolve(false, false, true, true, true, true) == AETHER
@Test
public void withoutAetherThePreviousChoiceIsBack() {
    assertEquals(SecondTab.ORBIT, SecondTab.resolve(false, false, true, false, true, true));
    assertEquals(SecondTab.CONTACTS, SecondTab.resolve(false, false, true, false, false, true));
}
@Test
public void feedAndHiddenWinOverAether()
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement,** then follow every place that names `INDEX_ORBIT` or `SecondTab.ORBIT` in `MainTabsActivity`: `INDEX_AETHER = 7`, the display order, visibility, `createBaseFragmentAt`, `addTabToIgnoreClick`, the long press. `GlassTabView.TabAnimation.AETHER` has the filled and the outlined icon. The tab has no counter and no "!".
- [ ] **Step 4: Menus of a long press.** Each tab offers the other two, then Hide tab: "Show Aether in this tab" / «Показывать здесь Aether» is new. The Second tab setting lists Orbit, Aether, Contacts, Hidden.
- [ ] **Step 5: Run the tests.** Expected: PASS.
- [ ] **Step 6: Device check.** Expected: after the update the bar is as it was; every choice works from the menu and from the setting, at once; the open tab stays open; titles hidden, compact and iOS-style bars, tablet width.
- [ ] **Step 7: Changelog,** Added: "**Navigation:** the second tab can show Aether." **Commit** `Let Aether take the second tab`

---

### Task 4: The page and its states

**Files:**
- Create in `aether/`: `AetherState.java`, `AetherFailure.java`, `AetherAccounts.java`; in `aether/ui/`: `AetherPageContent.java`, `AetherStateView.java`, `AetherDevicesText.java`
- Modify: `aether/ui/AetherActivity.java`, `tg/messenger/NotificationCenter.java` (`aetherStateDidChange`, global, after `orbitStateDidChange`)
- Test: `test/aether/ui/AetherPageContentTest.java`

**Interfaces:**
- Produces:

```java
public enum AetherState {
    NOT_CONNECTED, CONNECTING, FAILED, BOT_BLOCKED, UPDATE_NEEDED, NO_ACCOUNT, NO_CONNECTION, BLOCKED,
    DEVICE_LIMIT, REVOKED, CONNECTED
}

public enum AetherFailure { EXPIRED, UNREACHABLE, NOT_DELIVERED }

/** Stage 2b fills it. Here every account is NOT_CONNECTED. */
public final class AetherAccounts {
    public static AetherAccounts get();
    public AetherState state(long userId);
}

final class AetherPageContent {
    enum Action { CONNECT, OPEN_BOT, GET_UPDATE }          // Try again and Connect again are CONNECT
    final int title, text, badge, note;                    // resources, 0 for none
    final boolean redBadge, loading;
    final int mainButton, secondButton;                    // strings, 0 for none
    final Action mainAction, secondAction;
    static AetherPageContent of(AetherState state, AetherFailure failure);   // null for CONNECTED and DEVICE_LIMIT
}
```

  - `AetherActivity.onAction(Action)`; `AetherActivity.revoke(String deviceId)`: both do nothing until stage 2b, except `GET_UPDATE`, which calls `SupportedVersions.openRelease`

- [ ] **Step 1: Write the failing tests:** one per state that checks every field against the table "State screens"; `everyStateHasATitle`; `failuresHaveTheirOwnTexts`; `onlyErrorsAreRed` (FAILED and BLOCKED).
- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement the content.** Run the tests. Expected: PASS.
- [ ] **Step 4: `AetherStateView`** draws a content: logo, title, text, buttons, note, with the distances of the visual design. When it is taller than the space above the bottom bar, the page scrolls.
- [ ] **Step 5: `NotConnected`** is its own list: the header, three rows of one section that aren't clickable, the tinted card, Connect, the note.
- [ ] **Step 6: `DeviceLimit`:** the header with the phone badge, `asButton` rows, the note. `AetherDevicesText` makes the title from the limit (one to nine in words, then digits) and "seen" from a time: today, yesterday, N days ago. Test it: `writesSmallNumbersInWords`, `saysWhenADeviceWasSeen`.
- [ ] **Step 7: `Main` frame:** logo, title, and one section with Disconnect this device. The rest comes with stages 5 and 6a.
- [ ] **Step 8: Changing states.** A change of state crossfades the content in 200 ms; the logo stays where it is when both states have it in one place. The page listens to `aetherStateDidChange` and to the change of the current account.
- [ ] **Step 9: Look at every state on the device.** Make `AetherAccounts.state` return each value in turn, with five made-up devices and each failure, as a temporary change that isn't committed. Put each screenshot next to its board. Check light, dark, Russian and a large font. `git diff` must be clean of it afterwards.
- [ ] **Step 10: Commit** `Add the Aether page`

---

### Task 5: Mauve Services, links and search

**Files:**
- Modify: `java/app/exteraless/settings/OpenExteraSettingsActivity.java`, `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java` (159, 205–222, 327, 558, 575), `CHANGELOG.md`

- [ ] **Step 1: The rows.** The section is there when Orbit or Aether is configured. Both rows are `ServiceRowCell` with icon, title, subtitle and value; the value is Connected or Not connected for the current account and updates while the screen is open. Order: Orbit, Aether.
- [ ] **Step 2: Links and search.** `aether` opens the page like `orbit` does and counts as switched off without a configured Aether. The search finds the row.
- [ ] **Step 3: Device check** against the board `Services`: both rows, a tap opens the page with a back button; a build without `AETHER_NATIVE_SERVER_KEYS` has no Aether anywhere; one without an Orbit address still has Aether.
- [ ] **Step 4: Changelog,** Added: "**Aether:** a page in mauve Preferences → Mauve Services." Stage 2b extends this entry.
- [ ] **Step 5: Commit** `Add Aether to Mauve Services`

---

### Task 6: The whole stage

- [ ] **Step 1: Run** `--tests 'app.exteraless.aether.*'`, `--tests 'app.exteraless.orbit.*'` and `--tests 'app.exteraless.appearance.*'` in one Gradle call. Expected: PASS.
- [ ] **Step 2: Check the border:** `grep -rn "app.exteraless.orbit" TMessagesProj/src/main/java/app/exteraless/aether TMessagesProj/src/main/java/app/exteraless/services` and the other way round for `aether` in `orbit`. Expected: no output.
- [ ] **Step 3: Go through Review Focus** and write the result into the report.
