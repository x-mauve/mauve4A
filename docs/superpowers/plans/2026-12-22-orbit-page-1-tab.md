# Orbit Page 1: Tab and Entry Points Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Orbit is the second bottom tab by default, Contacts can be brought back, and mauve Preferences has a "Mauve Services" section that opens the same page.

**Architecture:** One enum, `SecondTab`, decides what the second place shows. `MainTabsActivity`, `MainTabsHelper`, the chat list menu and App Navigation all ask it instead of combining flags themselves. The page is a new `OrbitActivity` built like `SettingsActivity`: the same fragment works as a tab and as a pushed screen.

**Tech Stack:** Java 17, Kotlin for configs, Telegram custom views (`UniversalRecyclerView`, `UItem`, `GlassTabView`), JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-22-orbit-page-design.md`, sections Decisions, Tab, Plans 1.

**Next:** `2026-12-22-orbit-page-2-connect.md`

## Global Constraints

- Branch `claude/orbit-page`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why.
- English and Russian strings land together, in a new `strings_oe_orbit.xml` in `res/values` and `res/values-ru-rRU`.
- Nothing about an account is sent to Orbit in this plan. `/v1/config` carries no account and is fine.
- Java root: `TMessagesProj/src/main/java/`, written below as `java/`. Kotlin root: `kotlin/`. Test root: `TMessagesProj/src/test/java/`, written as `test/`.
- Unit tests: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk` on Waydroid.

## Review Focus

- The person switches the second tab to Hidden while standing on Settings or Profile: they stay on that screen, the index doesn't slide to a neighbor. (Task 1, `positionAfter`)
- Someone who hid Contacts before the update gets no Orbit tab. (Task 1)
- Feed is turned off by a server switch while its tab is open: the place goes back to Orbit or Contacts, no empty page. (Task 4)
- The page is opened from Preferences while it is also a tab: two instances live side by side, back closes only the pushed one. (Task 3)
- A build without an Orbit address: Contacts stays, no Orbit option, no Mauve Services. (Tasks 1, 5, 6)

---

### Task 1: What the second tab shows

**Files:**
- Create: `java/app/exteraless/appearance/SecondTab.java`
- Modify: `kotlin/app/exteraless/appearance/AppearanceConfig.kt` (next to `showFeedTab`, line 499), `java/org/telegram/messenger/NotificationCenter.java` (after line 421)
- Test: `test/app/exteraless/appearance/SecondTabTest.java`

**Interfaces:**
- Produces:
  - `enum SecondTab { FEED, ORBIT, CONTACTS, NONE }`
  - `static SecondTab resolve(boolean feedShown, boolean hidden, boolean orbitPreferred, boolean orbitConfigured)`
  - `static int positionAfter(int position, boolean hadPlace, boolean hasPlace)`
  - `static SecondTab current()`
  - `static SecondTab chosen()`: the same without Feed, for the settings row
  - `static void choose(SecondTab tab)`: `ORBIT`, `CONTACTS` or `NONE`; saves and posts the global notification `secondTabDidChange`
  - `AppearanceConfig.orbitTab`: key `OEAppearanceOrbitTab`, bool, default `true`

- [ ] **Step 1: Write the failing test**

```java
@Test
public void orbitIsTheDefault() {
    assertEquals(SecondTab.ORBIT, SecondTab.resolve(false, false, true, true));
}

@Test
public void feedWinsThePlace() {
    assertEquals(SecondTab.FEED, SecondTab.resolve(true, false, true, true));
    assertEquals(SecondTab.FEED, SecondTab.resolve(true, true, true, true));
}

@Test
public void whoeverHidContactsGetsNoOrbitTab() {
    assertEquals(SecondTab.NONE, SecondTab.resolve(false, true, true, true));
}

@Test
public void contactsStayWithoutAnOrbitAddress() {
    assertEquals(SecondTab.CONTACTS, SecondTab.resolve(false, false, true, false));
}

@Test
public void theOpenTabStaysOpenWhenThePlaceGoesAway() {
    assertEquals(0, SecondTab.positionAfter(0, true, false));
    assertEquals(0, SecondTab.positionAfter(1, true, false));
    assertEquals(1, SecondTab.positionAfter(2, true, false));
    assertEquals(2, SecondTab.positionAfter(3, true, false));
}

@Test
public void theOpenTabStaysOpenWhenThePlaceComesBack() {
    assertEquals(0, SecondTab.positionAfter(0, false, true));
    assertEquals(2, SecondTab.positionAfter(1, false, true));
    assertEquals(1, SecondTab.positionAfter(1, true, true));
}
```

