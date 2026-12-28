# Privacy and Private Chats Pages Design Plan

**Goal:** Preferences → Privacy and Privacy → Private Chats look as rich as General and Appearance: group headers, values, icons and one preview. No setting changes its behavior.

**Tech Stack:** Java 21, Android (minSdk 24), Telegram cells, `BaseNekoSettingsActivity`.

## Global Constraints

- Branch `1.0/privacy-pages-design`, already checked out. Commit there. Don't push, don't merge.
- One commit per task, short imperative American English message. Each bumps `MAUVE_VERSION_CODE` in `gradle.properties` by exactly one (10386 before this plan). `MAUVE_VERSION_NAME` stays.
- Comments: short American English, only where the *why* isn't obvious.
- Don't touch Telegram's or Nagram's own files (`org/telegram`, `tw/nekomimi`), nor the shared base class.
- Keep every existing row key (`privateChats`, `hideSavedMessages`, `ayuGhost`, `protectPrivacy`, config keys): links and the search use them. New header keys end in `Header`: the search skips those.
- Nothing on the Private Chats page may tell that folders outside the list exist. Use only `listedFolders()`; no totals over all folders.
- Strings go into `strings_oe_privacy.xml` in all six folders: `values`, `values-ru-rRU`, `values-ar`, `values-es`, `values-pl-rPL`, `values-zh-rCN`. English and Russian are fixed below; translate the rest in the tone of their neighbors.
- Build: `NATIVE_TARGET=x86_64 low ./gradlew :TMessagesProj:assembleDebug`, in the background if it is long. Never two builds at once. Look at `free -m` first: with under 4 GB available, stop only a Gradle daemon you started yourself, by its process id.
- Don't install the APK or touch Waydroid: the reviewer does.

## Task 1: Group the Privacy page

File: `TMessagesProj/src/main/java/app/exteraless/settings/OpenExteraPrivacyActivity.java`.

Rows, in order. A blank line is a gap between cards; every group starts with a `TYPE_HEADER` row bound through `tw.nekomimi.nekogram.ui.cells.HeaderCell.setText`, as in `OpenExteraGeneralActivity`.

```
[hiddenChatsHeader]  OEPrivacyHiddenHeader
Private Chats                          value: number of listed folders, none when 0
Hide Saved Messages                    switch
(Open Saved Messages)                  only while hidden, as now
info: OEHideSavedMessagesInfo

[stealthHeader]      OEPrivacyStealthHeader
Ghost Mode                             value: PasswordOn / PasswordOff by NekoConfig.isGhostModeActive()
Ask before opening a story             switch, as now

[datesHeader]        OEPrivacyDatesHeader
Save Last Seen Date                    switch, now with subtitle OESaveLastSeenInfo
Save Read Date                         switch, as now

[messagesHeader]     OEPrivacyMessagesHeader
Message Filters                        as now
Forward from protected chats           as now

[protectionHeader]   OEPrivacyProtectionHeader
Protect Privacy settings...            switch
info: OEProtectPrivacyInfo
```

- Private Chats and Hide Saved Messages now share a card, so Private Chats has a divider.
- The folder count is `PrivateChats.getInstance(currentAccount).listedFolders().size()`. It is a plain number.
- `TextSettingsCell` is recycled: use `setText` when there is no value and `setTextAndValue` when there is.
- `getItemViewType` returns `TYPE_HEADER` for the five headers. `BaseNekoSettingsActivity.onResume` rebinds all rows, so both values refresh on return from their pages.
- `toggleSavedMessages` inserts and removes the row after `hideSavedMessagesRow`; it must still work.
- The search builds rows without a view (`buildRowsForSearch`): `updateRows` must not need a context.

| Key | English | Russian |
|---|---|---|
| `OEPrivacyHiddenHeader` | Hidden Chats | Скрытые чаты |
| `OEPrivacyStealthHeader` | Stealth | Незаметность |
| `OEPrivacyDatesHeader` | Dates | Даты |
| `OEPrivacyMessagesHeader` | Messages | Сообщения |
| `OEPrivacyProtectionHeader` | Protection | Защита |
| `OESaveLastSeenInfo` | Shown instead of \"last seen recently\" if mauve has seen the exact time in the past 7 days. | Видна вместо «был(а) недавно», если за последние 7 дней mauve узнал точное время. |

