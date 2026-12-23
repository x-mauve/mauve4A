# Mauve Orbit page

Status: approved by the owner on 2026-12-22.

Mockups: the "Mauve Orbit" design canvas, page "Orbit" (variant B and its nested
screens and states). Variants A and C are not used.

## Intent

Orbit already does its work in mauve, but its parts are scattered over General and
a Cloud icon in the settings header. Give it one place: a page people see every day,
where they connect, check that their settings are safe, decide how others see them
and delete their data.

## Goals

- An Orbit page, by default the second bottom tab in place of Contacts.
- A setting that brings Contacts back.
- A "Mauve Services" section above Categories in mauve Preferences, with a
  "Mauve Orbit" row that always opens the same page.
- A new Orbit icon, drawn from scratch.
- Orbit is used for an account only after its owner taps Connect.
- Nested screens: Cloud Backup, Mark and Badge, My Data.
- States: first launch, no connection, backup from another device, version below
  the minimum.

## Non-goals

- Backup encryption, updates through Orbit, crash reports, verified plugins and
  sticker sync. "Coming soon" only names them.
- Changes to the Orbit server code. Only its contract gets a note, see Device name.
- An Orbit item in the side drawer or the chat list menu.

## Anti-goals

- Nothing about an account reaches Orbit before Connect, including the client mark.
- A copy of settings made on another device is never replaced without a choice.
- A server switch or an outage never moves or removes the tab.

## Decisions

### Owner's decisions (2026-12-22)

1. Login happens only on Connect. This replaces the automatic login. The mark is
   still on by default, but from the moment of connecting (narrows Q24).
2. Connect covers the current account only. Others connect separately.
3. The device name is stored inside the backup data.
4. The mark, badge and data deletion rows move from General to Orbit, and the Cloud
   screen and its header icons go away.
5. The settings section is called "Mauve Services".
6. The Orbit tab shows "!" until it is opened for the first time.
7. The page menu has Refresh, Show Contacts in this tab, mauve Preferences and
   Disconnect.
8. Build order: the tab first, then the content.
9. Auto-save is offered while connecting and is opt-out: the switch is already on,
   and the person can turn it off before anything is sent.
10. One device saves by itself at a time. When another device updates the copy,
    auto-save here turns off and says so once. "Which settings to keep?" is asked only
    after the person starts something: connecting with auto-save on, turning auto-save
    on, or Save now.

### Agent's calls, accepted with the design

1. **The auto-save offer is a sheet opened by Connect**, before the login, so the
   choice is made while nothing has left the device yet. It appears for the first
   connected account on the device; connecting another one changes nothing about the
   backup and skips the sheet.
2. **Feed still wins the second place** when its tab is on, as it does over Contacts
   today. Orbit then opens from Preferences.
3. **Whoever hid the Contacts tab** gets no Orbit tab on update.
4. **One mark switch for all connected accounts**, as today. With more than one
   connected account the row says so.
5. **No badge, no Badge row.** The mark row opens Mark and Badge, so the screen stays
   reachable; its switch still works in place.
6. **"Show marks" is a new setting**, on by default. Today one switch covers both
   marks and badges.
7. **The tab icon has an outline and a filled version** that switch on selection,
   without a Lottie animation.
8. **The conflict card has "Not now".** It turns auto-save off and leaves the copy
   alone; without it Save now, tapped by mistake, could only end in replacing one of
   the two copies.
9. **The notice doesn't say that the other device saves automatically.** It may have
   saved by hand, and this device can't tell.

## Approaches

| Way | Trade-off |
|-----|-----------|
| **Tab first, then content (picked)** | Every step can be tried on a device. The tab looks half empty until step 3 |
| Tab last | The branch always looks finished, but tab problems show up at the end |
| Logic first, then all screens | Easy to test, little to look at for two steps |

The half-empty tab is acceptable: 1.0 waits for Aether Native and Mauve Keyring anyway.

Screens are built on the rounded sections the settings already use, so theme, accent
and section radius work by themselves. A pixel copy of the mockups would need all of
that rebuilt. Colors, title alignment and time format follow the app, not the mockup.

## Behavior

### Tab

- App Navigation gets "Second tab": Orbit (default), Contacts, Hidden. It replaces
  "Hide Contacts Tab" and keeps that preference key for Hidden, so old backups and
  links still work. Orbit or Contacts is a new key.
- Long press on Orbit: Show Contacts in this tab, Hide tab. The Contacts menu gets
  Show Orbit in this tab.
- While Contacts is not a tab, the chat list menu shows Contacts, as it does today
  when the tab is hidden.
- A build without an Orbit address keeps Contacts and shows no Mauve Services section.
- The change applies at once, without a restart.
- Opening the page from Preferences also clears the "!".

### Connecting

- Connected is a fact stored per account, separate from the token. An expired token
  renews silently; only Disconnect, data deletion and logging out of Telegram end it.
- Every request on behalf of an account needs it to be connected. Looking up other
  people's marks and badges carries no token and works without connecting.