- [ ] **Step 2: Run it**

Run: `... --tests app.exteraless.appearance.SecondTabTest`. Expected: compilation fails, `SecondTab` doesn't exist.

- [ ] **Step 3: Implement**

`choose` writes two configs: `NONE` sets `NaConfig.mainTabsHideContacts` to true and leaves `orbitTab` alone; `ORBIT` and `CONTACTS` set it to false and `orbitTab` to true or false. `current()` reads `AppearanceConfig.showFeedTab()`, that flag, `orbitTab` and `Orbit.isConfigured()`. It must not look at the Orbit config, modules or features: a server switch never moves the tab.

- [ ] **Step 4: Run the test and `CloudSettingKeysTest`.** Expected: PASS.

- [ ] **Step 5: Commit** `Add the second tab choice`

---

### Task 2: The Orbit icon

**Files:**
- Create: `res/drawable/tabs_orbit_24.xml` (outline), `res/drawable/tabs_orbit_active_24.xml` (filled)
- Modify: `java/org/telegram/ui/Components/glass/GlassTabView.java`, enum `TabAnimation` (line 676)

**Interfaces:**
- Produces: `TabAnimation.ORBIT(0, R.drawable.tabs_orbit_active_24, R.drawable.tabs_orbit_24, -1, -1)`; both drawables, reused by Tasks 3 and 6.

Tasks 1, 3 and 5 don't depend on the choice, so work goes on while the owner looks at the drafts.

- [ ] **Step 1: Draw four drafts** as SVG in the scratchpad, 24×24, each as an outline and filled pair. The mockup icon (a small ball with a lopsided ring) is what the owner rejected, so don't trace it. Directions: planet with a ring cut where it passes behind; two crossed orbits with a satellite dot; a ring with a planet sitting on it; an "O" whose stroke becomes an orbit.

Rules for all: 2dp live-area margin, 1.8–2dp stroke like `tabs_contacts_24`, readable at 24dp without gaps under 1dp, same visual weight as the Chats and Settings tab icons.

- [ ] **Step 2: Render a sheet** with `rsvg-convert`: every pair at 24, 48 and 96 px, on light and dark, next to the current Chats, Contacts and Settings icons. Send it to the owner.

- [ ] **Step 3: Wait for the owner's pick.** Expected: one draft named, maybe with corrections.

- [ ] **Step 4: Convert the pick** to both vector drawables (24dp, viewport 24, white fill, no strokes, as in `tabs_contacts_24.xml`) and add `TabAnimation.ORBIT`. With `iconRes == 0` the tab switches drawables without Lottie. Icon packs have no entry for it and fall back to these files; that is intended.

- [ ] **Step 5: Compile.** `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:assembleDebug`. Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit** `Add the Orbit tab icon`

---

### Task 3: The page

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitActivity.java`, `res/values/strings_oe_orbit.xml`, `res/values-ru-rRU/strings_oe_orbit.xml`
- Modify: `java/app/exteraless/orbit/Orbit.java` (`refreshIfDue`, line 110)

**Interfaces:**
- Consumes: `SecondTab.choose` (Task 1).
- Produces:
  - `public class OrbitActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate`, constructors `()` and `(Bundle args)`; `hasMainTabs` in args means "this is a tab"
  - `public static void Orbit.refreshNow(Utilities.Callback<Boolean> callback)`: UI thread in and out, `true` when the server answered

- [ ] **Step 1: Split `refreshIfDue()`** into the "is it due" check and `refresh(OrbitHttp.Retry retry)`. `refreshNow` uses `Retry.NONE`; if a refresh is already running, its callback joins that one instead of starting another.

- [ ] **Step 2: Build the page** after `SettingsActivity`: `useSimpleActionBar`, rounded sections, glass sources, edge-to-edge, mini player inset, `Bulletin.addDelegate` in `onResume`, scroll to top on a second tap of the tab. No back button in a tab, a back button otherwise. For now the list holds one card with `OEOrbitPlaceholder`; plan 2 replaces it.

Strings:

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbit` | Orbit | not translated |
| `OEOrbitFull` | Mauve Orbit | not translated |
| `OEOrbitPlaceholder` | Your cloud backup, mark and badges will live here. | Здесь будут облачный бэкап, метка и бейджи. |
| `OEOrbitRefresh` | Refresh | Обновить |
| `OEOrbitRefreshed` | Orbit is up to date | Данные Orbit обновлены |
| `OEOrbitUnreachable` | Can't reach Orbit | Orbit не отвечает |
| `OEOrbitShowContacts` | Show Contacts in this tab | Показывать здесь контакты |
| `OEOrbitPreferences` | mauve Preferences | Настройки mauve |

