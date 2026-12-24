# Aether Native 6a: Account Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Aether page shows the plan, the balance and the limits, and Aether's settings can be changed from mauve.

**Architecture:** `AetherOverviewStore` keeps the last answer per account, so the page has numbers at once and without a connection. `AetherLimits` turns the server's list into sections and rows, `AetherSettingsEditor` sends one change at a time and shows only what the server confirmed. All three are tested without Android; the screens only draw them.

**Tech Stack:** Java 17, `AetherApi`, Telegram's list and slider widgets, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-23-aether-native-design.md`, sections Aether page when connected, Aether settings.

**Look:** the "Mauve · Aether" canvas, boards `Main`, `Limits`, `Settings`, `SettingsLocked`; and `docs/superpowers/tmp/2026-12-23-aether-visual-design.md`. **If the canvas isn't attached to the session, stop and ask for it.**

**Before:** `2026-12-23-aether-native-5-sync.md`. **Next:** `2026-12-23-aether-native-6b-history.md`

## Global Constraints

- Branch `feat/aether-native`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why. English and Russian strings land together, in `strings_oe_aether.xml`, with the texts of the visual design word for word.
- **A setting changes on the screen only after the server's answer.**
- **Plans, prices and options come from the server.** The app knows names of plans and limits, never their numbers.
- Numbers of the account never go to `FileLog`.
- Server limits: overview 6 a minute with a burst of 3, settings 12 a minute with a burst of 6, both ways. The server measures the overview at most every 10 s.
- Links from the server are opened through `AetherLinks`, in the current account.
- Classes of `aether/` that `aether/ui/` needs become public with public members; the rest stays package-private.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `aether/` is `java/app/exteraless/aether/`, `test/` is `TMessagesProj/src/test/java/app/exteraless/aether/`.
- Unit tests: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`. Not with `NATIVE_TARGET=SKIP`: it disables the test tasks.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.
- Compare every finished screen with its board side by side and list the differences in the report.
- At the end of the session update the Notion space "Aether Native" ("Статус и журнал").

## Review Focus

- The page is opened without a connection, after a restart: the last known numbers, no empty header. (Tasks 1, 2)
- An unlimited plan and a limit of zero: no division by zero, no full bar for "unlimited". (Tasks 1, 3)
- The person taps three prefixes quickly: the last one wins, and the chips never jump back and forth. (Task 4)
- The plan ran out since the screen was opened: the change is refused, the bulletin says why, the row gets its lock. (Task 4)
- The server sends an option or a limit this version doesn't know: it is shown as received or left out, nothing crashes. (Tasks 1, 4)

---

### Task 1: Numbers

**Files:**
- Create: `aether/AetherOverviewStore.java`, `aether/AetherLimits.java`, `aether/AetherFormat.java`
- Modify: `aether/AetherOverview.java` (keeps the `JsonObject` it was read from), `aether/AetherAccounts.java` (logging out forgets the numbers)
- Test: `test/AetherOverviewStoreTest.java`, `test/AetherLimitsTest.java`, `test/AetherFormatTest.java`

**Interfaces:**
- Consumes: `AetherApi.overview`, `AetherOverview`, `AetherAccounts.report`.
- Produces:

```java
final class AetherOverviewStore {
    static final long FRESH = 60_000;
    AetherOverviewStore(SharedPreferences preferences, LongSupplier clockMillis);
    AetherOverview last(long userId);                     // null when there was none
    boolean isStale(long userId);
    void save(long userId, AetherOverview overview);
    void forget(long userId);
}

final class AetherLimits {
    enum Section { ARCHIVE, DAY, WEEK, AT_ONCE }
    static final class Row { final String key; final long limit; final Long used; boolean isUnlimited(); float part(); }  // part 0..1
    static LinkedHashMap<Section, List<Row>> sections(AetherOverview overview);
    static Row row(AetherOverview overview, String key);  // null for none
    static int count(AetherOverview overview);
}

