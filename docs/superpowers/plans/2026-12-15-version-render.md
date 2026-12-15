# Version Render Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show the mauve version as a product name ("Mauve 0.4 Developer Preview 1") in About, the updater sheet and the update dialog, with a setting that restores the old look.

**Architecture:** A pure-Java `MauveVersion` value class parses, orders and renders versions; `GitHubUpdater` drops its private `int[]` parser for it. UI code picks the rendered or legacy string based on a new `GeneralConfig` flag.

**Tech Stack:** Java/Kotlin Android, JUnit 4 (`TMessagesProj/src/test/java`).

**Spec:** `docs/superpowers/specs/2026-12-15-version-render-design.md`

## Global Constraints

- One commit per task; every APK-affecting commit bumps `MAUVE_VERSION_CODE` in `gradle.properties` by exactly 1 (currently 10166). `MAUVE_VERSION_NAME` is untouched.
- Comments in plain American English, sparse.
- Render strings are English, hardcoded: "Mauve", "Developer Preview", "Release Candidate".
- New settings strings go only into `res/values/strings_oe_general.xml` (no translations).
- Raw version stays in crash logs, plugin logs, `BUILD_VERSION_STRING`, and version ordering.
- After each task: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug` and `adb -s 192.168.240.112:5555 install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk`.

## Review Focus

- Remote tag with a `v` prefix or a release name like "mauve v0.5.1-rc.1": parse must still `find()` the version inside, as the old regex did (test in Task 1).
- `MAUVE_VERSION_STRING` with a `+sha` suffix (debug builds): render ignores the suffix (test in Task 1).
- Toggling the legacy switch and going back to Preferences: the About header must reflect the new value without restarting the app (manual check in Task 3).
- Very long names ("Mauve 10.12.3 Release Candidate 12") in the single bold title line: no clipping, the line wraps or ellipsizes cleanly (manual check in Task 3).
- Update dialog for a release whose tag doesn't parse: subtitle falls back to the release name (or tag) as today (manual reasoning in Task 4, code path kept).

---

### Task 1: MauveVersion parser/renderer + updater migration

**Files:**
- Create: `TMessagesProj/src/main/java/app/exteraless/updater/MauveVersion.java`
- Modify: `TMessagesProj/src/main/java/app/exteraless/updater/GitHubUpdater.java` (remove `VERSION`, `STAGE_*`, `version(...)`, `compareVersionBaselines`; use `MauveVersion`)
- Test: `TMessagesProj/src/test/java/app/exteraless/updater/MauveVersionTest.java`

**Interfaces:**
- Produces:
  - `public final class MauveVersion implements Comparable<MauveVersion>`
  - `public static final int STAGE_PREVIEW = 0, STAGE_RC = 1, STAGE_FINAL = 2;`
  - `public final int major, minor, patch, stage, stageNumber;`
  - `public static MauveVersion parse(String source)`: `find()` of `(\d+)\.(\d+)\.(\d+)(?:-(preview|rc)\.(\d+))?`, null on null/no match
  - `public static MauveVersion parseFirst(String... sources)`: first non-null `parse`
  - `public int compareTo(MauveVersion other)`: major, minor, patch, stage, stageNumber
  - `public String tag()`: `"0.5.1-rc.1"` / `"0.5.0"`
  - `public String displayName()`: per spec table
  - `public static String displayName(String raw)`: parsed `displayName()`, else `"Mauve " + raw`

- [ ] **Step 1: Write failing tests** in `MauveVersionTest`:
  - `rendersSpecExamples`: `displayName("0.4.1")`=="Mauve 0.4.1", `"0.4.0"`→"Mauve 0.4", `"1.0.0"`→"Mauve 1.0", `"0.4.0-preview.1"`→"Mauve 0.4 Developer Preview 1", `"0.4.0-preview.2"`→"Mauve 0.4 Developer Preview 2", `"0.6.0-rc.2"`→"Mauve 0.6 Release Candidate 2", `"0.4.2-preview.1"`→"Mauve 0.4.2 Developer Preview 1".
  - `unparseableFallsBackToRaw`: `displayName("nightly")`=="Mauve nightly".
  - `findsVersionInsideTagsAndNames`: `parse("v0.5.1-rc.1").tag()`=="0.5.1-rc.1"; `parse("mauve v0.5.0 release").tag()`=="0.5.0"; `parse("0.5.0+abc1234").displayName()`=="Mauve 0.5".
  - `ordersPreviewBeforeRcBeforeFinal`: preview.2 < rc.1 < 0.5.0 < 0.5.1-preview.1; equal versions compare 0.
  - `parseNullAndGarbage`: `parse(null)` and `parse("abc")` are null; `parseFirst(null, "x", "0.5.0").tag()`=="0.5.0".

- [ ] **Step 2: Run and see it fail**
  Run: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests app.exteraless.updater.MauveVersionTest`
  Expected: compilation failure, `MauveVersion` missing.

- [ ] **Step 3: Implement `MauveVersion`.**

- [ ] **Step 4: Migrate `GitHubUpdater`**: `compareVersion(Release)` → `MauveVersion.parseFirst(release.tag, release.name, release.apkName)` vs `MauveVersion.parse(BuildVars.MAUVE_VERSION_STRING)`, null if either is null, else `compareTo`; `compareVersionTag(tag)` likewise (0 when unparseable); in `show()` replace the hand-built `x.y.z-rc.N` append with `remote.tag()` (behavior unchanged here; Task 4 changes the look).

