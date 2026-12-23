# Orbit Page 4: Nested Screens Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Cloud Backup, Mark and Badge and My Data open from the Orbit page, and the old Cloud screen and the Orbit rows in General are gone.

**Architecture:** Three `BaseFragment` screens on `UniversalRecyclerView` with rounded sections, sharing the list setup of `OrbitActivity` through a small base class. "Show mauve badges" splits into two settings. Old links and search entries are redirected in `SettingsHelper` before the old screens are deleted.

**Tech Stack:** Java 17, Kotlin for configs, Telegram custom views, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-22-orbit-page-design.md`, sections Nested screens, Moved settings, Agent's calls 5 and 6. Mockups: `Backup`, `Mark`, `Data`.

**Before:** `2026-12-22-orbit-page-3-main-screen.md`. **Next:** `2026-12-22-orbit-page-5-states.md`

## Global Constraints

- Branch `claude/orbit-page`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why.
- English and Russian strings land together in `strings_oe_orbit.xml`.
- Existing preference keys don't change, so backups stay compatible.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `kotlin/` is `TMessagesProj/src/main/kotlin/`, `test/` is `TMessagesProj/src/test/java/`.
- Unit tests: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk` on Waydroid.

## Review Focus

- Someone who turned off "Show mauve badges" before the update sees neither badges nor marks after it. (Task 1)
- A backup from 0.6 or a 1.0 preview is restored after the split: the same rule applies again. (Task 1)
- The account on My Data isn't the backup account, but has an old backup of its own: My Data shows that backup, not "none". (Task 4)
- The same account is connected on another device, which would create the data again after deletion: the text says so before the button is pressed. (Task 4)
- Links to the old rows open the new screens for a connected account and First launch for one that isn't. (Task 5)

---

### Task 1: Marks and badges are two settings

**Files:**
- Create: `java/app/exteraless/badges/BadgeSettings.java`
- Modify: `kotlin/app/exteraless/OpenExteraConfig.kt` (line 47 and `loadConfig`), `java/app/exteraless/badges/ExtraBadgesController.java`
- Test: `test/app/exteraless/badges/BadgeSettingsTest.java`

**Interfaces:**
- Consumes: `FakePreferences` (plan 2).
- Produces:
  - `OpenExteraConfig.showOthersMarks`: key `OEShowOthersMarks`, bool, default `true`. `showExtraBadges` now means badges only
  - `static void BadgeSettings.migrate(SharedPreferences preferences)`
  - `ExtraBadgesController.onSettingsChanged()`

- [ ] **Step 1: Write the failing test**

```java
private final FakePreferences preferences = new FakePreferences();

@Test
public void whoeverHidBadgesSeesNoMarksEither() {
    preferences.edit().putBoolean("OEShowExtraBadges", false).apply();
    BadgeSettings.migrate(preferences);
    assertFalse(preferences.getBoolean("OEShowOthersMarks", true));
}

@Test
public void everybodyElseGetsTheDefault() {
    BadgeSettings.migrate(preferences);
    preferences.edit().putBoolean("OEShowExtraBadges", true).apply();
    BadgeSettings.migrate(preferences);
    assertFalse(preferences.contains("OEShowOthersMarks"));
}

@Test
public void aChoiceMadeAfterTheSplitStays() {
    preferences.edit().putBoolean("OEShowExtraBadges", false).putBoolean("OEShowOthersMarks", true).apply();
    BadgeSettings.migrate(preferences);
    assertTrue(preferences.getBoolean("OEShowOthersMarks", false));
}
```

- [ ] **Step 2: Run it.** Expected: compilation fails.
- [ ] **Step 3: Implement.** `loadConfig` calls `migrate` before it reads the values. That also covers a restore: a restored older backup removes the new key, and the app restarts.
- [ ] **Step 4: `ExtraBadgesController`:** a badge is shown when the badges module, feature and `showExtraBadges` are on, a mark when the marks module, feature and `showOthersMarks` are on. `isEnabled()` is "either". Lookups run when either is on, and `applyLookup` keeps only what is shown. `onSettingsChanged()` clears and asks again. Own previews don't depend on these switches (`OwnBadge`, plan 3).
- [ ] **Step 5: Run it and all unit tests.** Expected: PASS.
- [ ] **Step 6: Commit** `Let marks and badges be hidden separately`