- [ ] **Step 3: Add the ⋮ menu**, in this order: Refresh (`msg_retry`), Show Contacts in this tab (`msg_contacts`), mauve Preferences (`msg_settings`). Show Contacts appears only when the page is a tab. It calls `SecondTab.choose(CONTACTS)`. Refresh shows `OEOrbitRefreshed` or `OEOrbitUnreachable` as a bulletin.

- [ ] **Step 4: Compile.** Expected: BUILD SUCCESSFUL. The device check comes with Task 4, when something opens the page.

- [ ] **Step 5: Commit** `Add the Orbit page` (the `Orbit.refreshNow` split goes first as its own commit, `Let Orbit refresh its config on demand`)

---

### Task 4: The tab

**Files:**
- Modify: `java/org/telegram/ui/MainTabsActivity.java`, `java/tw/nekomimi/nekogram/helpers/MainTabsHelper.java`, `java/org/telegram/ui/DialogsActivity.java:14312`

**Interfaces:**
- Consumes: `SecondTab` (Task 1), `TabAnimation.ORBIT` (Task 2), `OrbitActivity` (Task 3).
- Produces: `INDEX_ORBIT = 6`; `MainTabsHelper.hasSecondTab()` and `isContactsTabShown()` in place of `hasContactsOrFeedTab()` and `isContactsTabHidden()`.

- [ ] **Step 1: Ask `SecondTab` everywhere.** In `MainTabsActivity`: `tabs` grows to 7, `displayOrder` gets `INDEX_ORBIT` right after `INDEX_FEED`, `indexToPosition`, `createBaseFragmentAt` and `checkUi_contactsOrFeedTabVisible` compare against `SecondTab.current()`. `createBaseFragmentAt` passes `hasMainTabs = true` to `OrbitActivity`.

- [ ] **Step 2: Keep the position right.** Replace `lastHideContacts` with `lastSecondTab`. `clearViews` drops cached fragments when it changed. `rebuildContactsSlot` becomes `rebuildSecondTab` and moves the pager with `SecondTab.positionAfter(current, lastSecondTab != NONE, now != NONE)` instead of its own arithmetic. It runs on `feedTabVisibleToggled`, `secondTabDidChange` and, when the answer of `SecondTab.current()` changed, on `orbitConfigDidLoad`: the server can switch Feed off.

