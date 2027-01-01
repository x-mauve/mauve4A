# Mauve Keyring 3: Rules Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task, by yourself, without subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Everything Keyring remembers besides phrases, the reading of the bot's marks, and the state machine that decides what happens when the bot asks.

**Architecture:** Plain Java, tested on the JVM. `KeyringRequests` is one object per open chat with the bot: events go in, a `Reaction` comes out. It never sends or shows anything itself. Whether a phrase may leave is decided here and nowhere else.

**Tech Stack:** Java 17, Gson, `TLRPC` classes, JUnit 4.

**Spec:** "Accounts and modes", "Entering when the bot asks", "Offering to save", "Entry history", "Contract with Aether".

**Look:** nothing visible.

**Before:** `…-1-foundation.md`. **Next:** `…-6-protection.md`, `…-8-chat.md`.

## Global Constraints

See `2026-12-28-mauve-keyring-0-overview.md`.

## Review Focus

- A wrong saved phrase: the bot asks again in the same message, and nothing is entered a second time. (Task 4)
- The fingerprint takes a while, and the bot's screen changes meanwhile: nothing is sent. (Task 4)
- The bot shows a message from the archive that carries a link like the mark. (Task 3)
- Aether adds a field or a value mauve doesn't know: the rest of the mark still works. (Task 3)
- Two screens of the bot ask, an old one and a new one: the one that asked last counts. (Task 4)

---

### Task 1: Settings

**Files:**
- Create: `keyring/KeyringSettings.java`
- Test: `test/keyring/KeyringSettingsTest.java`

**Interfaces:**

```java
/** What Keyring remembers besides phrases, in state.json. Thread safe. */
final class KeyringSettings {
    KeyringSettings(KeyringFile file);
    KeyringMode mode(long userId);                     // ASK when nothing was chosen
    void setMode(long userId, KeyringMode mode);
    boolean isPaused();           void setPaused(boolean paused);
    KeyringConfirm confirm();     void setConfirm(KeyringConfirm confirm);      // EVERY_TIME by default
    boolean offers(long userId);  void setOffers(long userId, boolean offers);  // true by default
    long rejectedAt(long userId); void setRejected(long userId, long time);     // 0: not rejected
    boolean isLost();             void setLost(boolean lost);
    int wrongPasswords();         long passwordWait();   void setPasswords(int wrong, long waitMillis);
    void forget(long userId);     // mode, offers, rejection
    void clear();                 // everything
}
```

- [x] **Step 1: Write the failing tests:** `hasTheDefaultsOfTheSpec`; `remembersEverything` over a reopened file; `anUnknownNameIsTheDefault` (a mode and a stop from a newer version); `aBrokenFileMeansDefaultsAndAsking` (never AUTOMATIC, never a longer time); `forgettingTouchesOneAccount`; `clearLeavesNothing`.
- [x] **Step 2: Run, implement, run.** Expected: FAIL, then PASS. Setters write at once and don't throw: a failed write is logged and the value stays in memory.
- [x] **Step 3: Commit** `Remember the settings of Keyring`

### Task 2: History

**Files:**
- Create: `keyring/KeyringHistory.java`
- Test: `test/keyring/KeyringHistoryTest.java`

**Interfaces:**

```java
final class KeyringHistory {
    static final int LIMIT = 200;
    KeyringHistory(KeyringFile file);
    long add(long userId, long time, KeyringEntry.Way way, KeyringEntry.Result result);   // the id of the line
    void change(long id, KeyringEntry.Result result);        // a line that is gone is ignored
    List<KeyringEntry> all();                                // newest first
    long last(long userId);                                  // time, 0 for none; userId 0: any account
    void forget(long userId);
    void clear();
}
```

- [x] **Step 1: Write the failing tests:** `newestFirst`; `keepsTheLast200`; `changesTheResultOfALine`; `aLineThatIsGoneCantBeChanged`; `idsDontRepeatAfterReopening`; `lastIgnoresDeclinedLines` (only a phrase that was sent is an entry); `forgetsOneAccount`.
- [x] **Step 2: Run, implement, run.** Expected: FAIL, then PASS.
- [x] **Step 3: Commit** `Keep a history of entries`

### Task 3: The mark

**Files:**
- Create: `keyring/KeyringMark.java`
- Test: `test/keyring/KeyringMarkTest.java`

**Interfaces:**

```java
/** What a message of the Aether bot says about itself in a hidden link. */
public record KeyringMark(boolean asks, Last last) {
    public enum Last { NONE, OK, BAD }
    public static final KeyringMark NONE = new KeyringMark(false, Last.NONE);
    static KeyringMark parse(String url);                          // NONE for anything else
    public static KeyringMark of(TLRPC.Message message, long botId);
}
```

- `parse`: scheme `tg`, host `keyring`, `v=1`. `asks` only for `ask=current`. Scheme and host are one constant.
- `of`: the peer and the sender are the bot, `out` is false, no `fwd_from`, no `via_bot_id`; the first entity is a `TL_messageEntityTextUrl` with offset 0 and length 1; the character under it is U+200B.