---

### Task 2: Cloud Backup

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitListActivity.java`, `java/app/exteraless/orbit/ui/OrbitBackupActivity.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`, `java/app/exteraless/orbit/Orbit.java`

**Interfaces:**
- Consumes: `BackupActions` (plan 2), `OrbitPageState`, `Result.versionName/dataBytes/deviceName` (plan 3).
- Produces:
  - `abstract class OrbitListActivity extends BaseFragment`: `abstract CharSequence title()`, `abstract void fillItems(ArrayList<UItem> items, UniversalAdapter adapter)`, `void onItemClick(UItem item, View view, int position, float x, float y)`, `void update()`; `OrbitActivity` moves onto it
  - `public static long Orbit.maxBackupBytes()`: 0 when unknown, used by `OrbitBackup.forAccount` too

- [ ] **Step 1: The screen.** Header from the mockup: 150dp ring, 88dp cloud circle, 36dp avatar on the ring; the state's title and the date below. "This backup": Account, Device, Mauve version, Size; a value that isn't known hides its row. Account opens `BackupActions.chooseAccount` when more than one account is connected. Then "Stays on this device" and "Delete backup" (red, only with a copy).

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitBackupTitle` | Cloud Backup | Облачный бэкап |
| `OEOrbitThisBackup` | This backup | Этот бэкап |
| `OEOrbitDevice` | Device | Устройство |
| `OEOrbitVersion` | Mauve version | Версия mauve |
| `OEOrbitSize` | Size | Размер |
| `OEOrbitSizeOf` | %1$s of %2$s | %1$s из %2$s |
| `OEOrbitStaysHere` | Stays on this device | Остаётся на этом устройстве |
| `OEOrbitStaysKeys` | API keys | API-ключи |
| `OEOrbitStaysNames` | Local names | Локальные имена |
| `OEOrbitStaysBookmarks` | Bookmarks | Закладки |
| `OEOrbitStaysExceptions` | Per-chat exceptions | Исключения отдельных чатов |
| `OEOrbitStaysWeather` | Weather location | Место для погоды |
| `OEOrbitNotEncrypted` | The backup is not encrypted yet, so private data is left out of it. Encryption comes in 1.1. | Бэкап пока не зашифрован, поэтому личных данных в нём нет. Шифрование появится в 1.1. |
| `OEOrbitDeleteBackup` | Delete backup | Удалить бэкап |
| `OEOrbitDeleteBackupText` | The backup will be deleted from Orbit. Settings on this device stay as they are, and automatic saving turns off. | Бэкап удалится из Orbit. Настройки на этом устройстве не изменятся, а автосохранение выключится. |

The weather location isn't in the mockup, but `CloudSettings` leaves it out as well.

- [ ] **Step 2: Deleting turns auto-save off.** Today it stays on, and the next settings change would put the deleted backup back.
- [ ] **Step 3: The hero** on the Orbit page opens this screen in Saved, Saved elsewhere, Empty and Conflict.
- [ ] **Step 4: Device check.** Expected: values match a `GET /v1/backup/meta` answer; a copy without a device name has no Device row; after Delete, a settings change and 60 seconds there is still no copy; choosing another account updates both screens.
- [ ] **Step 5: Commit** `Add the Cloud Backup screen` (the base class first, `Share the list setup of Orbit screens`)

---

