# Orbit Page 2: Connecting Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Orbit is used for an account only after its owner taps Connect, and Disconnect takes it back.

**Architecture:** "Connected" is a fact stored per Telegram user id in `OrbitConnections`. All requests on behalf of an account go through a new `OrbitSession`, a class without Android calls that refuses to send or log in while the account isn't connected. `OrbitConnector` runs the two scenarios on top of it, and the page gets its First launch state and the connect sheet.

**Tech Stack:** Java 17, OkHttp, SharedPreferences, Telegram custom views, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-22-orbit-page-design.md`, sections Decisions, Connecting, Anti-goals. Mockup: `StateFirst`.

**Before:** `2026-12-22-orbit-page-1-tab.md`. **Next:** `2026-12-22-orbit-page-3-main-screen.md`

## Global Constraints

- Branch `claude/orbit-page`. One logical change per commit, short imperative American English message.
- Every commit that changes the APK raises `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one in that same commit. `MAUVE_VERSION_NAME` stays.
- User-visible changes go to `CHANGELOG.md` under `[Unreleased]`.
- Comments: American English, short, about why.
- English and Russian strings land together in `strings_oe_orbit.xml`.
- **Nothing about an account reaches Orbit before Connect, including the client mark.** Lookups of other people carry no token and keep working.
- Connections, tokens and the "!" flag never get into a settings backup: they live in their own preference files.
- Paths: `java/` is `TMessagesProj/src/main/java/`, `test/` is `TMessagesProj/src/test/java/`.
- Unit tests: `NATIVE_TARGET=SKIP ./gradlew :TMessagesProj:testDebugUnitTest --tests <class>`.
- Device check: `NATIVE_TARGET=x86_64 ./gradlew :TMessagesProj:assembleDebug`, then `adb install -r TMessagesProj/build/outputs/apk/debug/mauve-v*-debug.apk` on Waydroid.

Tokens left by unreleased 1.0 builds don't make an account connected: those devices show Connect. No migration code.

## Review Focus

- A request is on its way while the person disconnects: its 401 must not log the account in again. (Task 2)
- The server is unreachable during Disconnect: the account stays connected and the mark comes back by itself. (Tasks 2, 4)
- Login failed once, the person taps Connect again: it really tries again, without an app restart. (Task 2)
- The person closes the connect sheet by swipe, back or a tap outside: nothing is sent, nothing is stored. (Task 6)
- The person logs out of Telegram and back in: the account is not connected. (Task 3)

---

### Task 1: Connected accounts

**Files:**
- Create: `java/app/exteraless/orbit/OrbitConnections.java`, `test/app/exteraless/FakePreferences.java`
- Test: `test/app/exteraless/orbit/OrbitConnectionsTest.java`

**Interfaces:**
- Produces:
  - `public final class OrbitConnections`, package-private constructor `(SharedPreferences prefs)`, `public static OrbitConnections get()` over the file `mauve_orbit_connections`
  - `public boolean isConnected(long userId)`, key `connected_<userId>`
  - `void setConnected(long userId, boolean connected)`: `false` removes the key
  - `public final class FakePreferences implements SharedPreferences`: in memory, for tests here and in plan 3

- [ ] **Step 1: Write the failing test**

```java
private final OrbitConnections connections = new OrbitConnections(new FakePreferences());

@Test
public void nobodyIsConnectedAtFirst() {
    assertFalse(connections.isConnected(1));
}

@Test
public void connectsAccountsSeparately() {
    connections.setConnected(1, true);
    assertTrue(connections.isConnected(1));
    assertFalse(connections.isConnected(2));
    connections.setConnected(1, false);
    assertFalse(connections.isConnected(1));
}

@Test
public void zeroIsNotAnAccount() {
    connections.setConnected(0, true);
    assertFalse(connections.isConnected(0));
}
```

