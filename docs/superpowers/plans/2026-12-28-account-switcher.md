# Account Switcher Implementation Plan

> **For agentic workers:** implement task by task in order, in this session. Steps use checkbox syntax.

**Goal:** switch accounts by swiping the avatar in the compact navigation bar up or down.

**Architecture:** pure position math and account selection in `app/exteraless/accountswitcher`, unit tested. The profile
`GlassTabView` draws ring and dots; `MainTabsLayout` hands vertical drags to a gesture class; the card is a view in
`LaunchActivity.frameLayout`, so it survives `switchToAccount`.

**Tech Stack:** Java (Kotlin only in AppearanceConfig.kt), Android views, JUnit.

**Spec:** `docs/superpowers/specs/2026-12-28-account-switcher-design.md`. Read it first; it decides behavior.

## Global Constraints

- Follow `AGENTS.md`: atomic commits, short imperative messages; every commit that changes the APK bumps
  `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one; user-visible changes go to `CHANGELOG.md` `[Unreleased]`.
- New comments in short plain American English, saying why. Leave the existing Russian ones.
- Work only on branch `1.0/account-switcher`. No push, no merge, no other branches.
- Prefix builds and tests with `low`. Never use `NATIVE_TARGET=SKIP` for tests: it silently runs none.
- Strings go to `values/strings_oe_appearance.xml` and `values-ru-rRU/strings_oe_appearance.xml`.
- No allocations in draw methods; colors from `Theme` except the two ring ends.
- Nothing changes on screen while the switcher is off.

## Review Focus

- Two accounts sorted by slot instead of login time: order must match the long-press menu (Task 1).
- The current account is unchecked, hidden or logged out: plain tab, no crash (Task 1).
- Settings tab open, target account shows Calls there: open Chats, not Calls (Task 4).
- A second finger, or a cancel from the system, mid-swipe: spring back, no switch (Task 1, Task 3).
- A slightly diagonal tap or a long press followed by movement: still a tap or the long-press slide (Task 3).

---

### Task 1: Selection and position math

**Files:** create `TMessagesProj/src/main/java/app/exteraless/accountswitcher/{SwitcherPosition,AccountSwitcher}.java`;
modify `TMessagesProj/src/main/kotlin/app/exteraless/appearance/AppearanceConfig.kt`;
test `TMessagesProj/src/test/java/app/exteraless/accountswitcher/{SwitcherPositionTest,AccountSwitcherTest}.java`.

**Produces:**
- `AppearanceConfig.accountSwitcher` (`OEAppearanceAccountSwitcher`, bool, false) with getter `accountSwitcher()`;
  `AppearanceConfig.accountSwitcherExcluded` (`OEAppearanceAccountSwitcherExcluded`, string, "": comma-separated user IDs).
- `SwitcherPosition`: `static float at(int start, float dragUpDp, int count)` (36dp per account; beyond an end the
  overshoot is damped and never exceeds 0.25); `static int target(int start, float position, float velocityUpDp, int count)`
  (nearest account; a fling over 600dp/s that has not left the start moves one account; clamped);
  `static float windowStart(float position, int count)` (first dot in view, 0 for count <= 5, else centered and clamped to `0..count-5`).
- `AccountSwitcher`: `static List<Integer> visibleAccounts()` (activated, not hidden, by login time);
  `static List<Integer> accounts()` (those not excluded); `static boolean isAvailable(int currentAccount)` (every condition of
  "When it is on"); `static boolean isIncluded(int account)`; `static boolean setIncluded(int account, boolean)` (false and no change
  if fewer than two would stay); `static int color(int account)` (from `AvatarDrawable.setInfo(account, user)`, `getColor()`).
  Pure package-private helpers taking plain values carry the logic, so tests need no Android:
  `static Set<Long> parseExcluded(String)`, `static String formatExcluded(Set<Long>)`,
  `static boolean canExclude(Collection<Long> visibleIds, Set<Long> excluded, long id)`.

- [ ] Write failing tests with these assertions (delta 0.001):
  `at(1, 36, 3)==2`, `at(1, -36, 3)==0`, `at(0, 18, 3)==0.5`; `at(2, 3600, 3)` in `(2, 2.25]`; `at(0, -3600, 3)` in `[-0.25, 0)`;
  `target(0, 0.4f, 0, 3)==0`, `target(0, 0.6f, 0, 3)==1`, `target(0, 0.2f, 700, 3)==1`, `target(1, 0.8f, -700, 3)==0`,
  `target(2, 2.2f, 700, 3)==2`, `target(0, 2f, 0, 3)==2`; `windowStart(4, 5)==0`, `windowStart(0, 8)==0`, `windowStart(4, 8)==2`,
  `windowStart(7, 8)==3`; `parseExcluded("")` and `parseExcluded("x,,")` empty, format/parse round trip;
  `canExclude([1,2], {}, 1)` false, `canExclude([1,2,3], {}, 1)` true, `canExclude([1,2,3], {9}, 1)` true (a gone account does not count).
- [ ] Run `NATIVE_TARGET=x86_64 low ./gradlew :TMessagesProj:testDebugUnitTest --tests 'app.exteraless.accountswitcher.*'`; expect failure.
- [ ] Implement; rerun; expect success and check the XML report that the tests really ran.
- [ ] Commit `Add account selection and swipe math for the account switcher`.

### Task 2: Settings page

**Files:** create `app/exteraless/settings/OpenExteraAccountSwitcherActivity.java`; modify `OpenExteraAppNavigationActivity.java`, both string files.

- [ ] Strings: `OEAccountSwitcher` "Account Switcher" / "Переключатель аккаунтов"; `OEAccountSwitcherInfo` "Swipe the avatar in the
  navigation bar up or down to switch accounts." / "Проведите по аватарке на панели навигации вверх или вниз, чтобы сменить аккаунт.";
  `OEAccountSwitcherAccounts` "Accounts" / "Аккаунты"; `OEAccountSwitcherMinimum` "At least two accounts are needed." /
  "Нужно хотя бы два аккаунта."; `OEAccountSwitcherNeedsCompact` "Turn on Compact Mode first." / "Сначала включите компактный режим."
  Match the name the Russian file already uses for Compact Mode.
- [ ] Row right after `ID_HIDE_TAB_TITLES`, value On/Off (reuse existing strings), only if `visibleAccounts().size() >= 2`; grayed out
  without Compact Mode, and a tap then shows a bulletin with `OEAccountSwitcherNeedsCompact`. Add link key `accountSwitcher` next to the others.
- [ ] Page on `UniversalRecyclerView` like the navigation page: switch, info, header, one checkbox row per visible account with avatar and name
  (see `UItem.asUserCheckbox`; make sure the avatar loads with that account), disabled while the switch is off. Refused uncheck: bulletin
  with `OEAccountSwitcherMinimum`. After a change, rebuild the fragments below as `toggleMainTab` does.
- [ ] Refresh the navigation page row when returning to it.
- [ ] Compile with `NATIVE_TARGET=x86_64 low ./gradlew :TMessagesProj:compileDebugJavaWithJavac`. Commit `Add an Account Switcher settings page`.

### Task 3: Ring, dots, swipe and card

**Files:** create in `app/exteraless/accountswitcher/`: `SwitcherDots.java` (draws dots), `SwitcherRing.java` (draws the ring),
`AccountSwitcherCard.java` (view), `AccountSwitcherController.java` (gesture and state); modify `GlassTabView.java`, `MainTabsLayout.java`,
`MainTabsActivity.java`.

**Interfaces:**
- `SwitcherDots.draw(Canvas, float cx, float cy, float position, int count, float strength, int activeColor, int idleColor)`. Dot 4dp, spacing 7dp,
  pill 8dp tall at rest. Between dots `i` and `i+1` its leading edge moves in the first half and its trailing edge in the second. Dots at the window edge scale to 0.
- `SwitcherRing.draw(Canvas, float cx, float cy, float radius, int accountColor)`: stroke 2dp, 2dp gap to the avatar; rebuild the shader only when color or size changes.
- `GlassTabView.setAccountSwitcher(@Nullable AccountSwitcherController)`: null gives the plain tab. Avatar 30dp with ring and dots inside the tab bounds;
  the avatar stays centered and the dots sit right of the ring. The avatar cross-fades between the two neighbor accounts.
- `MainTabsLayout.setVerticalDragHandler(View tab, DragHandler)`, `interface DragHandler { boolean onDrag(MotionEvent ev); }`, asked in `dispatchTouchEvent`
  for gestures that began on `tab`.

- [ ] Gesture: starts when `|dy|` passes the touch slop and `|dy| > |dx|`, and no long press is active. On start send `ACTION_CANCEL` to `clickHelper` and
  to the children, call `requestDisallowInterceptTouchEvent(true)`, then own the events until up. A second pointer or `ACTION_CANCEL` springs back without a switch.
- [ ] Release: animate to `SwitcherPosition.target`, about 150ms, then if the account differs switch once. Ignore new gestures until done.
- [ ] Tick on every change of the nearest account: `performHapticFeedback(KEYBOARD_TAP)` unless the app's vibration is off (find the existing check).
- [ ] Card: added to `LaunchActivity.instance.frameLayout`, placed above the bar with its right edge inside the screen, 8dp above the bar, height 56dp, not
  touchable. Background `Theme.key_windowBackgroundWhite` with a soft shadow, text `windowBackgroundWhiteBlackText` / `windowBackgroundWhiteGrayText`, active dots
  `Theme.key_featuredStickers_addButton`. Long names ellipsize. Text cross-fades between accounts. Unread dot from `MessagesStorage.getInstance(a).getMainUnreadCount()`.
  Fades in on start, out about 600ms after release, then removes itself. It must also go if the activity is destroyed.
- [ ] `MainTabsActivity`: set up in `createView`; refresh on `mainUserInfoChanged`. Content description of the tab stays.
- [ ] Commit in atomic steps, for example `Draw the account ring and dots in the profile tab`, `Switch accounts by swiping the profile tab`, `Show an account card while swiping`.

### Task 4: Keep the tab, changelog

**Files:** modify `MainTabsActivity.java`, `CHANGELOG.md`.

- [ ] Switch through `LaunchActivity.switchToAccount(account, true, provider)` with a `MainTabsActivity` told which tab index to open.
  Set `initialFragmentPosition`, not `getStartPosition()`: Back must still lead to Chats. Resolve the index for the new account; Settings and Calls share
  a position, so check `MainTabsHelper.isCallsTabShown(account)`; missing means Chats. Chats must still load when visited later.
- [ ] Changelog under Added: `**Navigation:** swipe the avatar in the navigation bar up or down to switch accounts. Preferences → App Navigation → Account
  Switcher turns it on and picks the accounts. Needs Compact Mode and two accounts.`
- [ ] Commit `Stay on the same tab after switching accounts by a swipe`.

### Task 5: Build

- [ ] Run the tests of Task 1 again and `NATIVE_TARGET=x86_64 low ./gradlew :TMessagesProj:assembleDebug`; both must succeed.
- [ ] Do not install or touch the device: the reviewer does that.
- [ ] Report: commits, commands with results, what differs from the plan and why, what was not checked.