### Task 3: Mark and Badge

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitMarkActivity.java`, `java/app/exteraless/orbit/ui/OrbitMarkPreview.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`

**Interfaces:**
- Consumes: `OrbitListActivity` (Task 2), `showOthersMarks`, `onSettingsChanged` (Task 1), `OwnBadge` (plan 3).
- Produces: `OrbitMarkActivity()`; `OrbitMarkPreview.setState(TLRPC.User user, BadgeDTO badge, boolean mark)`.

- [ ] **Step 1: Preview:** a profile (80dp avatar, name with the badge, the mark line) and a chat row, drawn with the app's own seal (`ExtraBadgesController.getClientMarkDrawable`) and badge emoji. The chat row shows one icon, as real chats do: the badge if there is one, else the mark. It follows the switch with the app's usual fade.
- [ ] **Step 2: Sections.** "You": the own mark switch and the badge. "Others": Show marks, Show badges, footer `OEGeneralShowExtraBadgesInfo` as it is. A module that is off hides its rows. An account that isn't connected sees "Others" only.
- [ ] **Step 3: Entry points:** the mark row on the Orbit page (outside its switch), the Badge row, and the Badges row of First launch.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitMarkTitle` | Mark and Badge | Метка и бейдж |
| `OEOrbitPreviewChat` | This is how you look in chats | Так вы выглядите в чатах |
| `OEOrbitPreviewNote` | Preview of what other mauve users see. | Так вас видят другие пользователи mauve. |
| `OEOrbitYou` | You | Вы |
| `OEOrbitShowOwnMark` | Show that I use mauve | Показывать, что я пользуюсь mauve |
| `OEOrbitShowOwnMarkInfo` | In your profile and next to your name | В вашем профиле и рядом с именем |
| `OEOrbitBadgeGiven` | Given by the mauve team | Выдан командой mauve |
| `OEOrbitOthers` | Others | Другие |
| `OEOrbitShowMarks` | Show marks | Показывать метки |
| `OEOrbitShowMarksInfo` | Who else uses mauve | Кто ещё пользуется mauve |
| `OEOrbitShowBadges` | Show badges | Показывать бейджи |
| `OEOrbitShowBadgesInfo` | Next to names in chats and profiles | Рядом с именами в чатах и профилях |

- [ ] **Step 4: Device check.** Expected: marks off and badges on leaves badges in chats and profiles only, and the other way round; both off sends no lookups; the own preview works with both off; not connected shows only "Others".
- [ ] **Step 5: Commit** `Add the Mark and Badge screen`

---

### Task 4: My Data

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitDataActivity.java`
- Modify: `java/app/exteraless/backup/CloudBackup.java`, `java/app/exteraless/badges/ClientMarkSync.java`, `java/app/exteraless/orbit/ui/OrbitActivity.java`

**Interfaces:**
- Consumes: `OrbitListActivity` (Task 2), `OrbitAccounts.tokenExpiresAt` (plan 2), `OwnBadge` (plan 3), `CloudBackup.eraseAccountData`.
- Produces: `CloudBackup.describe(int account, Utilities.Callback<OrbitBackup.Result> callback)`: `meta()` of any connected account; `ClientMarkSync.isShown(long userId)`: `sent_<id>` is present.

- [ ] **Step 1: The screen** for the account open in the app: `OEOrbitDataText`, then Settings backup (date, size; opens Cloud Backup if this is the backup account), mauve mark (On/Off), Badge (its name; absent without one), Sign-in (expiry date), then the delete card. Without a backup the first row says `OEOrbitEmpty`.
- [ ] **Step 2: Delete:** the red button asks once more with the texts `OEOrbitErase` and `OEOrbitEraseConfirm`, then calls `eraseAccountData`. On success: bulletin `OEOrbitErased`, and the screen closes onto First launch. On failure: `OEOrbitEraseFailed`, nothing else changes.
- [ ] **Step 3: "My data" row** at the bottom of the Orbit page, for connected accounts.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitData` | My data | Мои данные |
| `OEOrbitDataInfo` | What Orbit stores and how to delete it | Что хранит Orbit и как это удалить |
| `OEOrbitDataTitle` | My Data | Мои данные |
| `OEOrbitDataText` | Everything Orbit stores about %1$s. | Всё, что Orbit хранит о %1$s. |
| `OEOrbitDataBackup` | Settings backup | Бэкап настроек |
| `OEOrbitDataMark` | That this account uses mauve | Что этот аккаунт пользуется mauve |
| `OEOrbitDataSignIn` | Sign-in | Вход |
| `OEOrbitDataSignInInfo` | Renewed by itself, valid for 30 days | Продлевается сам, действует 30 дней |
| `OEOrbitDelete` | Delete | Удаление |
| `OEOrbitDeleteAsk` | Delete all of this from Orbit? | Удалить всё это из Orbit? |
| `OEOrbitDeleteText` | The backup, mark and badge are removed from the server at once and can't be brought back. The mark and cloud backup turn off for this account. Settings on this device stay. | Бэкап, метка и бейдж сразу удалятся с сервера, вернуть их нельзя. Метка и облачный бэкап для этого аккаунта выключатся. Настройки на этом устройстве останутся. |
| `OEOrbitDeleteOthers` | If this account is connected on other devices, disconnect it there first, or they will save this again. | Если этот аккаунт подключён на других устройствах, сначала отключите его там, иначе они сохранят всё снова. |
| `OEOrbitDeleteAll` | Delete all my data | Удалить все мои данные |