- [ ] **Step 2: Run it.** Expected: compilation fails, the class doesn't exist.
- [ ] **Step 3: Implement** both classes with the signatures above.
- [ ] **Step 4: Run it.** Expected: PASS.
- [ ] **Step 5: Commit** `Remember which accounts use Orbit`

---

### Task 2: No request without a connection

**Files:**
- Create: `java/app/exteraless/orbit/OrbitSession.java`
- Modify: `java/app/exteraless/orbit/OrbitAccounts.java`, `test/app/exteraless/orbit/FakeServer.java` (a `Runnable onRequest`, run before each answer)
- Test: `test/app/exteraless/orbit/OrbitSessionTest.java`

**Interfaces:**
- Consumes: `OrbitConnections` (Task 1).
- Produces, all blocking:

```java
final class OrbitSession {
    static final String ERROR_NOT_CONNECTED = "not_connected";
    static final class Token { Token(String value, long expiresAt); }
    /** Gets a new token, handing the old one over for revocation. Null when it failed. */
    interface Login { Token login(String oldToken); }

    OrbitSession(OrbitHttp http, SharedPreferences tokens, OrbitConnections connections, LongSupplier clock);
    OrbitHttp.Response send(long userId, Request.Builder request, OrbitHttp.Retry retry, Login login);
    boolean connect(long userId, Login login);
    boolean disconnect(long userId, Login login);
    void forget(long userId);        // token, refusal and connection
    long expiresAt(long userId);     // 0 for none
}
```

  - `OrbitAccounts.connect(int account, long userId)` and `disconnect(int account, long userId)`, both `boolean`; `OrbitAccounts.tokenExpiresAt(long userId)` for My Data in plan 4

- [ ] **Step 1: Write the failing tests.** `login` is a lambda that counts its calls and returns `new Token("t" + calls, now + 30 days)`.

```java
@Test
public void sendsNothingBeforeConnecting() {
    OrbitHttp.Response response = session.send(1, http.request("/v1/backup").get(), Retry.NONE, login);
    assertEquals("not_connected", response.code);
    assertEquals(0, logins);
    assertTrue(server.requests.isEmpty());
}

@Test
public void connectsOnlyWhenTheLoginWorked() {
    assertFalse(session.connect(1, oldToken -> null));
    assertFalse(connections.isConnected(1));
    assertTrue(session.connect(1, login));
    assertTrue(connections.isConnected(1));
}

@Test
public void renewsSilentlyWhileConnected() {
    session.connect(1, login);
    server.answer(401, UNAUTHORIZED).answer(200, "{}");
    assertTrue(session.send(1, http.request("/v1/backup").get(), Retry.NONE, login).isSuccessful());
    assertEquals(2, logins);
    assertEquals("Bearer t2", server.requests.get(1).header("Authorization"));
}

@Test
public void doesNotLogInAgainWhenDisconnectedMeanwhile() {
    session.connect(1, login);
    server.onRequest = () -> connections.setConnected(1, false);
    server.answer(401, UNAUTHORIZED);
    assertEquals("not_connected", session.send(1, http.request("/v1/clients/me").put(OrbitHttp.emptyBody()), Retry.NONE, login).code);
    assertEquals(1, logins);
}

@Test
public void hidesTheMarkBeforeRevokingTheToken() {
    session.connect(1, login);
    server.answer(204, "").answer(204, "");
    assertTrue(session.disconnect(1, login));
    assertEquals("/v1/clients/me", server.requests.get(0).url().encodedPath());
    assertEquals("/v1/auth/session", server.requests.get(1).url().encodedPath());
    assertFalse(connections.isConnected(1));
    assertEquals(0, session.expiresAt(1));
}

@Test
public void staysConnectedWhenOrbitDoesNotAnswer() {
    session.connect(1, login);
    server.answer(500, "{}");
    assertFalse(session.disconnect(1, login));
    server.answer(204, "").answer(500, "{}");
    assertFalse(session.disconnect(1, login));
    assertTrue(connections.isConnected(1));
}

@Test
public void anAlreadyDeadTokenCountsAsRevoked() {
    session.connect(1, login);
    server.answer(204, "").answer(401, UNAUTHORIZED);
    assertTrue(session.disconnect(1, login));
}

@Test
public void connectingAgainClearsARefusal() {
    session.connect(1, login);
    server.answer(401, UNAUTHORIZED).answer(401, UNAUTHORIZED);
    session.send(1, http.request("/v1/backup").get(), Retry.NONE, login);
    assertTrue(session.connect(1, login));
    server.answer(200, "{}");
    assertTrue(session.send(1, http.request("/v1/backup").get(), Retry.NONE, login).isSuccessful());
}
```