- [x] **Step 1: Write the failing tests of `parse`:** each line of the table "Screen of the bot"; `ignoresUnknownFieldsAndValues` (`?v=1&ask=current&slot=7`, `ask=new` doesn't ask, `last=maybe` is NONE); `ignoresAnotherVersion`, also a missing one; `ignoresOtherLinks` (`tg://resolve?domain=keyring`, `https://keyring/?v=1&ask=current`, null, a broken escape); `theOrderOfFieldsDoesntMatter`; `aRepeatedFieldIsNoMark`.
- [x] **Step 2: Write the failing tests of `of`:** `readsTheMarkOfTheBot`; and NONE for each: another sender, an outgoing message, a forwarded one, one through an inline bot, offset 1, length 2, a visible character, the link as the second entity.
- [x] **Step 3: Run, implement, run.** Expected: FAIL, then PASS.
- [x] **Step 4: Commit** `Read the hidden marks of the Aether bot`

### Task 4: Requests

**Files:**
- Create: `keyring/KeyringRequests.java`
- Test: `test/keyring/KeyringRequestsTest.java`

**Interfaces:**

```java
/** Decides what happens while the bot waits for a phrase. One per open chat, UI thread only. */
final class KeyringRequests {
    enum Step { NOTHING, SHEET, CONFIRM }                    // what opens by itself now
    enum Outcome { NONE, ACCEPTED, REJECTED, SILENT }        // of the phrase that was sent from Keyring
    enum Offer { NONE, SAVE, REPLACE }
    record Reaction(Step step, Outcome outcome, Offer offer) { static final Reaction NOTHING; }

    /** Read anew on every event. */
    interface Account { boolean saved(); boolean rejected(); boolean paused(); boolean offers(); KeyringMode mode(); }

    static final long ANSWER_TIME = 30_000, TYPED_TIME = 60_000;

    KeyringRequests(Account account, KeyringClock clock);
    Reaction onMessage(int id, int date, KeyringMark mark, boolean live);   // date: of the edit, or of the message
    void onDeleted(int id);
    boolean pill();
    int request();                       // the number of the request, 0 for none; the caller remembers it for canEnter
    boolean canEnter(int request);       // asked again after the confirmation, right before sending
    void declined();                     // Not now, or a cancelled confirmation
    void sending();                      // hides the pill; request() is another one from here on
    void sent();                         // the answer is awaited from here
    void failed();                       // the pill comes back
    Reaction onTime();                   // SILENT once the answer is late
    long nextCheckIn();                  // milliseconds, -1 for never
    void typed(KeyringPhrase phrase);    // takes it; the text the person sent while the bot asks
    KeyringPhrase takeOffered();         // after an Offer; null otherwise
    void close();                        // wipes
}
```

Rules, all from the spec:

| Event | Result |
|-------|--------|
| A live message asks, nothing was opened for this request yet, `saved`, not `rejected`, not `paused` | AUTOMATIC: CONFIRM, ASK: SHEET, OFF: NOTHING |
| The same, but not live | NOTHING; the pill is there |
| The same request again, edited or not | NOTHING |
| The message that asks loses the mark or is deleted | The request is over; the next one is new |
| A message with an older date than the current request | Ignored |
| `last` within `ANSWER_TIME` after `sent()` | ACCEPTED or REJECTED, once |
| `last=ok` within `TYPED_TIME` after `typed()`, nothing of Keyring's under way, `offers`, not `paused` | SAVE without a saved phrase, REPLACE when `rejected`, else NONE |
| `last=bad` after `typed()` | The typed text is wiped |

- `pill()`: a request stands, `saved`, not `rejected`, not `paused`, not between `sending()` and the outcome, not within `ANSWER_TIME` after `typed()` until the bot answers.
- `canEnter(request)`: `pill()` is true, and the request is still the same. One number is good for one sending.
- An answer that comes before `sent()` counts, but nothing else is sent until `sent()` or `failed()`.
- `typed` without a standing request wipes the phrase at once. A second text replaces the first.
- A `last=bad` that comes with `ask` keeps the request standing: it is the same request, so nothing opens by itself.

- [x] **Step 1: Write the failing tests,** one for each line of the table and each sentence under it. Names of the ones that matter most: `neverEntersTwiceForOneRequest`; `aRejectedPhraseStopsEverything`; `confirmedTooLateSendsNothing` (`canEnter` is false after the mark is gone, after another message asks, after pausing); `anOldScreenDoesntTakeOver`; `openingTheChatOnlyShowsThePill`; `offIsOnlyThePill`; `aResultWithoutSendingMeansNothing`; `silenceIsNotedOnceAndThePillReturns`; `aTypedPhraseIsWipedAfterAMinute`; `typedWhileNobodyAsksIsNotKept`.
- [x] **Step 2: Run them.** Expected: compilation fails.
- [x] **Step 3: Implement.** Run. Expected: PASS.
- [x] **Step 4: Commit** `Decide what to do when the bot asks for a phrase`

### Task 5: The whole stage

- [x] **Step 1: Run** `--tests 'app.exteraless.keyring.*'`. Expected: PASS.
- [x] **Step 2: Go through Review Focus** and write the result into the report.