`OEOrbitDeleteOthers` isn't in the mockup. A deletion on the server looks like an expired token to another device, which then renews it.

- [ ] **Step 4: Device check** with two connected accounts, the backup in the first. Expected: the second account's My Data shows its own old backup or `OEOrbitEmpty`; deleting the second leaves the first one's backup, mark and auto-save alone; deleting the first turns auto-save off; with the network off nothing is lost and the account stays connected.
- [ ] **Step 5: Commit** `Add the My Data screen`

---

### Task 5: Move everything out of the old places

**Files:**
- Modify: `java/tw/nekomimi/nekogram/helpers/SettingsHelper.java`, `java/app/exteraless/settings/OpenExteraGeneralActivity.java`, `java/app/exteraless/settings/OpenExteraSettingsActivity.java:117-126`, `java/tw/nekomimi/nekogram/settings/NekoSettingsActivity.java:95-107`, `java/app/exteraless/backup/BackupActions.java`, both `strings_oe_general.xml`, `CHANGELOG.md`
- Delete: `java/app/exteraless/settings/OpenExteraCloudActivity.java`

**Interfaces:**
- Produces: `static BaseFragment OrbitActivity.forLink(String screen)`: `orbit_backup` and `orbit_data` give their screens for a connected account and `OrbitActivity` otherwise, `orbit_mark` always gives Mark and Badge.

- [ ] **Step 1: Redirect first.** `processDeepLink`: segment `exteraless_cloud` → `orbit_backup`. `MOVED_ROWS`: `general:showClientMark` and `general:showExtraBadges` → `orbit_mark`, `general:eraseOrbitData` → `orbit_data`. The three screens and `exteraless_cloud` are "switched off" only without an Orbit address: a module that is off is explained by the page itself.
- [ ] **Step 2: Search entries** in `onCreateSearchArray`, next to the emoji one, ids 29010–29014, only with an Orbit address: Cloud Backup, Show that I use mauve, Show marks, Show badges, Delete all my data. Each opens its screen through `forLink`.
- [ ] **Step 3: Remove** the three rows and their methods from General, both cloud header icons, `OpenExteraCloudActivity`, `askWhatToKeep` and every string nothing uses anymore (check each `OECloud*`, `OEGeneralShowClientMark*`, `OEGeneralShowExtraBadges*` with grep in Java, Kotlin and all `values*` folders).
- [ ] **Step 4: Changelog.** "Your data" now says: "the Orbit page → My data shows everything the mauve server keeps about an account and can delete it". Add to Added: "**Marks and badges:** other people's marks and badges can be hidden separately". Add to Changed: "**Preferences:** the Cloud screen and the mark, badge and data rows of General moved to the Orbit page. Old links open the new screens".
- [ ] **Step 5: Device check.** Expected: links `exteraless/general?r=showClientMark`, `exteraless/general?r=showExtraBadges`, `exteraless/general?r=eraseOrbitData` and `nasettings/exteraless_cloud` open the right screens, connected and not; search finds all five; General ends without a stray divider; no cloud icon in either settings header.
- [ ] **Step 6: Run all unit tests and compile.** Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 7: Commit** in three steps: `Send old cloud and badge links to Orbit`, `Remove the old Cloud screen`, `Move the Orbit rows out of General`