- [ ] **Step 2: Run them.** Expected: compilation fails.
- [ ] **Step 3: Move `send`, `token`, `authorize` and `refused`** from `OrbitAccounts` to `OrbitSession`, and check the connection both before the first request and inside the token lock, right before a login. `connect` always logs in, even with a stored token: that token may be the refused one. Tokens keep the file `mauve_orbit_tokens` and its keys. `OrbitAccounts` keeps the version check, the Mini App login and `onLogout`, and holds one `OrbitSession`. Any other answer to the two Disconnect requests is a failure, `503 module_disabled` included: a mark hidden only locally would come back with the module.
- [ ] **Step 4: Run them and `OrbitHttpTest`, `OrbitBackupTest`.** Expected: PASS.
- [ ] **Step 5: Commit** `Require a connection for every account request`

---

### Task 3: Backup and mark follow the connection

**Files:**
- Modify: `java/app/exteraless/backup/CloudBackup.java`, `java/app/exteraless/badges/ClientMarkSync.java`, `java/app/exteraless/orbit/OrbitAccounts.java` (`onLogout`, `eraseData`), `java/app/exteraless/settings/OpenExteraGeneralActivity.java` (rows 215–217), `java/org/telegram/messenger/NotificationCenter.java`

**Interfaces:**
- Consumes: `OrbitConnections.get()` (Task 1), `OrbitSession.forget`, `OrbitAccounts.disconnect` (Task 2).
- Produces:
  - `CloudBackup.accounts()` returns connected accounts only; `account()` is -1 without any
  - `ClientMarkSync.pause(long userId)`: no new mark requests while an account disconnects; `resume(long userId)` forgets when the mark was last sent and checks the account, so a still connected one shows it again
  - `CloudBackup.disconnectAccount(int account, Utilities.Callback<Boolean> callback)`: beside `eraseAccountData` and like it under the operation lock; on success turns auto-save off if this was the backup account
  - global notification `orbitStateDidChange`, posted on the UI thread when a connection, the backup account, auto-save or the last save changes

- [ ] **Step 1: `CloudBackup.accounts()`** also asks `OrbitConnections`. Auto-save carried over from 0.6 stays on and does nothing until there is a connected account; `KEY_PENDING` must survive those attempts.
- [ ] **Step 2: `ClientMarkSync.check`** returns early for an account that isn't connected or is paused. Delete `KEY_ERASED` and everything around it, including turning the switch off in `onDataErased`: a deleted account is simply not connected, and the switch belongs to all accounts.
- [ ] **Step 3: Ending a connection.** `onLogout` and a successful `eraseData` call `forget`. `eraseAccountData` keeps turning auto-save off for the backup account.
- [ ] **Step 4: General.** Until plan 4 the "Delete my data" row is shown only when `CloudBackup.accounts()` isn't empty.
- [ ] **Step 5: Run all unit tests, compile.** Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `Tie the backup and the client mark to the connection`

---

### Task 4: Connect and Disconnect

**Files:**
- Create: `java/app/exteraless/orbit/OrbitConnector.java`
- Test: `test/app/exteraless/orbit/OrbitConnectorTest.java`