- [ ] **Step 5: Run tests, expect PASS**, then build and install.

- [ ] **Step 6: Bump `MAUVE_VERSION_CODE` to 10167 and commit** `Extract the mauve version parser into MauveVersion`.

### Task 2: Legacy version render setting

**Files:**
- Modify: `TMessagesProj/src/main/kotlin/app/exteraless/general/GeneralConfig.kt`
- Modify: `TMessagesProj/src/main/java/app/exteraless/settings/OpenExteraOtherActivity.java`
- Modify: `TMessagesProj/src/main/res/values/strings_oe_general.xml`

**Interfaces:**
- Produces: `GeneralConfig.legacyVersionRender` (`@JvmField ConfigItem`, key `"OEGeneralLegacyVersionRender"`, bool, default `false`) and `@JvmStatic fun legacyVersionRender(): Boolean` (same shape as `contentCapture()`).

- [ ] **Step 1:** Add the config item and getter.
- [ ] **Step 2:** Strings: `OEGeneralAppearanceHeader` = "Appearance", `OEGeneralLegacyVersionRender` = "Enable legacy version render", `OEGeneralLegacyVersionRenderInfo` = "Show the raw version, like 0.5.0 (10166), instead of names like Mauve 0.5."
- [ ] **Step 3:** In `OpenExteraOtherActivity`: rows `appearanceHeaderRow`, `legacyVersionRenderRow`, `appearanceDividerRow` added right before `experimentalHeaderRow`; header → `TYPE_HEADER`, divider → `TYPE_SHADOW`, switch → `TYPE_CHECK` with `setTextAndValueAndCheck(title, info, GeneralConfig.legacyVersionRender(), true, false)`, no icon (`setIcon(0)`); click → `toggleCheck(view, GeneralConfig.legacyVersionRender)` and `getParentLayout().rebuildAllFragmentViews(false, false)` so Preferences below repaints.
- [ ] **Step 4:** Build, install, check the group appears and the switch persists across reopening the screen.
- [ ] **Step 5:** Bump to 10168, commit `Add a legacy version render switch to Other`.

### Task 3: About header

**Files:**
- Modify: `TMessagesProj/src/main/java/app/exteraless/settings/AboutHeaderCell.java`

**Interfaces:**
- Consumes: `MauveVersion.displayName(String)`, `GeneralConfig.legacyVersionRender()`.
- Produces: `public static void bindVersion(TextView title, TextView version)` (sets text/visibility per mode and tap handler on the visible line) and `public static void copyVersion(Context context)` (copies `buildVersionString()` via `AndroidUtilities.addToClipboard`, shows `Toast.LENGTH_SHORT` with it). `buildVersionString()` unchanged.

- [ ] **Step 1:** Implement `bindVersion`: legacy → title "mauve" (`R.string.OpenExtera`), version visible with `buildVersionString()`, tap on version copies. New → title = `MauveVersion.displayName(BuildVars.MAUVE_VERSION_STRING)`, version `GONE`, tap on title copies. Title stays bold 20sp, single line off so long names wrap.
- [ ] **Step 2:** Call it in the constructor; keep the update-pill margin logic working when the version line is gone (margin moves to the title when version is `GONE`).
- [ ] **Step 3:** Build, install, check both modes; toggle in Other, go back, header updates; tap copies and toasts.
- [ ] **Step 4:** Bump to 10169, commit `Render the mauve version name in the About header`.

### Task 4: Updater sheet and update dialog

**Files:**
- Modify: `TMessagesProj/src/main/java/app/exteraless/updater/UpdaterSheet.java`
- Modify: `TMessagesProj/src/main/java/app/exteraless/updater/GitHubUpdater.java` (`show()`)

**Interfaces:**
- Consumes: `AboutHeaderCell.bindVersion`, `MauveVersion.parseFirst`, `MauveVersion#displayName()`, `GeneralConfig.legacyVersionRender()`.

- [ ] **Step 1:** `UpdaterSheet`: replace the direct `setText(buildVersionString())` with `AboutHeaderCell.bindVersion(title, version)`.
- [ ] **Step 2:** `GitHubUpdater.show()`: legacy → current subtitle (`name · tag() · size`). New → `remote.displayName() · size` when `remote != null`; otherwise the release name or tag as today.
- [ ] **Step 3:** Build, install, open the updater sheet in both modes.
- [ ] **Step 4:** Bump to 10170, commit `Render mauve version names in the updater`.

### Task 5: Changelog

- [ ] Add under `[Unreleased]` → `### Added`: "**Version names:** the version now reads like Mauve 0.5 Developer Preview 1 in About and the updater. Tap it to copy the raw version. Other → Appearance → Enable legacy version render brings back the old look." Commit `Add version names to the changelog` (no version code bump).

### Task 6: Final check on Waydroid via adb

- [ ] Run all unit tests: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests 'app.exteraless.*'`.
- [ ] Install the final build; with adb screenshots check: About (new), tap → toast + clipboard (`adb shell cmd clipboard get-text` if available), Other → Appearance switch on, About (legacy), updater sheet in both modes, switch back off.