- Connect opens a sheet with "Save automatically" already on and a Connect button.
  Closing the sheet any other way connects nothing.
- The button loads the config if there is none, logs in, and sends the mark if its
  switch is on. With auto-save left on it then looks at the cloud. No copy: save.
  A copy from another device: ask. With auto-save off nothing is uploaded until
  Save now.
- If login fails, the screen stays, the button comes back and a bulletin says why.
- Whoever turns auto-save on takes over: the device writes the copy under its own name
  right away, also after restoring it, so the device that saved before notices and stops.
- Auto-sync that was on in 0.6 continues after Connect, unless it is turned off in
  the sheet. The changelog must say so instead of "it happens by itself".
- Disconnect asks first, then hides the mark, revokes the token and turns auto-save off
  if this was the backup account. The backup stays in Orbit. Without a connection it
  fails and the account stays connected: the server would show the mark for up to
  30 more days.

### Main screen

The page shows the account that is open in the app. One of these states, first match:

| State | When | Title | Actions |
|-------|------|-------|---------|
| Outdated | Below the minimum version | Update mauve | Get the update |
| First launch | Account not connected | Connect to Orbit | Connect as {name} |
| No connection | No config, or the check failed | Can't reach Orbit | Try again |
| Backup off | Module or feature switched off | Cloud backup is off for now | none |
| Checking | Waiting for the first answer | Checking your backup… | none |
| Newer format | Copy made by a newer mauve | This backup needs a newer mauve | Get the update |
| Conflict | Copy from another device, and the person wants to save here | Which settings to keep? | Use this, twice; Not now |
| Saved elsewhere | Copy from another device | Settings saved | Save now, Restore |
| Empty | No copy | No backup yet | Save now |
| Saved | Own copy | Settings saved | Save now, Restore |

- Outdated, First launch, No connection, Conflict and Saved follow the mockups. The
  others reuse the same card.
- Saved elsewhere looks like Saved, with the other device's name. Its auto-save switch
  is off and says that turning it on saves from this device.
- While saving or restoring, the buttons are disabled and the title says what happens.
- If the backup is kept in another account, the card's subtitle names that account.
- Restore and "Use this" for the copy in Orbit ask first, then restart the app.
- The conflict card shows the device and time of both copies. The local time is the
  last settings change; if it is unknown, only the device is shown.
- With no connection the mark shows its last known value instead of a switch, the
  badge shows the last known one, and My data is disabled.
- On First launch the Badges row opens Mark and Badge with only the Others section,
  since those switches work without connecting.
- A switched-off mark or badge module hides its rows.

### Nested screens

- **Cloud Backup:** account (a choice among connected accounts), device, mauve version,
  size and limit, what stays on this device, Delete backup.
- **Mark and Badge:** a preview with the real seal and badge, the own mark switch, the
  badge, Show marks, Show badges.
- **My Data:** backup, mark, badge and sign-in expiry of the current account, then
  Delete all my data. After deletion the account is not connected, and the page returns
  to First launch.

### Device name

Stored in the backup data next to `settings`:

```json
{"schema_version": 1, "device": {"name": "Pixel 8"}, "settings": {}}
```

- The name is the one set in the system settings; many brands put the marketing name
  there. Without it, the brand and the model. The owner changed this on 2026-12-23:
  the model alone is often a code such as `SM-X710`.
- The device remembers the name along with the revision it last saved or restored, so
  only a copy from elsewhere is downloaded in full to learn its name.
- A copy without a name shows only its date.
- `docs/api-v1.md` in the Orbit repository describes the field. No server change.

### Moved settings

- Links and settings search for the old Cloud screen, the mark, the badges and data
  deletion open the new screens.
- Preference keys don't change, so backups stay compatible.

## Plans

Each is a separate plan, tried on Waydroid before the next one starts.

1. **Tab and entry points.** Icon (3-4 drafts, the owner picks), Second tab setting,
   long-press menus, Mauve Services, an Orbit page with a title and the menu without
   Disconnect.
2. **Connecting.** Connected accounts, First launch state, Disconnect, "!" on the tab,
   changelog fix.
3. **Main screen.** State selection, backup card, auto-save, mark and badge rows,
   Coming soon, device name with the contract note.
4. **Nested screens.** Cloud Backup, Mark and Badge, My Data, Show marks, removal of
   the old rows and the Cloud screen, redirects.
5. **States and polish.** No connection, conflict, outdated and switched-off modules;
   dark theme, tablet, compact, Material 3 and iOS-style bottom bars, long names,
   Russian texts.

## Rules for every step

- Branch `claude/orbit-page` from `mauve-1.0`, atomic commits, `MAUVE_VERSION_CODE` +1
  in every commit that changes the APK, changelog under `[Unreleased]`.
- English and Russian strings together.
- Unit tests for what has no UI: state selection, connected accounts, second tab
  choice, the device name in a backup, old backups without it.

## Left to the builder

- View classes, animations between states, exact paddings.
- Wording of errors and confirmations, in the tone of the mockups.