**Interfaces:**
- Consumes: `Orbit.refreshNow` (plan 1), `OrbitAccounts.connect` (Task 2), `ClientMarkSync.pause/resume` and `CloudBackup.disconnectAccount` (Task 3).
- Produces, UI thread in and out:
  - `enum Outcome { CONNECTED, UNREACHABLE, OUTDATED, LOGIN_FAILED }`
  - `enum BackupStep { NOTHING, SAVE, ASK }`
  - `static void connect(int account, Utilities.Callback<Outcome> callback)`
  - `static void disconnect(int account, Utilities.Callback<Boolean> callback)`
  - `static BackupStep backupStep(boolean firstAccount, boolean autoSave, OrbitBackup.Status cloud, boolean ownCopy)`

- [ ] **Step 1: Write the failing test**

```java
@Test
public void savesWhenThereIsNoCopy() {
    assertEquals(SAVE, backupStep(true, true, Status.EMPTY, false));
    assertEquals(SAVE, backupStep(true, true, Status.OK, true));
}

@Test
public void asksAboutACopyFromAnotherDevice() {
    assertEquals(ASK, backupStep(true, true, Status.OK, false));
}

@Test
public void uploadsNothingWithAutoSaveOff() {
    assertEquals(NOTHING, backupStep(true, false, Status.EMPTY, false));
}

@Test
public void aSecondAccountLeavesTheBackupAlone() {
    assertEquals(NOTHING, backupStep(false, true, Status.EMPTY, false));
}

@Test
public void leavesUnreadableCopiesAlone() {
    assertEquals(NOTHING, backupStep(true, true, Status.NEWER_FORMAT, false));
    assertEquals(NOTHING, backupStep(true, true, Status.FAILED, false));
}
```

- [ ] **Step 2: Run it.** Expected: compilation fails.
- [ ] **Step 3: Implement.** `connect`: without a config call `refreshNow` first, `false` is `UNREACHABLE`; below the minimum version is `OUTDATED`; then log in, and on success post `orbitStateDidChange` and call `ClientMarkSync.checkAll()`. `disconnect`: pause the mark, call `CloudBackup.disconnectAccount`, resume the mark whatever the outcome, post `orbitStateDidChange`.
- [ ] **Step 4: Run it.** Expected: PASS.
- [ ] **Step 5: Commit** `Add connecting to and disconnecting from Orbit`

---

### Task 5: Shared backup actions

**Files:**
- Create: `java/app/exteraless/backup/BackupActions.java`
- Modify: `java/app/exteraless/settings/OpenExteraCloudActivity.java`

**Interfaces:**
- Produces: `public final class BackupActions`, constructor `(BaseFragment fragment, Listener listener)`; `interface Listener { void onStateChanged(State state); void onResult(OrbitBackup.Result result); }`; `enum State { IDLE, SAVING, RESTORING, DELETING }`; methods `save()`, `askAndRestore()`, `askAndDelete()`, `askWhatToKeep(OrbitBackup.Result foreign)`, `chooseAccount()`, `showError(int title, OrbitBackup.Result result)`.

- [ ] **Step 1: Move** the dialogs and operations out of `OpenExteraCloudActivity` (from `showError` to `clear`) without changing texts or behavior. `askWhatToKeep` is the `OECloudFound` dialog; its Cancel keeps auto-save on, and `CloudBackup` won't replace the foreign copy.
- [ ] **Step 2: Device check** on the old Cloud screen with a connected account: save, restore with a restart, clear, account choice, an error with the network off. Expected: as before.
- [ ] **Step 3: Commit** `Share the backup actions between screens`

---