final class AetherFormat {
    static String money(long cents);                      // $4.20, -$1.00
    static String planName(String tier);                  // Free, Go, Pro, Max, Limitless; an unknown one with a capital letter
}
```

- [x] **Step 1: Write the failing tests**

```java
@Test
public void keepsTheLastAnswer()                  // save, a new store over the same preferences, last
@Test
public void isStaleAfterAMinute()
@Test
public void aBrokenCopyIsNoCopy()                 // garbage in the preferences: null
@Test
public void groupsTheLimitsLikeTheCanvas()        // all eleven keys, in the order of the visual design, whatever order the server sends
@Test
public void leavesOutWhatItDoesNotKnow()          // "voice:daily": not in sections, not in count
@Test
public void knowsHowFullItIs() {
    // 12 of 250 is 0.048; 300 of 250 is 1; 0 of 0 is 0; unlimited is 0 and isUnlimited
}
@Test
public void writesMoney()                         // 420 "$4.20", 0 "$0.00", 5 "$0.05", 123456 "$1,234.56", -100 "-$1.00"
```

- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Preferences file `mauve_aether_overview`, not in the settings backup. Disconnect forgets the numbers too: they belong to a connected account.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Remember the last numbers of an Aether account`

---

### Task 2: The page

**Files:**
- Create in `aether/ui/`: `AetherHeaderView.java`, `AetherBarView.java`, `AetherLimitCell.java`
- Modify: `aether/ui/AetherActivity.java`, `CHANGELOG.md`

**Interfaces:**
- Produces: `AetherBarView(Context, resourcesProvider, boolean big)` with `setPart(float part, boolean animated)`; `AetherLimitCell.Factory.of(String title, AetherLimits.Row row)`

- [x] **Step 1: The header** of the board `Main`: member since, three columns with two thin lines between them, the big bar. The third column is `AetherCache.count(userId)` and changes when a sync brings something. A plan without an end says "plan" under its name. Long numbers shrink, they don't wrap.
  Built without stage 5: `AetherNumbersView.bind` takes the count, and `AetherActivity` passes 0 until `AetherCache.count` exists.
- [x] **Step 2: The bar.** A part above zero is never narrower than its own radius. An unlimited row has no bar. New numbers slide in 200 ms, the first ones appear at once. A screen reader reads "48,216 of 250,000", not the bar.
- [x] **Step 3: The sections** "Archive and limits" and "Balance and referrals" in the order of the board. Top up, Store and Invite friends open the server's links.
- [ ] **Step 4: Loading.** The page asks when it is shown and the copy is stale, and after a tap on the sync card. The first time, while there is nothing to show, the header has the usual shimmer in place of the numbers. An error leaves the old numbers; the sync card already says that there is no connection.
  Built without stage 5, so this step stays open. What works: asking when the page is shown and the copy is stale, the shimmer, the old numbers after an error. What stage 5 adds: asking after a tap on the sync card, and the card in place of the row "No connection to Aether" that shows when there are no numbers at all.
- [ ] **Step 5: Device check** against `Main` and `Offline`: a real account; airplane mode and a restart; two accounts one after the other; a trial, a free and an unlimited plan if the owner has them, otherwise put such an answer into the preferences by hand. The numbers are the ones of the bot's profile.
- [x] **Step 6: Changelog,** in the Aether entry: plan, balance and limits on the page. **Commit** `Show the plan and the limits on the Aether page`

---

### Task 3: All limits

**Files:**
- Create: `aether/ui/AetherLimitsActivity.java`

- [ ] **Step 1: Implement** from `AetherLimits.sections`: four sections, the two notes, "See other plans". An empty section isn't shown. "At once" has no bars; `history:versions` says "50 versions".
- [ ] **Step 2: Device check** against `Limits`. "All limits" on the page shows the number of rows here.
- [ ] **Step 3: Commit** `Add the screen with all Aether limits`