- [ ] **Step 3: Long press.** Orbit: Show Contacts in this tab (`msg_contacts`), Hide tab (`msg_archive_hide`). Contacts: its menu gets Show Orbit in this tab (`tabs_orbit_24`) before the hide item, only when `Orbit.isConfigured()`.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitShowInTab` | Show Orbit in this tab | Показывать здесь Orbit |
| `OEOrbitHideTab` | Hide tab | Скрыть вкладку |

- [ ] **Step 4: Chat list menu.** `DialogsActivity:14312` shows Contacts when `hideBottomNavigationBar || !MainTabsHelper.isContactsTabShown()`. With Feed in the second place Contacts now appears there too; that is the spec's rule.

- [ ] **Step 5: Device check.** Expected, each without a restart:
  - Fresh install: Chats, Orbit, Settings, Profile.
  - Long press → Contacts and back again: the tab changes in place, the rest doesn't jump.
  - Standing on Profile, hide the tab from App Navigation: Profile stays open.
  - Turn Feed on: it takes the place. Turn it off: Orbit is back.
  - Rotate, switch accounts, switch the theme: the right tab stays selected.
  - Contacts is in the chat list menu whenever it isn't a tab.

- [ ] **Step 6: Commit** `Show Orbit as the second tab`

---

### Task 5: The setting

**Files:**
- Modify: `java/app/exteraless/settings/OpenExteraAppNavigationActivity.java` (rows 168–176, `LINK_IDS`, `mainTabConfig`), `java/tw/nekomimi/nekogram/settings/NekoGeneralSettingsActivity.java:240,402`

**Interfaces:**
- Consumes: `SecondTab.chosen/choose/current` (Task 1).

- [ ] **Step 1: Replace the "Hide Contacts Tab" switch** with a button row `ID_SECOND_TAB = -108` that shows the current choice and opens `showChoice`. Options: Orbit, Contacts, Hidden; without an Orbit address only Contacts and Hidden. Choosing calls `SecondTab.choose` and `update()`; `MainTabsActivity` hears the notification under this screen, so `rebuildFragments` isn't needed. When `SecondTab.current() == FEED`, the shadow under the section says so.

| Key | English | Russian |
|-----|---------|---------|
| `OESecondTab` | Second tab | Вторая вкладка |
| `OESecondTabHidden` | Hidden | Скрыта |
| `OESecondTabFeed` | Feed takes this place while its tab is on. | Пока вкладка ленты включена, это место занимает она. |

- [ ] **Step 2: Links.** The row's key is `secondTab`; `linkId("MainTabsHideContacts")` keeps finding it, so old links work. Put `secondTab` first, since `linkKey` returns the first match.

- [ ] **Step 3: Remove the raw switch** from `NekoGeneralSettingsActivity`: it would write the Hidden flag behind the choice's back.

- [ ] **Step 4: Device check.** Expected: the three options apply at once; a link with `r=MainTabsHideContacts` highlights the new row; an old backup with `MainTabsHideContacts = true` restores to Hidden.

- [ ] **Step 5: Commit** `Replace Hide Contacts Tab with a second tab choice`

---

### Task 6: Mauve Services

**Files:**
- Modify: `java/app/exteraless/settings/OpenExteraSettingsActivity.java` (`updateRows`, line 61, and the adapter), `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`, `CHANGELOG.md`

**Interfaces:**
- Consumes: `OrbitActivity` (Task 3).
- Produces: deep link screen `orbit` in `SettingsHelper.processDeepLink`.

- [ ] **Step 1: Add the section** between `aboutRow` and `categoriesHeaderRow`: `servicesHeaderRow` ("servicesHeader"), `orbitRow` ("orbit"), `servicesDividerRow`. All three only when `Orbit.isConfigured()`, whatever the tab setting is. The row is `OEOrbitFull` with `tabs_orbit_24` and the same image offsets as its neighbors.

| Key | English | Russian |
|-----|---------|---------|
| `OEMauveServices` | Mauve Services | Сервисы Mauve |

- [ ] **Step 2: Search and links.** `SEARCH_TITLE_ALIASES`: `OpenExtera:orbit` → `OEOrbitFull`. `processDeepLink`: case `orbit` opens `new OrbitActivity()`; `isSwitchedOff("orbit")` is `!Orbit.isConfigured()`.

- [ ] **Step 3: Changelog**, under Added:

```markdown
- **Orbit page:** Mauve Orbit has its own page, the second tab at the bottom.
  To bring Contacts back, hold the tab or open Preferences → Appearance → App
  Navigation → Second tab. The page is always in Preferences → Mauve Services
  too.
```

- [ ] **Step 4: Device check.** Expected: the section stands above Categories in light and dark; searching "Orbit" finds the row and opens the page with a back button; with Orbit also a tab, back returns to Preferences. Then build once with `MAUVE_ORBIT_URL` set to `""` in `TMessagesProj/build.gradle:191` (an empty property falls back to the default address; don't commit the edit): Contacts tab, no section, no Orbit option.

- [ ] **Step 5: Run all unit tests.** `... --tests 'app.exteraless.*'`. Expected: PASS.

- [ ] **Step 6: Commit** `Add Mauve Services to Preferences`
