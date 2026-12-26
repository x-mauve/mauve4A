# Aether Native in mauve

Status: approved by the owner on 2026-12-23.

Server contract: `docs/modules/native.md` and `internal/native/sign/testdata/vectors.json`
in the Aether repository, version v1 (`4e2627f`). It is finished and doesn't change here.

Mockups: the owner draws them and attaches the artifact to every session whose stage has
a visual part. This document fixes behavior and what each screen has to show, not how it
looks.

## Intent

mauve keeps deleted messages the AyuGram way: it intercepts them and stores them on the
phone, so whatever happened while the phone was off is lost. Aether already archives the
same chats on a server. mauve becomes a window into that archive: deleted messages stand
in their chats, synced in the background, and the local interception goes away.

## Goals

- An Aether page in Mauve Services: connect with one button, see the state, the sync
  status, the account's numbers and the bot's settings.
- Deleted messages in private chats, in their places, from the server, cached forever.
- Removing deleted messages from mauve, restoring them, and exporting the list of what
  was removed.
- Edit history of any message, by the rules of the Aether plan.
- Devices: the limit of five, revoking keys, "Only mauve Sessions".
- The AyuGram interception, storage and screens removed; its rendering kept.
- An implementation that Native v2 (archive passphrase, mauve 1.1) can build on.

## Non-goals

- Changes to the Aether server. A gap in the contract goes to the open questions.
- Accounts with an archive passphrase. They read `no_account`, and the text says why.
- Files of deleted messages: v1 sends only the attachment type.
- Groups, channels, secret chats, Saved Messages. Aether sees only private chats of the
  Business connection.
- Vault, Actions, archive search, At a Glance.
- The card for the balance and referrals. Plain rows first.
- Syncing the list of removed messages through Orbit. It is stored so that this can be
  added later without converting anything.

## Anti-goals

- mauve contacts Aether or its bot before the person taps Connect.
- The person sees the pairing message, or a new chat with the bot because of it.
- Content of a message reaches the disk from anywhere but the server's answer.
- A message the person removed from mauve comes back by itself.
- Safety that depends on the client being honest or its code being secret.

## Decisions

### Owner's decisions

Earlier ones (2026-11-14 and 2026-11-15) are in the Aether Native space in Notion. New on
2026-12-23:

1. Nine sessions: seven stages, with the second and the sixth split in two.
2. What the person deleted is visible by default, like what the other side deleted. Any
   deleted message can be removed from mauve, on this phone only, and restored in the
   settings, by chat or all at once. This replaces "own deletions are hidden", decided
   earlier the same day.
3. The dialogs for deleting messages, clearing a chat and deleting a chat get a checkbox,
   off by default, that also removes the messages from mauve.
4. The list of removed messages can be exported: chats and message numbers, no texts. It is
   kept apart from the settings backup, in a form that can later sync through Orbit on its
   own.
5. A message deleted while its chat is open stays in place, marked as deleted. It is held
   in memory only.
6. What remains of AyuMoments moves into Privacy.
7. Testing happens in production, which the owner switches on by stage 2.
8. The owner made the design, the "Mauve · Aether" canvas. Every screen on it gets built,
   and its look and style are followed exactly, though not to the pixel. Its chat boards
   are placeholders: what they want to show counts, not how the chat around it looks.
9. The `no_account` text names both reasons.
10. Aether is a page like Orbit: a row in Mauve Services and a choice in Second tab. Orbit
    stays the default there. The choice between four and five tabs is a separate task.
11. Section cards follow the person's Divider Style and section radius. The canvas shows
    Segments with 20 dp.
12. Devices keeps its look. Only the filter, the label and the notes are added.
13. The color of the mark has the three swatches of the canvas and a fourth that opens the
    palette, so any color stays possible.
14. A cut edit history says "Higher plans show more" and names no plan: the server doesn't
    say which one does.

### Agent's calls

Accepted with the design:

1. **The Connect screen warns about old deletions.** Everything the archive has as deleted
   appears after connecting, including what the person deleted themselves long ago.
2. **Logging out or reinstalling loses the list of removed messages** unless it was
   exported. Clear cache and Disconnect keep it.
3. **Messages removed by an auto-delete timer show as deleted**, as they do today. They
   follow the same rule as any other.
4. **A held message lives until the chat is reopened.** Until then it keeps its photo or
   file; afterwards it is the server's copy with text and an attachment label, or it is
   gone if Aether doesn't have it.
