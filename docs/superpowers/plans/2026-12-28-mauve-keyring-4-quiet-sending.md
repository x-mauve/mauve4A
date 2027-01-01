# Mauve Keyring 4: Quiet Sending Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A phrase can go to the Aether bot past plugin hooks, logs and the message database, and plugins can't reach the classes and files of Keyring.

**Architecture:** An empty interface marks a request as quiet, and `ConnectionsManager` leaves out everything that looks at requests. `KeyringSender` sends one message and hides it with the code that already hides the pairing message. The plugin gates get Keyring next to Aether.

**Tech Stack:** Java 17, `ConnectionsManager`, Python for the gates, pytest, JUnit 4.

**Spec:** "Quiet sending", "Plugins", "Security".

**Look:** nothing visible.

**Before:** `…-1-foundation.md`. **Next:** `…-8-chat.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`. Also:

- An ordinary request behaves exactly as before. The change in `ConnectionsManager` is as small as it can be, because every upstream sync touches this file.

## Review Focus

- A plugin with `messages.read` hooks `TL_messages_sendMessage` before and after: it sees nothing of Keyring. (Task 2)
- A debug build with logs on: neither the request nor the answer is in the log, `tl` dump included. (Task 2)
- An error from Telegram with "show RPC errors" switched on: the toast has no phrase. (Task 2)
- The account of the chat was replaced by another one while the prompt was open. (Task 3)
- Aether's pairing works as before. (Task 1)

---

### Task 1: Share the hiding of a sent message

**Files:**
- Create: `java/app/exteraless/aether/AetherSentMessage.java`
- Modify: `java/app/exteraless/aether/TelegramPairing.java` (`hide`, `deleteMessage`, `deleteChat` move out)

**Interfaces:**

```java
/** Takes a message to the bot out of the answer, so no chat shows it, and deletes it on both sides. */
public final class AetherSentMessage {
    public static void hide(int account, TLRPC.Updates updates, long randomId, long botId, boolean chatExists);
}
```

- [x] **Step 1: Move the code** without changing what it does. Run `--tests 'app.exteraless.aether.*'`. Expected: PASS.
- [x] **Step 2: Commit** `Share the hiding of messages to the Aether bot`

### Task 2: Quiet requests

**Files:**
- Create: `keyring/QuietRequest.java`, a public empty interface: "A request nobody in the app may look at: no plugin hooks, no logs."
- Modify: `tg/tgnet/ConnectionsManager.java` (`sendRequestInternal`, ~453–600)

- [x] **Step 1: Read `sendRequestInternal` to its end** and list every place that gets the request, the answer or the error text. Known: the log line at the start, `AyuGhostUtils.interceptRequest`, `executePreRequestHook`, `FeedRequestNormalizer`, the error log, `ErrorDatabase.showErrorToast`, "java received", `dumpResponseAndRequest`, `executePostRequestHook`, the repeated send after `CONNECTION_NOT_INITED`.
- [x] **Step 2: Implement.** `final boolean quiet = object instanceof QuietRequest;` at the top, and each of these places asks it. The repeated send keeps the request, so it stays quiet. A quiet request that fails logs only the error code.
- [x] **Step 3: Look at the native side:** `grep -n "DEBUG_D" TMessagesProj/jni/tgnet/*.cpp` for lines that print bodies. Expected: none prints the content. Write into the report what you found.
- [x] **Step 4: Compile** with `NATIVE_TARGET=SKIP`. Expected: BUILD SUCCESSFUL.
- [x] **Step 5: Commit** `Keep some requests away from plugins and logs`

### Task 3: The sender

**Files:**
- Create: `keyring/KeyringSender.java`
- Test: `test/keyring/KeyringSenderTest.java`

**Interfaces:**

```java
final class KeyringSender {
    interface Done { void run(boolean sent); }               // on the UI thread, exactly once
    static final class Message extends TLRPC.TL_messages_sendMessage implements QuietRequest {}
    static Message message(TLRPC.InputPeer peer, KeyringPhrase phrase, long randomId);
    /** Closes the phrase. Sends nothing if the account isn't userId's anymore. */
    static void send(int account, long userId, TLRPC.User bot, KeyringPhrase phrase, Done done);
}
```

- [x] **Step 1: Write the failing tests:** `isQuiet`; `hasTheTextAndNothingElse` (`message` is the phrase, `silent` and `no_webpage` are true, no entities, no reply, no schedule); `leavesNoTextBehind` (after `forget()` its `message` is an empty text).
- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** `RequestFlagFailOnServerErrors`. An answer that is `Updates` goes to `AetherSentMessage.hide` with `chatExists = true`, since the chat is open, and is a success; anything else isn't. `Message.forget()` drops the text once the answer or the error is there. Not `SendMessagesHelper`, not `BotAccountRouter`: the chat's account is the right one.
- [x] **Step 4: Run them.** Expected: PASS.
- [x] **Step 5: Commit** `Send a phrase without leaving traces`

### Task 4: Closed to plugins

**Files:**
- Modify: `java/app/exteraless/plugins/PluginSinkGate.java` (`DENIED_CLASSES` ~86; `mayNameAppSecret`, `appSecretPermission` ~1420–1470); `python/extera_utils/plugin_loader.py` (497); `python/extera_utils/audit_gate.py` (`protected_permission` ~447)
- Test: `tests/test_reflection_gate.py` (52, 283), `tests/test_storage_gate.py` (392), `tests/test_java_path_gate.py` (71)

- `app.exteraless.keyring.` is closed always, like `app.exteraless.aether.`.
- Everything under `<data dir>/no_backup/keyring/` needs `hooks` for reading, writing, renaming and deleting, on both sides. The directory itself too, or a plugin could move it away. A file of a plugin that is only named `keyring` isn't touched.

- [x] **Step 1: Write the failing tests** next to the ones of Aether: `test_keyring_is_closed_to_plugins`; `test_the_vault_needs_hooks` for `vault.json`, `state.json`, `history.json`, a temporary file, the directory, and a path through a symbolic link and `..`; `test_java_needs_hooks_for_the_vault`; `test_a_plugin_may_have_a_keyring_of_its_own`.
- [x] **Step 2: Run** `uv run --no-project --with pytest --with pyyaml python -m pytest tests/test_reflection_gate.py tests/test_storage_gate.py tests/test_java_path_gate.py -q`. Expected: the new ones fail.
- [x] **Step 3: Implement,** then run all of `tests/`. Expected: PASS, and no more skipped tests than before.
- [x] **Step 4: Commit** `Close Keyring to plugins`

### Task 5: The whole stage

- [x] **Step 1: Run** `--tests 'app.exteraless.*'` and all of `tests/`. Expected: PASS.
- [x] **Step 2, on a device:** connect and disconnect Aether Native once. Expected: the pairing message never shows. Without a device or an account for it, list it in the report. Checked on 2027-01-01 in stage 5 on a screen recording with the chat and the chat list side by side.
- [x] **Step 3: Go through Review Focus** and write the result into the report. What only stage 8 can prove, say so.
