# Mauve Keyring 8: Chat Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** In the chat with the Aether bot, mauve enters the saved phrase when the bot asks, shows the pill, learns what Aether thought of it, and offers to save a phrase typed by hand.

**Architecture:** `KeyringChat` belongs to one open `ChatActivity`. It feeds the chat's events into `KeyringRequests` and carries out what comes back with `Keyring.enter`, `KeyringSender`, the sheets and the history. `ChatActivity` and `SendMessagesHelper` get single lines that call it.

**Tech Stack:** Java 17, `ChatActivity`, `NotificationCenter`, `BottomSheet`, the glass drawables of the chat.

**Spec:** "Entering when the bot asks", "Offering to save", "Contract with Aether", "Security".

**Look:** boards `ChatButton`, `AskFirst`, `SaveOffer`; "Sheets" and "The pill in the chat" of the visual spec. **If you can't open the canvas, stop and ask for it.**

**Before:** `…-4-quiet-sending.md`, `…-7-sheets.md`, and an Aether with the marks running locally. **Next:** `…-9-finish.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`. Also:

- **First check that the marks arrive.** If the bot's message has no `tg://keyring` link, stop and tell the owner. Don't recognize the request in any other way.
- Only `KeyringRequests` decides. If a case is missing there, add it there with a test, not here.
- A test account and a test phrase. Wrong phrases are counted by Aether and shut the archive for a while.

## Review Focus

- The bot asks again after a wrong phrase: nothing is sent a second time, in every mode. (Task 2)
- Cancel in the bot is tapped on another device while the prompt is open. (Task 2)
- The chat is open in a preview, in a bubble or behind the passcode: nothing opens. (Task 1)
- The account is switched, or the chat is closed, between the confirmation and the sending. (Task 2)
- An ordinary chat, a group and another bot cost nothing and show nothing. (Task 1)

---

### Task 1: Listening to the chat

**Files:**
- Create: `keyring/KeyringChat.java`
- Modify: `tg/ui/ChatActivity.java`: creation after the user is known; `onResume` (~33622), `onPause` (~33855), `onFragmentDestroy` (~3865); `messagesDidLoad` (~23552), `didReceiveNewMessages` (~25125), `replaceMessagesObjects` (~26563), `messagesDeleted`; `tg/messenger/SendMessagesHelper.java` (`sendMessage(SendMessageParams)`, ~4529, before the plugin hooks)

**Interfaces:**

```java
public final class KeyringChat {
    /** Null unless this is the bot of BuildConfig.AETHER_BOT and Keyring is available. */
    public static KeyringChat of(ChatActivity chat);
    public void onMessages(List<MessageObject> messages, boolean arrived);   // arrived: new or edited just now
    public void onDeleted(List<Integer> ids);
    public void onResume();
    public void onPause();
    public void onDestroy();
    /** What the person sends to the bot. Called for every message, so it leaves at once when no chat waits. */
    public static void onSending(int account, long peer, CharSequence text);
}
```

- The bot is matched with `UserObject.getPublicUsername` and its other active usernames, ignoring case, and must be a bot.
- Live: `arrived`, the chat is resumed, not a preview, not a bubble, no passcode (`AndroidUtilities.needShowPasscode()`, `SharedConfig.isWaitingForPasscodeEnter`), and the message is under 60 seconds old by the server's clock.
- Of loaded messages only those with a mark are passed on, in the order of their dates.

- [ ] **Step 1: Implement,** log nothing about the content. `KeyringRequests` gets a clock and an `Account` that reads `Keyring`.
- [ ] **Step 2: Check the marks** of the local Aether on the device with a temporary log line of the mark only: each row of the table "Screen of the bot".
- [ ] **Step 3: Commit** `Notice when the Aether bot asks for a phrase`

### Task 2: Entering

**Files:**
- Create: `keyring/ui/KeyringEnterSheet.java`
- Modify: `keyring/KeyringChat.java`

**Interfaces:** `KeyringEnterSheet.show(BaseFragment from, int account, Utilities.Callback<Boolean> done)`: true for Enter. "Don't ask again" sets AUTOMATIC, and only together with Enter.

- [ ] **Step 1: The way of one entry:** remember `request()` and the user id; sheet if asked for; `Keyring.enter`; then `canEnter(request)` and the same user, else the phrase is closed and nothing is sent; `sending()`; `KeyringSender.send`; `sent()` or `failed()`.
- [ ] **Step 2: History.** A line when the phrase was sent, with the way it was: AUTOMATIC, ASKED, PILL. `REJECTED` and `SILENT` change this line. Not now and a cancelled confirmation in ASK or AUTOMATIC are a DECLINED line; a cancelled pill isn't.
- [ ] **Step 3: Outcomes.** REJECTED: `setRejected`, the bulletin `OEKeyringNotAccepted` with the button `OEKeyring` that opens the page. A failed sending: `OEKeyringNotSent`. SILENT: only the history.
- [ ] **Step 4: Device check:** all three modes; "Every time" and "Once a minute"; right and wrong phrases; opening and reissuing; the connection cut before and after sending. Expected: the phrase is never seen in the chat, not even for a moment.
- [ ] **Step 5: Commit** `Enter the saved phrase when the bot asks`

### Task 3: The pill

**Files:**
- Create: `keyring/ui/KeyringPillView.java`
- Modify: `tg/ui/ChatActivity.java`: added next to `sideControlsButtonsLayout` (~8109), moved in `updatePagedownButtonsPosition` (~12738) and `checkUi_sideControlsLayoutPosition` (~53121)

- [ ] **Step 1: Implement** by the visual spec. Its background comes from `glassBackgroundDrawableFactory` with `blurredBackgroundButtonsColorProvider`, as the side buttons have it. The view is made when it is needed for the first time.
- [ ] **Step 2: Hiding:** selected messages, search in the chat, recording, the bot's keyboard or a sheet over the field.
- [ ] **Step 3: Device check:** keyboard open and closed, reply panel, a dark chat theme, a wallpaper, blur off, landscape, a tablet width, the scroll-down button.
- [ ] **Step 4: Commit** `Offer the saved phrase above the message field`

### Task 4: Offering to save

**Files:**
- Create: `keyring/ui/KeyringOfferSheet.java`
- Modify: `keyring/KeyringChat.java`

**Interfaces:** `KeyringOfferSheet.show(BaseFragment from, int account, boolean replace, KeyringPhrase phrase)`: takes the phrase and closes it whatever happens.

- [ ] **Step 1: Implement** by the board and the visual spec. Save calls `Keyring.save` with the mode ASK for a new phrase and null for a replacement; a cancelled confirmation leaves the sheet open. The check box counts with both buttons. Without protection Save leads to Protect Keyring, and the phrase is typed again there: it isn't handed from screen to screen.
- [ ] **Step 2: Device check:** a new phrase, a replaced one after a rejection, "Don't offer", paused, the chat closed at once after typing.
- [ ] **Step 3: Commit** `Offer to save a phrase that Aether accepted`

### Task 5: The whole stage

- [ ] **Step 1: A test plugin** with `messages.read` and `messages.send` that hooks `TL_messages_sendMessage`, updates and sent messages, and writes what it sees into its log. Enter a phrase from Keyring. Expected: it sees none of it. Don't commit the plugin.
- [ ] **Step 2: Search** the logs, `cache4.db` and the files of the app for the test phrase. Expected: nothing.
- [ ] **Step 3: Run** `--tests 'app.exteraless.*'`. Expected: PASS.
- [ ] **Step 4: Go through Review Focus** and write the result into the report.