### Task 6: First launch and the sheet

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitHeroView.java`, `java/app/exteraless/orbit/ui/OrbitConnectSheet.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`

**Interfaces:**
- Consumes: `OrbitConnector` (Task 4), `BackupActions.askWhatToKeep` (Task 5).
- Produces:
  - `OrbitHeroView` with `setAccount(TLRPC.User user, CharSequence status)`, `setTexts(CharSequence title, CharSequence subtitle)`, `setLook(Look look)`, `enum Look { DETACHED, SAVED }`; plan 5 adds more looks
  - `OrbitConnectSheet(BaseFragment fragment, Utilities.Callback<Boolean> onConnect)`: the callback gets the auto-save choice

- [ ] **Step 1: Hero**, from the mockup: 236dp minimum height, 296dp for states with a longer text, always growing with the text; padding 20dp; avatar 36dp top left with name and status beside it; title 28sp medium, subtitle 15sp. Top right: outer ring 380dp at -190dp, dashed 1.5dp; inner ring 248dp at -124dp, 2dp, dashed for `DETACHED` and solid for `SAVED`; a 64dp quarter circle in the corner; cloud circle 48dp and lock circle 32dp on the inner and outer ring. Colors come from the theme: accent, 12% accent, 30% accent over the gray background, card, muted text.

- [ ] **Step 2: First launch list:** hero, Connect button (48dp, filled), the sign-in note, header "What you get", three rows. Connected shows, until plan 3, the hero with "Connected" and one row "Cloud backup" that opens the old Cloud screen.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitNotConnected` | Not connected | Не подключено |
| `OEOrbitConnected` | Connected | Подключено |
| `OEOrbitConnectTitle` | Connect to Orbit | Подключите Orbit |
| `OEOrbitConnectText` | Orbit keeps your mauve settings safe and shows other people that you use mauve. | Orbit хранит ваши настройки mauve и показывает другим, что вы пользуетесь mauve. |
| `OEOrbitConnectAs` | Connect as %1$s | Подключить: %1$s |
| `OEOrbitSignInNote` | Sign-in goes through @MauveOrbitBot. No password or phone number needed. | Вход идёт через @MauveOrbitBot. Пароль и номер телефона не нужны. |
| `OEOrbitWhatYouGet` | What you get | Что это даёт |
| `OEOrbitBackup` | Cloud backup | Облачный бэкап |
| `OEOrbitBackupPitch` | Your mauve settings on every device | Ваши настройки mauve на всех устройствах |
| `OEOrbitMark` | mauve mark | Метка mauve |
| `OEOrbitMarkPitch` | On from the start, you can turn it off | Включена сразу, её можно выключить |
| `OEOrbitBadges` | Badges | Бейджи |
| `OEOrbitBadgesPitch` | See them next to names in chats | Видны рядом с именами в чатах |

When the mark switch is already off, the mark row says `OEOrbitMarkOff`: "Off, you can turn it on" / «Выключена, её можно включить».