`CHANGELOG.md`, `[Unreleased]` → Changed: `- **Privacy:** Preferences → Privacy is split into groups with headers, and shows whether Ghost Mode is on and how many private folders are in the list.` (wrap like its neighbors)

- [x] Rows, headers and values
- [x] Strings in six languages
- [x] Changelog, version code, build, commit `Group the Privacy settings under headers`

## Task 2: Preview and icons on the Private Chats page

Files: `TMessagesProj/src/main/java/app/exteraless/settings/OpenExteraPrivateChatsActivity.java`, new `TMessagesProj/src/main/java/app/exteraless/privatechats/PrivateChatsPreviewCell.java`.

Rows, in order:

```
[preview]            TYPE_PREVIEW = 100
New folder           icon msg_addfolder
Open by ID           icon msg_search
info: OEPrivateChatsInfo

[foldersHeader]      OEPrivateChatsListHeader, only with listed folders
folder 1..n          icon and value, only with listed folders
shadow               only with listed folders
```

Action and folder rows are `TYPE_TEXT` (`TextCell`) with `setTextAndIcon` / `setTextAndValueAndIcon`, then `setImageLeft(21)` and `setOffsetFromImage(71)`: those setters reset both (see the end of the bind in `OpenExteraSettingsActivity`).

- Folder without a phrase: icon `msg_folders`, value `LocaleController.formatPluralString("Chats", folder.peers.size())`.
- Folder with a phrase (`hasPhrase()`): icon `msg_secret` and no value, because the number of chats is behind the phrase too.
- Folders no longer start at row 0. Keep `foldersStartRow` and use it in click, title, divider and view type.
- `updateRows` runs again after a folder is added, renamed or removed: rows that are absent must be -1.

`PrivateChatsPreviewCell` is a still picture of how a folder opens: its ID in the search, and the folder found below. Follow `AvatarCornersPreviewCell`: a `FrameLayout` with `key_windowBackgroundWhite` background, an inner view with `PreviewBackgroundDrawable` and margins of 21dp on all sides, mock shapes in `PreviewColors.getMockColor`, `needDivider` line at the bottom. The inner view is 124dp high and draws:

- A search pill: 12dp from the left, top and right edges, 36dp high, fully round, filled with `getMockColor(false)`. In it, `msg_search` 20dp at 12dp from the pill's start, tinted `key_windowBackgroundWhiteGrayText2`, then the text `OEPrivateChatsId` ("ID") 15dp in `key_windowBackgroundWhiteBlackText`, then a 2dp × 18dp cursor in `key_windowBackgroundWhiteBlueHeader`.
- A folder row under it: a 44dp avatar at 16dp from the start and 12dp from the bottom, with corners from `AppearanceConfig.getAvatarCorners(dp(44))`, filled with `key_windowBackgroundWhiteBlueHeader` at 15% alpha, and `msg_secret` 24dp in its center in the same color at full alpha. To the right of it, two 8dp mock lines like in `AvatarCornersPreviewCell`: the first in `getMockColor(true)`, the second longer in `getMockColor(false)`.

Read colors while drawing, so a theme change applies. Allocate nothing in `onDraw`: load and `mutate()` the drawables once. Mirror everything when `LocaleController.isRTL`. The cell is not clickable (custom types already aren't) and is hidden from accessibility: the info text says the same.

| Key | English | Russian |
|---|---|---|
| `OEPrivateChatsListHeader` | Folders | Папки |

`CHANGELOG.md`, Changed: `- **Private chats:** the Private Chats page has a preview of how a folder opens, icons, and the number of chats in each folder without a phrase.`

- [x] Preview cell
- [x] Rows, icons and values
- [x] Strings in six languages
- [x] Changelog, version code, build, commit `Add a preview and icons to the Private Chats page`

## Report back

What was done, commit hashes, the last lines of the final build, and every place where the code differs from this plan and why.