5. **"Disable all" goes away with AyuMoments.** On Privacy it would read as switching off
   private chats too. Every remaining option has its own switch.
6. **The appearance of deleted messages moves to Aether**, to its Deleted messages screen:
   translucency, icon, mark, color, reply as a quote.
7. **No remote switch-off through Orbit.** Aether and Orbit stay separate; when Native is
   off on the server, mauve shows no connection.
8. **No WorkManager.** The feed catches up from its cursor whenever the process runs, and
   pushes wake it often enough.
9. **Moved options get no compatibility rows**, only redirects for links and search.

Added with Removed messages, also accepted:

10. **Export comes with import.** Without it the file would be useless until Orbit syncs
    the list.
11. **Hidden private chats don't appear in the list of removed messages** while their
    folder is closed, nor in its numbers. Restore all and export do include them: leaving
    them out silently would lose data. The file has only chat IDs, and nothing in it says
    that a chat is private.

Added with the canvas:

12. **The mark is always there, and the icon stands before it.** Today the icon replaces the
    word, so the icon alone goes away. The mark is in the accent color until the person picks
    another; a color picked before the update stays.
13. **"Deleted" in the header counts the messages on this phone.** The server has no such
    number.
14. **The last answer about the plan and the numbers is kept on the phone,** so the page
    opens at once and has something to show without a connection.
15. **"Terminate all other sessions" stays while the filter is on,** as on the canvas.

## Approaches

Where deleted messages live on the phone:

| Way | Trade-off |
|-----|-----------|
| **Own cache, merged into the open chat (picked)** | Reuses the AyuGram rendering and insertion. Can be cleared and downloaded again. Merging has to be careful at the edges of loaded history |
| Write them into Telegram's message database | Paging works by itself, but they leak into search, media and forwarding, and can't be told apart or cleared |
| No storage, ask on every opening | Least code, but a delay on each opening, nothing offline, and the feed becomes useless |

Order of work:

| Way | Trade-off |
|-----|-----------|
| **Connect, cut out AyuGram, then bring in the server (picked)** | Two sources never mix. Between stages 3 and 4 the branch shows no deleted messages |
| Server first, cut out later | Always something to see, but both sources write the same messages |

## Behavior

### Availability

- The address, the bot's name and the server's public keys are build values, set like the
  Orbit address. Without an address there is no Aether row and no request.
- The Mauve Services section shows when Orbit or Aether is available. Both rows say whether
  the current account is connected.
- The same page opens from the row, with a back button, and as the second tab, without one.
  A long press on the tab offers the other choices, as Orbit's does.
- One Telegram account is one Aether device with its own key, state, cursor and cache.
  Connecting one account doesn't touch the others.

### Connecting

1. Connect creates a key in Android Keystore, non-exportable, and registers it with the
   device name, the mauve version, the app language and a reference to this Telegram
   session.
2. mauve sends the bot `/start` with the code from the person's account, deletes that
   message for both sides, and removes the chat if there was none before.
3. It asks for the state every second for ten seconds, then every three seconds, until
   the state is settled or the code expires in two minutes.

- The bot named by the server must match the one in the build; otherwise nothing is sent.
- A blocked bot: the text asks to unblock it.
- An expired code or a restarted server (`unknown_device`) ends in an error with Try
  again, which starts over.
- Leaving the screen doesn't interrupt connecting. Killing the app does; the next start
  asks for the state once and falls back to not connected.