- [ ] **Step 3: Sheet**, only when `CloudBackup.accounts()` is empty; otherwise Connect goes straight to the login. Title `OEOrbitConnectAs`, text, a "Save automatically" switch that is **on**, a Connect button. The switch is hidden when a loaded config has the backup module or feature off.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitSheetText` | mauve will save your settings to Orbit after every change. You can turn this off now or later. | mauve будет сохранять настройки в Orbit после каждого изменения. Это можно выключить сейчас или потом. |
| `OEOrbitAutoSave` | Save automatically | Сохранять автоматически |
| `OEOrbitAutoSaveInfo` | After every change in settings | После каждого изменения настроек |
| `OEOrbitConnect` | Connect | Подключить |
| `OEOrbitConnecting` | Connecting… | Подключение… |
| `OEOrbitConnectFailed` | Couldn't connect to Orbit | Не удалось подключиться к Orbit |
| `OEOrbitLoginFailed` | Telegram or @MauveOrbitBot didn't confirm the account. Try again. | Telegram или @MauveOrbitBot не подтвердил аккаунт. Попробуйте ещё раз. |

- [ ] **Step 4: After the login:** `CONNECTED` for the first account sets the backup account and auto-save from the sheet, then follows `OrbitConnector.backupStep`: `SAVE` saves, `ASK` opens `askWhatToKeep`. The other outcomes bring the button back and show `OEOrbitConnectFailed` with `OECloudUnavailable`, `OEOrbitLoginFailed` or, for `OUTDATED`, `OEUpdateRequiredTitle`.

- [ ] **Step 5: Device check** with a proxy or server log open. Expected:
  - App start, chats and profiles before Connect: only `/v1/config` and `/v1/lookup`.
  - Closing the sheet by swipe, back and outside tap: no request, still "Not connected".
  - Auto-save off in the sheet: connected, mark sent, no backup request with a body.
  - Network off: button comes back, bulletin says why, a second try works once the network is on.
  - A second account connects without the sheet, the backup account doesn't change.

- [ ] **Step 6: Commit** `Offer to connect to Orbit` (the hero view as its own commit first, `Add the Orbit hero card`)

---

### Task 7: Disconnect, the "!" and the changelog

**Files:**
- Create: `java/app/exteraless/orbit/ui/OrbitTabHint.java`
- Modify: `java/app/exteraless/orbit/ui/OrbitActivity.java`, `java/org/telegram/ui/MainTabsActivity.java`, `CHANGELOG.md`

**Interfaces:**
- Consumes: `OrbitConnector.disconnect` (Task 4), `orbitStateDidChange` (Task 3).
- Produces: `OrbitTabHint.isNeeded()`, `OrbitTabHint.onOpened()`; flag `opened` in the file `mauve_orbit_page`, one for the whole device.

- [ ] **Step 1: "!"** on the Orbit tab with `setCounter("!", true, true)` while `isNeeded()`, as Contacts does for its permission. `OrbitActivity` calls `onOpened()` from `onParentTabAppear` as a tab and from `onResume` as a pushed screen: neighbor tabs are created and resumed ahead of time, and that is not opening. The flag must not live in `Orbit.prefs()`, which is cleared when a stored config is broken.

- [ ] **Step 2: Disconnect** is the last menu item, red (`msg_leave`), only for a connected account and not below the minimum version. It asks, shows a spinner that can't be canceled, and on failure says why.

| Key | English | Russian |
|-----|---------|---------|
| `OEOrbitDisconnect` | Disconnect | Отключить |
| `OEOrbitDisconnectTitle` | Disconnect from Orbit? | Отключить Orbit? |
| `OEOrbitDisconnectText` | Others will stop seeing that %1$s uses mauve, and settings will no longer be saved automatically. The backup stays in Orbit. | Другие перестанут видеть, что %1$s пользуется mauve, а настройки больше не будут сохраняться сами. Бэкап останется в Orbit. |
| `OEOrbitDisconnectFailed` | Couldn't disconnect. Your mark can only be hidden with a connection to Orbit. | Не удалось отключить. Чтобы скрыть метку, нужна связь с Orbit. |

The words about saving are left out for an account that doesn't hold the backup (`OEOrbitDisconnectTextMark`, the first sentence only).

- [ ] **Step 3: Changelog.** Add to Added:

```markdown
- **Orbit is opt-in:** nothing about your account goes to the mauve server until
  you tap Connect on the Orbit page. Each account connects separately and can
  disconnect at any time.
```

In Changed, Cloud backup, replace "upload your settings again, or leave auto-sync on and it happens by itself" with "connect to Orbit and save your settings again. If auto-sync was on in 0.6, it goes on after you connect".

- [ ] **Step 4: Device check.** Expected: "!" on a fresh install, still there after swiping only as far as Chats, gone after opening the page either way and after a restart; Disconnect with the network off keeps "Connected", and the mark is visible to another account after the network returns; Disconnect with the network on hides the mark and ends in First launch; logging out of Telegram and in again shows First launch.

- [ ] **Step 5: Run all unit tests.** Expected: PASS.

- [ ] **Step 6: Commit** `Add disconnecting from Orbit` and `Mark the Orbit tab until it is opened`