---

### Task 4: Aether settings

**Files:**
- Create: `aether/AetherSettingsEditor.java`, `aether/ui/AetherSettingsActivity.java`, `aether/ui/AetherPlanBulletin.java`, `aether/ui/AetherChipsCell.java`
- Modify: `aether/ui/AetherActivity.java`, `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`, `CHANGELOG.md`
- Test: `test/AetherSettingsEditorTest.java`

**Interfaces:**
- Consumes: `AetherApi.settings`, `AetherApi.change`, `AetherSettings`, `AetherError`.
- Produces:

```java
final class AetherSettingsEditor {
    interface Server {
        AetherApi.Result<AetherSettings> load();
        AetherApi.Result<AetherSettings> change(String field, Object value);
    }
    interface Listener { void onChanged(); void onError(AetherError error); }

    AetherSettingsEditor(Server server, Executor background, Executor ui, Listener listener);
    void load();
    AetherSettings settings();                       // what the server said last, null before that
    void change(String field, Object value);
    boolean isChanging(String field);
}

public final class AetherPlanBulletin {
    /** "Available from Pro" with Store. */
    public static void show(BaseFragment fragment, CharSequence text, String link);
}
```

- [ ] **Step 1: Write the failing tests** with executors that run by hand.

```java
@Test
public void showsNothingNewBeforeTheAnswer()      // change("retention_mode", "rotate"): settings still say keep, isChanging is true
@Test
public void showsWhatTheServerConfirmed()         // the answer says keep after all: keep
@Test
public void sendsOneChangeAtATime()
@Test
public void theLastTapWins()                      // ".", "/" and "!" while the first is on its way: "." and "!" are sent
@Test
public void changesOfDifferentFieldsAllGo()
@Test
public void anErrorKeepsTheOldValue()             // NETWORK: onError once, isChanging false, what waited is dropped
@Test
public void aRefusalByThePlanReloads()            // PLAN_REQUIRED: onError, then load, so the lock appears
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Implement.** Run them. Expected: PASS. **Commit** `Change Aether settings one at a time`
- [ ] **Step 4: The screen** of the board `Settings`:
  - Language and Delete from the archive open the app's list of choices; language names are written in their own language, `auto` is Automatic; seconds become days or "Never"
  - the two archive modes are radio rows; a mode the app doesn't know is a third one with its name as received
  - Actions prefix: `AetherChipsCell`, eight in a row, the chosen one filled
  - Decrypted secret stays: the app's slider with a stop per option; it sends when the finger leaves it
  - while a field is changing, its control shows the old value at half opacity and can't be tapped
- [ ] **Step 5: Locked,** by the board `SettingsLocked`: lock and plan name instead of the control, the slider becomes a row. A tap shows `AetherPlanBulletin` with the store link of the overview.
- [ ] **Step 6: Loading and errors.** Nothing yet: loading rows. No answer: a line and Try again in the middle. A failed change: a bulletin, "Couldn't change it. Try again." / «Не удалось изменить. Попробуйте ещё раз.»
- [ ] **Step 7: Search and links:** `aether_settings` opens the screen when connected, the page otherwise, like `OrbitActivity.forLink`.
- [ ] **Step 8: Device check** against both boards: every setting changes in the bot too, and the other way round after reopening; the language changes the bot's; airplane mode in the middle of a change; an account whose plan locks something.
- [ ] **Step 9: Changelog,** in the Aether entry: its settings can be changed from mauve. **Commit** `Add the Aether settings screen`

---

### Task 5: The whole stage

- [ ] **Step 1: Run** `--tests 'app.exteraless.aether.*'`. Expected: PASS.
- [ ] **Step 2: Compare** all four boards with screenshots, light and dark, English and Russian, with a large font.
- [ ] **Step 3: Go through Review Focus** and write the result into the report.