- Without a session reference (Telegram didn't return the session) connecting still works.
  Such a device can't be matched with a session later.

### States

First match. The last known state is stored; no connection never changes it.

| State | When | Text says | Actions |
|-------|------|-----------|---------|
| Not connected | No key | What Aether gives, what will appear in chats | Connect |
| Connecting | Pairing is on | Connecting | none |
| Update needed | The server retired API v1 | Update mauve | Get the update |
| No account | `no_account` | See below | Open the bot, Try again |
| No Business connection | `no_connection` | Aether isn't connected to Telegram Business | Open the bot |
| Blocked | `blocked` | The Aether account is blocked | Open the bot |
| Too many devices | `device_limit` | Five devices already, revoke one | Revoke, per device |
| Revoked | `revoked`, or the key is gone from Keystore | Access was revoked | Connect again |
| Connected | `active` | Sync status and everything else | see Aether page |

- `no_account`: "Aether account not found. Sign up in the bot and connect again. If your
  Aether archive has a passphrase, this version of mauve doesn't work with it yet."
- No connection is a notice over the last known state, with Try again.
- After a device is revoked at the limit, connecting continues by itself.
- Deleted messages already on the phone stay visible in every state.
- Links come from the server and open only if they lead to the Aether bot on `t.me`. They
  open in the current account.

### Aether page when connected

- Header: member since, plan with its end, balance, deleted messages on this phone, messages
  in the archive as used of total.
- Sync status; tapping it syncs, at most every ten seconds.
- Three limits and All limits, a screen with every limit grouped by how often it starts over.
- Top up balance, friends invited, Store and Invite friends. They open the bot.
- Aether settings, see below.
- Deleted messages, a screen with a preview and the appearance, Removed messages with their
  number, see below, and Clear cache, which asks first, removes the server's copies and keeps
  the list of removed messages.
- Disconnect this device: asks first, revokes the key, keeps the cache. The app stops using the key at
  once; without a connection the key is kept only to send the revocation later.
- The server accepts a revocation only while the state is Connected or Too many devices.
  From other states Disconnect just forgets the key here. It can be revoked in the bot, or
  it expires after 30 days of silence.

### Deleted messages in a chat

- Only in private chats with people and bots. Never in Saved Messages, secret chats and
  the Telegram service chat.
- When a portion of history loads, mauve shows what the cache has for that range, then
  asks the server for the parts it hasn't covered yet and adds the answer.
- The range always reaches the messages already on screen, the start of the chat when
  history ends there, and has no upper end when the newest message is loaded. Nothing
  falls between two portions.
- A range that was answered, even with nothing, isn't asked again: later deletions arrive
  through the feed.
- A chat emptied by the other person stays in the chat list and shows its latest 200
  deleted messages.
- Looks as today: mark or icon, translucency, no reactions, editing or forwarding. An
  attachment is a line in italics before the text ("Photo", "Voice message"). Albums fall
  apart into separate messages.
- Replying to a deleted message as a quote keeps working, from the cache.
- Private chats and the Aether cache: a hidden chat is synced like the others, and the
  Aether page names no chats.

### A message deleted in the open chat

- With Aether connected it stays, marked as deleted, whoever deleted it. It goes away as in
  Telegram without a connected Aether, or when the person ticked "Also remove from mauve".
- Actions that need the message on Telegram's side are off, as for any deleted one.
- Media with a self-destruct timer isn't held.

### Own deletions and removing

- By default nothing depends on who deleted a message: one deleted by the person stays in
  the chat, marked as deleted, and so does everything in a chat they cleared. A chat they
  deleted leaves the list, as in Telegram; opened again, it shows its deleted messages.
- Removing takes a deleted message out of sight on this phone. Aether keeps it, and so does
  the cache, so restoring works offline.
- Two ways to remove:
  - **The checkbox "Also remove from mauve"** in the dialogs for deleting messages,
    clearing a chat, clearing days and deleting a chat. Off every time the dialog opens. It
    replaces "Keep locally" and is there only in private chats with Aether connected.
  - **Delete on an already deleted message.** The dialog says that it goes away only here
    and can be restored in the settings. In a mixed selection, messages already deleted are
    removed and the others follow the checkbox.
- For a whole chat or days, removing covers a range of dates up to that moment, so messages
  that aren't loaded yet are covered too. Later deletions in that chat show as usual.

### Removed messages

A screen opened from Deleted messages.

- A list of chats with the number of removed messages known to this phone, and Restore for
  each. Restore all above it. Restored messages return to their places at once.
- Export makes a file and opens the share sheet. Import reads such a file and merges it: for
  the same message the later change wins. A file from another Telegram account is refused,
  because message numbers differ between accounts.
- Empty: a line that says what removing is.

Each record holds the chat, a message number or a range of dates, whether it is removed or
restored, and when that changed. Restoring changes a record and doesn't erase it, so copies
from two devices can be merged without bringing removed messages back. The file has the same
records plus a format version and the account's ID:

```json
{"schema_version": 1, "user_id": 1,
 "messages": [{"peer": 2, "id": 4521, "removed": true, "changed_at": 1798040000}],
 "ranges": [{"peer": 2, "from": 0, "to": 1798040000, "removed": true, "changed_at": 1798040000}]}
```

The list has its own storage: not in the settings, not in the settings backup and not in the
cache of the server's messages.

### Background sync

- Runs on app start and return, after connecting, when the network returns, every
  15 minutes while the process lives, on a tap, and after Telegram reports a deletion in
  a private chat: 3 seconds later and, if nothing came, 15 seconds after that.
- One pass per account at a time, up to 20 pages. Messages and the new cursor are saved
  together or not at all.
- Errors: wait as long as the server says; otherwise 30 seconds, 2 minutes, 10 minutes,
  1 hour.
- If the server rejects the cursor, the feed starts again without one.
- When a new feed starts later than the last successful sync, the gap is unknown. Messages
  stay, but every covered range counts as not asked.

| Status | When |
|--------|------|
| Loading recent deleted messages | The first pass after connecting |
| Syncing | A pass is running |
| Up to date, N minutes ago | The last pass succeeded |
| No connection, last synced at … | The network or the server failed |

### Edit history

- "Edit history" is in the menu of an edited message in a private chat while connected.
  For a deleted message the server says whether there is history.
- A popup over the chat: loading indicator, then versions from newest to oldest with the
  time of each edit, scrolling after 60% of the screen. Error: a line and Try again.
- If the server cut the history to the plan's depth, the last line says how many versions the
  plan shows and that higher plans show more.
- If Aether has no earlier versions of the message, the popup says so.
- Without the plan: the popup closes, a bulletin says from which plan it is available and
  opens the store.
- Kept in memory only: the depth depends on the plan.

### Aether settings

Language, what to do when the archive is full, auto-delete, deleting in the chat too, the
Actions prefix, how long a Vault secret stays.

- Choices come from the server. One the app doesn't know is shown as received.
- What the plan doesn't include has a lock and the plan's name; a tap shows the same
  bulletin as the edit history.
- A change shows after the server confirms it. The language changes the bot's too, and
  the row says so.

### Sessions

- "Only mauve Sessions" is a checkbox over the list in Devices, off on every opening. A mauve
  session is one with this app's API ID or one known to Aether. Those with a key, this device
  too, say "Aether connected".
- Two notes say that ending sessions also ends their access to Aether.
- Ending a session revokes its key; ending all others revokes all but this one.
- Logging out in mauve revokes this device, then deletes the key, the cache, the list of
  removed messages and the state.
- A revocation of another device that couldn't be sent waits for this device's next sync.
  Logging out without a connection leaves the key to expire after 30 days of silence.

### Privacy screen

Below Private Chats and Saved Messages: Ghost Mode, Ask before opening story, local last
seen, read date, regex filters, forward protected as copy. Keys don't change, so backups
and links still work. "Protect Privacy settings" then covers these too. The AyuMoments row
leaves Other; its links and search results lead to Privacy.

### What goes away with AyuGram

For the changelog, under Removed:

- saving deleted messages, edits and their files on the phone, and the exceptions;
- saving self-destructing media; view-once media is spent as in Telegram again;
- deleted messages in groups, channels and secret chats;
- the View deleted and Clear deleted items, the deleted messages and edit history
  screens;
- restoring bookmarks of deleted messages;
- export and import of the AyuGram database;
- everything saved before: the tables and the attachments folder are erased on update,
  without export.

Stay: Ghost Mode, last seen, read dates, regex filters and the chat emptied by the other
person, which now relies on the Aether cache.

## Safety

- Every request is signed by the device's key; every answer, errors included, is checked
  against the public keys in the build and the request's nonce. An answer that fails the
  check is treated as no connection and changes nothing.
- The clock is corrected from the signed `server_time`, once per request.
- No secret in the repository, the build or CI. Codes, signatures and answers never go to
  the logs.
- The state file isn't part of settings backups. If Android restores it on another phone,
  the key is missing there and the state is Revoked.
- Plugins get no Aether API, and the package is on the list of classes closed to them. A
  plugin with hooks can get around that and reach the person's own data within the same
  narrow API. The owner accepts this.

## Design

The look is the "Mauve · Aether" canvas of the owner. It means the look and the style, not the
pixel: the same parts in the same order, with the same proportions, shapes and colors. Texts
are in `strings_oe_aether.xml`, in both languages, icons are the drawables `aether_*` and
`tabs_aether_*`.

### Colors

The canvas has one light theme. The app takes every color from the person's theme, so dark
and custom themes need no design of their own.

| Canvas | Theme |
|---|---|
| `--bg` | `key_windowBackgroundGray` |
| `--card` | `key_windowBackgroundWhite` |
| `--text` | `key_windowBackgroundWhiteBlackText` |
| `--muted` | `key_windowBackgroundWhiteGrayText2` |
| `--accent` (bars, rings, radio, spinner) | `key_featuredStickers_addButton` |
| `--accent-ink`, section headers | `key_windowBackgroundWhiteBlueHeader` |
| `--accent-ink`, values on the right | `key_windowBackgroundWhiteValueText` |
| `--accent-ink`, main button and the badge on the logo | `key_featuredStickers_addButton` with `key_featuredStickers_buttonText` |
| `--accent-soft` | the card color with 12% of the accent, as `setSoftColors` in the buttons cell does |
| Empty part of the big bar | the card color with 22% of the accent |
| `--red`, `#c92a2a` | `key_text_RedRegular`; dialog buttons through `makeRed` |
| `--red-soft` | the card color with 10% of `key_text_RedRegular` |
| `--line` | `key_divider` |
| `--line` between the numbers of the header | the background with 25% of `key_windowBackgroundWhiteGrayText2`: the divider can be invisible |
| Logo `#101114` and `#f4f1ea` | the same in every theme |

Colors are bound with `ThemeBind`, so a theme change is seen without reopening.

### Where the app differs from the canvas

| Canvas | App | Why |
|---|---|---|
| Aether is the open tab | Orbit stays the default second tab | The owner's decision; the choice of tabs is a task of its own |
| Segments, 20 dp | The person's divider style and radius | The owner's decision |
| Mauve Services under Categories, without Privacy | Above, and with it | The screen changed after the board was drawn |
| Devices redrawn | Only new parts | The owner's decision |
| "1 minute, other times need Pro" | "Other times need Pro" | The server names the saved time, not the one in effect |
| Three swatches | Four | The owner's decision |
| "Older ones are in Max." | "Higher plans show more." | The server names no plan |
| Times with seconds | The app's time format | It is a setting |
| "messages are hidden", always plural | Plural forms | Grammar |
| Nothing removed: Import alone | Export too, while the list has any record | Restored messages stay in the list, and other phones need to know |

## Plans

Each is a separate plan for a separate session, tried on Waydroid before the next starts.
Every session gets the canvas and reads its plan and this spec. A plan with
screens stops if the canvas isn't attached.

1. **Foundation.** Build values, key, signature, HTTP, API types. No UI. Tests run on the
   server's vectors.
2. **Page and connecting.**
   - **2a. Page.** The row, the tab, the page and all its states. No server needed.
   - **2b. Connecting.** Pairing, the state machine, the device limit, Disconnect, logging
     out. Needs Native in production.
3. **Cutting out AyuGram.** Hooks, storage, media, screens, settings, the database
   migration, AyuMoments into Privacy.
4. **Deleted messages in chats.** Cache, ranges, merging into the chat, held messages, the
   store of removed messages and the checkbox, reply as a quote, the emptied chat.
5. **Background sync.** The feed, its schedule and gaps, the status, the Deleted messages
   screen with Clear cache.
6. **Account and history.**
   - **6a. Account.** The header with numbers, limits, balance, Aether settings, what a plan
     doesn't include.
   - **6b. History and removed.** The edit history popup, the Removed messages screen with
     export and import.
7. **Sessions and finish.** Session filter, revoking keys, the plugin gate, a release
   build with R8, the full list of manual checks, changelog.

Stages 1, 2a and 3 need no production. 3 doesn't depend on 2 and can go before 2b if
production takes longer; the rest go in order.

## Rules for every step

- Branch `feat/aether-native` from `mauve-1.0`, atomic commits, `MAUVE_VERSION_CODE` +1 in
  every commit that changes the APK, changelog under `[Unreleased]`.
- English and Russian strings together.
- Unit tests for what has no UI: signature, states, ranges, feed, message mapping, removed
  messages with merging and the file format, session reference.
- Plugin checks (`python3 -m pytest tests/ -q`) after every commit of stage 3.
- The Notion space is updated in the same session as the code.

## Left to the builder

- Classes and tables, notification ids, where exactly the hooks go.
- Wording of errors and confirmations, except `no_account`.
- Animations between states.
