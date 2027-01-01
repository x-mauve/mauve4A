# Mauve Keyring: visual spec

Status: approved by the owner on 2026-12-28.

Behavior: `2026-12-28-mauve-keyring-design.md`. This file says how the current part of
the "Mauve Keyring" canvas becomes Android screens.

## How to use it

- Open the board of your screen before writing UI, and compare the result with it side by
  side. **If you can't open the canvas, stop and ask for it.**
- The canvas decides how a screen is built up and what it feels like. This file decides
  colors, sizes that differ from the canvas, and texts. Where the two disagree, this file
  wins.
- Only the pages "v1 · Фразы" and "v1 · Мастер-пароль" are built. Nothing from the pages
  marked "Позже" goes in, not even as a hidden row.
- Under the dimmed background of `ShowPhrase`, `ReplacePhrase`, `Menu`, `MasterAsk`,
  `MasterForgot` and `MasterChange` the page still has older texts. Look at `Main` and
  `AboutMaster` instead.

| Board | Screen |
|-------|--------|
| `Main`, `Paused`, `CurrentEmpty`, `Rejected`, `Empty`, `NoLock` | The page and its states |
| `History`, `About`, `AboutMaster`, `Protect`, `MasterCreate` | Pushed screens |
| `AskFirst`, `SaveOffer`, `AddPhrase`, `ReplacePhrase`, `AccountSheet`, `MasterChange` | Bottom sheets |
| `ShowPhrase`, `MasterAsk`, `MasterStates`, `MasterForgot`, `Dialogs` | Dialogs |
| `ChatButton` | The pill in the chat with the bot |
| `Menu` | The menu of the page |

## Principles

- It is a page of the app, not a copy of the canvas. Sections, rows, switches, sheets,
  dialogs, menus and bulletins are the ones the app already has, so theme, accent, section
  radius, divider style, switch style and icon pack work by themselves.
- Never a color from the canvas in code. The only fixed colors are in the logo.
- One accent. Red only for "rejected", removing, wrong input and the warning about the
  master password.
- Sizes below are in dp, also for text.

## Colors

| On the canvas | In the app |
|---------------|------------|
| `--bg` | `key_windowBackgroundGray` |
| `--card` | `key_windowBackgroundWhite`; in sheets and dialogs `key_dialogBackground` |
| `--text` | `key_windowBackgroundWhiteBlackText`; in dialogs `key_dialogTextBlack` |
| `--muted` | `key_windowBackgroundWhiteGrayText2`; in dialogs `key_dialogTextGray3` |
| `--accent`, `--accent-ink` | `key_featuredStickers_addButton` |
| Text on the accent | `key_featuredStickers_buttonText` |
| `--accent-soft` | The card blended with 12% of the accent, as `ServiceButtonsCell.setSoftColors` does |
| `--ring` | `key_windowBackgroundGray` blended with 30% of the accent |
| Second key | The card blended with 55% of the accent |
| Dashed key | The card blended with 45% of the accent |
| `--red` | `key_text_RedRegular` |
| `--red-soft` | The card blended with 10% of `key_text_RedRegular` |
| Section titles | What `UItem.asHeader` gives |

Every blend is computed when the theme changes (`Theme.Colorable`), not once.

## Shared pieces

| On the canvas | In the app |
|---------------|------------|
| Page with a round menu button | `ServiceListActivity`, menu as in `OrbitActivity` |
| Row with an icon, text and arrow or value | `ServiceRowCell.Factory.asLink`, `asValue` |
| Row with a switch | `ServiceRowCell.Factory.asSwitch` |
| Account row | `ServiceRowCell` with `withAvatar`; Add is `asButton` |
| Red row | `ServiceRowCell.Factory.asDanger` |
| Two buttons | `ServiceButtonsCell`; it stacks them when a label doesn't fit |
| Main button of a pushed screen | `ServiceButtonsCell.createMainButton`, 48 high, 24 from the sides |
| "Coming soon" | `OrbitChipsCell`, moved to `services.ui` as `ServiceChipsCell` |
| Small gray text | 14, line height 19 |
| Dialog | `AlertDialog`, red button through `key_text_RedBold` |
| Sheet | `BottomSheet` with `fixNavigationBar()` |

New views: the hero with the keys, the three-part mode picker, the confirmation slider, the
secret field, the phrase box with the countdown, the pill.

## Hero

The top card, at least 280 high, clipped to the section radius on top, as `OrbitHeroView`.

- Avatar 36 at 20, 20. Name 14 medium and "Current account" 14 muted, 10 from the avatar.
  They end 8 before the ring.
- Title 28 medium and subtitle 15 muted, 4 apart, at the bottom with 20 around. A long text
  makes the card higher and never goes over the keys: the text starts below 206.
- The keys are drawn on a 388 × 280 field that keeps its size and sticks to the top right
  corner. In RTL it is mirrored, the letters and avatars on the keys are not.

Geometry, with the ring's center at (290, 40):

| Piece | Where |
|-------|-------|
| Ring | Radius 64, stroke 8, color `--ring` |
| Key 1, the current account | Hung at (253.3, 92.4), turned 24°, full size |
| Key 2, the next account with a phrase | (298.9, 103.4), turned -4°, 0.8 |
| Key 3, an account without a phrase | (337.6, 82.8), turned -20°, 0.8, dashed |
| Ring over the keys | Three arcs from the canvas, so each key hangs on the ring |

The outline of a key is the path in `Main`, the dashed one the path in `CurrentEmpty`,
stroke 2.5, dashes 5 and 5, for key 1 dashes 6 and 6. On key 1 lies the avatar, 32 wide,
turned with the key; on key 2 a circle of 24 with the avatar.

Which keys hang: key 1 always. Key 2 if another account has a phrase. Key 3 if some account
other than the current one has none. More accounts add no keys.

| State | Title and subtitle | Key 1 | Below the hero |
|-------|--------------------|-------|----------------|
| `Main` | Phrase saved | Accent, avatar | Mode picker, Show phrase, Replace |
| `Paused` | Paused | Gray, avatar | The same; the picker is at 60% and off |
| `CurrentEmpty` | No phrase yet | Dashed | Add phrase, filled |
| `Rejected` | Phrase rejected | Red, avatar | Red note, Show phrase, New phrase (filled) |
| `Empty` | No phrases yet | Dashed, alone | Add phrase, then three rows about Keyring |
| `NoLock` | No phrase yet | Dashed, alone | Add phrase, off |

Gray keys use `key_windowBackgroundWhiteGrayText2`, the second one at 60%. The color of the icons
is black in some light themes.

A change of state fades the texts for 220 ms, as in Orbit, and the colors of the keys go
along. A key that appears swings from 12° more than its angle to its angle in 420 ms with
`EASE_OUT_QUINT`. Nothing swings when the page opens or when the system turns animations
off.

## The page

From top to bottom, 24 between groups:

1. The card "no screen lock", when needed: accent-soft, radius of the sections, icon 24,
   title 16 medium, text 14, a filled button of 48.
2. Hero, mode picker, buttons: one section.
3. "Other accounts". Missing when there is only one account.
4. "Confirmation". Missing when there are no phrases.
5. "Pause Keyring" and "Entry history". In `Empty` both are missing, in `NoLock` only the
   history stays.
6. "Coming soon": three chips.
7. "About Keyring".

**Mode picker.** Title 16, text 13 muted, 2 apart, padding 14 and 18. Three parts of 44 in
one line, widths 1.25 : 1 : 0.8, gap 2, text 15 medium. Outer corners 22, inner 6. The
chosen part is filled with the accent and has all corners 22; corners and colors change in
200 ms. The text above changes with a fade. If a label doesn't fit, the text goes down to
13, then the parts become equal. Each part is a radio button for a screen reader.

**Confirmation slider.** Title 16 on the left, the value 16 in the accent on the right. Under
it a track of 16 with six stops and a handle of 4 × 36 with a gap of 4 on each side. Below,
"Every time" and "Until restart", 13 muted. It moves by stops with a light tick and can be
dragged or tapped. Don't draw a new slider: `SlideChooseView` and `SeekBarView` already
follow the slider style from Appearance (`NaConfig.sliderStyle`), and the canvas shows the
MD3 one. In another style the six stops stay. The next row holds the plugin icon and the
warning, 13 muted. For a screen reader it is a seek bar that says the value.

**Menu.** Entry history, About Keyring, a gap, Remove phrase and Clear Keyring in red.
Remove phrase only if the current account has a phrase; Clear Keyring if anything is saved.

**Tab.** Icon `tabs_keyring_24`, chosen `tabs_keyring_active_24`, label "Keyring". The active
one is the key from the tab of `Main` with the two arrows cut out. The other one is the same
outline with a stroke of 1.7 and the arrows as lines.

## Pushed screens

- **History.** Days as section titles: Today, Yesterday, then the date. A row has the
  avatar 40, the name 16, what happened 13, the time with seconds 16 muted. "Rejected by
  Aether" is red. Then the note, centered, and the red row Clear history. Empty: the note
  only, in the middle of the screen.
- **About.** The logo of 96 from the board, name 24 medium, text 15 muted up to 340 wide.
  "Protection" has three rows, "Good to know" three. With a master password the third row
  changes and a section with "Change master password" and "Use the screen lock instead"
  follows, as in `AboutMaster`.
- **Protect.** A circle of 96 in accent-soft with an icon of 44, title 24, text 15. Two
  radio rows, the button, the note. The button says "Open Android settings" or "Continue".
  Screen lock is chosen first.
- **Master password.** The same head. Two fields in one section, the accent note, the red
  note, the button. The red note is never left out. The button is off until both fields
  have 8 characters; different ones show "The passwords don't match" under the second field.

## Sheets

Handle, title 24 medium, padding 24 at the sides, two buttons at the bottom, the main one on
the right. The keyboard pushes the sheet up; on a low screen its content scrolls and the
buttons stay in sight.

- **Enter the phrase?** Text 16, the account card (background `key_windowBackgroundGray`,
  radius 20, avatar 40), a check box, Not now and Enter.
- **Save the phrase?** The same. For a replacement the title is "Replace the saved phrase?"
  and the card says "Another phrase is saved".
- **Add phrase** and **Replace phrase.** The account, the secret field, the hint under it.
  Add has the mode picker with Ask first chosen, and a centered note at the bottom. Replace
  has the accent note above the field.
- **Another account.** The account, the mode picker, three rows on
  `key_windowBackgroundGray`: Show phrase, Replace phrase, Remove phrase in red.
- **Change password.** Three secret fields.

**Secret field.** Label 13 medium in the accent, text 17, a line of 2 in the accent, an eye
button of 44 at the end. Hidden by default. Wrong input turns the label, the line and the
hint red and shakes the field. No suggestions, no learning by the keyboard, no autofill, no
copying while hidden.

## Dialogs

- **Archive phrase.** The account under the title. The phrase 20 medium, centered, on
  accent-soft with radius 16 and padding 18; a long one wraps and scrolls after six lines.
  A bar of 6 runs down for 30 seconds, "Closes in 23 seconds" under it changes every second
  without being read out loud. Copy and Close.
- **Master password.** What it is for under the title, the field, "Forgot password?" in the
  accent, Cancel and Open. While the password is checked, Open shows a spinner. During a
  delay the field gives way to the red note, and only Cancel is left.
- The rest are ordinary questions with a red button.

The system prompt of the screen lock has the same line for a title as the master password
dialog has under its title.

## The pill in the chat

- Centered above the message field, 10 from it, 44 high, radius `ExteraConfig.getPillRadius(22)`,
  key icon 22 and text 16 medium in the accent. The background is the glass of the message
  field, so it follows the chat's theme and blur settings; without glass it is the card
  color with a soft shadow.
- It comes and goes in 200 ms: fades and moves by 8. It stays above the keyboard and above
  the reply panel, and the scroll-down button goes no lower than its top edge.
- During sending it shows a spinner and can't be tapped.
- It is hidden while messages are selected, during search in the chat and while a voice
  message is recorded.

## Icons

Existing: `aether_history_24`, `aether_info_24`, `aether_lock_24`, `aether_phone_24`,
`aether_sync_24`, `orbit_plugin_24`. New, from the boards, 24 with a stroke of 1.7:

| Name | Board and place |
|------|-----------------|
| `tabs_keyring_24`, `tabs_keyring_active_24` | The tab |
| `keyring_logo` | `About`, the only one with fixed colors |
| `keyring_show_24`, `keyring_edit_24`, `keyring_add_24` | Buttons of the hero |
| `keyring_pause_24` | Pause Keyring |
| `keyring_recovery_24` | The chip Recovery code |
| `keyring_shield_24`, `keyring_bot_24`, `keyring_password_24` | About, Protect |
| `keyring_attention_24` | The notes with an exclamation mark |
| `keyring_remove_24` | Remove and clear |

## Every screen

- Light, dark and a theme with a loud accent; Russian and English; RTL; the largest font;
  a width of 320; a screen in landscape.
- Touch targets of at least 44. Texts may wrap and are never cut, except names.
- Texts have a contrast of at least 4.5 : 1 in the standard themes.

## Texts

Files: `strings_oe_keyring.xml` in `values` and `values-ru-rRU`. The app writes its name in
lower case inside sentences, so the texts do too, unlike the canvas. Common words come from
the app: `Cancel`, `Save`, `Close`, `Copy`, `Remove`, `Clear`, `Discard`, `Open`,
`TextCopied`. `OEOrbitComingSoon` becomes shared.

### Page

| Key | English | Russian |
|-----|---------|---------|
| `OEKeyring` | Keyring | Keyring |
| `OEKeyringName` | Mauve Keyring | Mauve Keyring |
| `OEKeyringServiceInfo` | Enters the phrases of your Aether archives | Вводит фразы архивов Aether |
| `OEKeyringNotSetUp` | Not set up | Не настроен |
| `OEKeyringPhrases_one` … `_other` | %1$d phrase, %1$d phrases | %1$d фраза, фразы, фразы, фраз, фразы |
| `OEKeyringShowInTab` | Show Keyring in this tab | Показывать здесь Keyring |
| `OEKeyringCurrentAccount` | Current account | Текущий аккаунт |
| `OEKeyringSaved` | Phrase saved | Фраза сохранена |
| `OEKeyringSavedInfo` | For the archive of this Aether account | От архива этого аккаунта в Aether |
| `OEKeyringNoPhrase` | No phrase yet | Фразы пока нет |
| `OEKeyringNoPhraseInfo` | You type it yourself for this account | Для этого аккаунта вы вводите её сами |
| `OEKeyringEmpty` | No phrases yet | Фраз пока нет |
| `OEKeyringEmptyInfo` | Save one and stop typing it by hand | Сохраните фразу, чтобы не вводить её вручную |
| `OEKeyringPaused` | Paused | На паузе |
| `OEKeyringPausedInfo` | Type phrases yourself until you resume | Пока пауза включена, вводите фразы сами |
| `OEKeyringRejected` | Phrase rejected | Фраза не подошла |
| `OEKeyringRejectedInfo` | Aether did not accept it: %1$s | Aether не принял её: %1$s |
| `OEKeyringRejectedNote` | mauve stopped entering it: wrong entries can lock your archive. If you changed the phrase in the bot, save the new one here. | mauve больше не вводит её: после нескольких ошибок архив закроется. Если вы сменили фразу в боте, сохраните здесь новую. |
| `OEKeyringProtectFirst` | Protect Keyring to save one | Чтобы сохранить фразу, защитите Keyring |
| `OEKeyringShow` | Show phrase | Показать |
| `OEKeyringReplace` | Replace | Заменить |
| `OEKeyringNew` | New phrase | Новая фраза |
| `OEKeyringAdd` | Add phrase | Добавить фразу |
| `OEKeyringAddShort` | Add | Добавить |
| `OEKeyringOthers` | Other accounts | Другие аккаунты |
| `OEKeyringPause` | Pause Keyring | Пауза |
| `OEKeyringPauseInfo` | For all accounts, phrases stay saved | Для всех аккаунтов, фразы останутся |
| `OEKeyringHistory` | Entry history | Журнал ввода |
| `OEKeyringLast` | Last entry: %1$s | Последний ввод: %1$s |
| `OEKeyringNoEntries` | No entries yet | Записей пока нет |
| `OEKeyringRecovery` | Recovery code | Код восстановления |
| `OEKeyringSecrets` | Your secrets | Свои секреты |
| `OEKeyringSync` | Sync through Orbit | Синхронизация через Orbit |
| `OEKeyringAbout` | About Keyring | О Keyring |
| `OEKeyringAboutInfo` | How your phrases are protected | Как защищены ваши фразы |
| `OEKeyringRemove` | Remove phrase | Удалить фразу |
| `OEKeyringClear` | Clear Keyring | Очистить Keyring |

### Modes and confirmation

| Key | English | Russian |
|-----|---------|---------|
| `OEKeyringMode` | When Aether asks for the phrase | Когда Aether спрашивает фразу |
| `OEKeyringAuto` | Automatic | Автоматически |
| `OEKeyringAsk` | Ask first | Спросить |
| `OEKeyringOff` | Off | Выкл. |
| `OEKeyringAutoInfo` | You only confirm, then mauve enters it | Вы только подтверждаете, а mauve вводит |
| `OEKeyringAskInfo` | mauve asks you before entering it | mauve спросит вас перед вводом |
| `OEKeyringOffInfo` | Only when you tap the button in the chat | Только по кнопке в чате с ботом |
| `OEKeyringModePaused` | Works again when you resume Keyring | Заработает, когда вы снимете паузу |
| `OEKeyringConfirmation` | Confirmation | Подтверждение |
| `OEKeyringConfirm` | Ask to confirm | Спрашивать |
| `OEKeyringEveryTime` | Every time | Каждый раз |
| `OEKeyringMinute` | Once a minute | Раз в минуту |
| `OEKeyring5Minutes` | Every 5 minutes | Раз в 5 минут |
| `OEKeyring15Minutes` | Every 15 minutes | Раз в 15 минут |
| `OEKeyringHour` | Once an hour | Раз в час |
| `OEKeyringRestart` | Until restart | До перезапуска |
| `OEKeyringPlugins` | Any plugin, even one without permissions, could read a phrase while Keyring is open. The longer it stays open, the more time a plugin has. | Любой плагин, даже без разрешений, может прочитать фразу, пока Keyring открыт. Чем дольше он открыт, тем больше у плагина времени. |

### Phrase

| Key | English | Russian |
|-----|---------|---------|
| `OEKeyringField` | Archive phrase | Фраза архива |
| `OEKeyringFieldHint` | Type it exactly as in the Aether bot: capital letters and spaces inside matter. | Введите её точно как в боте Aether: заглавные буквы и пробелы внутри важны. |
| `OEKeyringTooLong` | The phrase is too long | Фраза слишком длинная |
| `OEKeyringEye` | Show what you type | Показать ввод |
| `OEKeyringAddNote` | mauve will find out if it fits the next time Aether asks. | Подходит ли она, mauve узнает, когда Aether спросит в следующий раз. |
| `OEKeyringReplaceTitle` | Replace phrase | Заменить фразу |
| `OEKeyringReplaceNote` | This changes only the saved copy. The phrase of the archive itself changes in the Aether bot. | Изменится только сохранённая копия. Фраза самого архива меняется в боте Aether. |
| `OEKeyringCloses_one` … `_other` | Closes in %1$d second, seconds | Закроется через %1$d секунду, секунды, секунды, секунд, секунды |
| `OEKeyringRemoveText` | mauve forgets the phrase of %1$s, and you type it yourself again. The archive in Aether doesn't change. | mauve забудет фразу аккаунта %1$s, и вы снова будете вводить её сами. Архив в Aether не изменится. |
| `OEKeyringClearText` | All saved phrases, their settings and the entry history leave this phone. Your archives in Aether stay as they are. | Все сохранённые фразы, их настройки и журнал исчезнут с этого телефона. Архивы в Aether не изменятся. |
| `OEKeyringDiscard` | Discard phrase | Не сохранять? |
| `OEKeyringDiscardText` | You haven't saved the phrase you typed. | Вы ввели фразу, но не сохранили её. |
| `OEKeyringKeep` | Keep editing | Продолжить ввод |

### Chat

| Key | English | Russian |
|-----|---------|---------|
| `OEKeyringEnterTitle` | Enter the phrase? | Ввести фразу? |
| `OEKeyringEnterText` | Aether asks for the phrase of this account's archive. | Aether спрашивает фразу от архива этого аккаунта. |
| `OEKeyringInKeyring` | Phrase saved in Keyring | Фраза есть в Keyring |
| `OEKeyringDontAsk` | Don't ask again, enter automatically | Больше не спрашивать, вводить сразу |
| `OEKeyringNotNow` | Not now | Не сейчас |
| `OEKeyringEnter` | Enter | Ввести |
| `OEKeyringPill` | Enter from Keyring | Ввести из Keyring |
| `OEKeyringSaveTitle` | Save the phrase? | Сохранить фразу? |
| `OEKeyringSaveText` | Aether accepted it. Next time Keyring can enter it for you. | Aether принял её. В следующий раз её может ввести Keyring. |
| `OEKeyringReplaceOffer` | Replace the saved phrase? | Заменить сохранённую фразу? |
| `OEKeyringAnother` | Another phrase is saved | Сохранена другая фраза |
| `OEKeyringDontOffer` | Don't offer for this account | Не предлагать для этого аккаунта |
| `OEKeyringNotAccepted` | Aether did not accept the saved phrase | Aether не принял сохранённую фразу |
| `OEKeyringNotSent` | The phrase wasn't sent. Try again. | Фраза не отправилась. Попробуйте ещё раз. |

### Protection

| Key | English | Russian |
|-----|---------|---------|
| `OEKeyringToEnter` | To enter the phrase of %1$s | Чтобы ввести фразу аккаунта %1$s |
| `OEKeyringToShow` | To show the phrase of %1$s | Чтобы показать фразу аккаунта %1$s |
| `OEKeyringToSave` | To save the phrase of %1$s | Чтобы сохранить фразу аккаунта %1$s |
| `OEKeyringToRemove` | To remove the phrase of %1$s | Чтобы удалить фразу аккаунта %1$s |
| `OEKeyringToClear` | To clear Keyring | Чтобы очистить Keyring |
| `OEKeyringToChange` | To change the protection | Чтобы изменить защиту |
| `OEKeyringNoLock` | This phone has no screen lock now | На телефоне больше нет блокировки экрана |
| `OEKeyringNoLockText` | Android deleted the key to your phrases together with the lock. The phrases still work in Aether: protect Keyring and save them again. | Вместе с блокировкой Android удалил ключ от ваших фраз. В Aether они по-прежнему работают: защитите Keyring и сохраните их заново. |
| `OEKeyringNeverLock` | This phone has no screen lock | На телефоне нет блокировки экрана |
| `OEKeyringNeverLockText` | Protect Keyring to save phrases: with a screen lock or with a master password. | Чтобы сохранять фразы, защитите Keyring блокировкой экрана или мастер-паролем. |
| `OEKeyringLost` | Save your phrases again | Сохраните фразы заново |
| `OEKeyringLostText` | The screen lock was off for a while, and Android deleted the key to your phrases. They still work in Aether. | Блокировку экрана отключали, и Android удалил ключ от ваших фраз. В Aether они по-прежнему работают. |
| `OEKeyringProtect` | Protect Keyring | Защитить Keyring |
| `OEKeyringProtectTitle` | Choose what opens your phrases | Чем открывать ваши фразы |
| `OEKeyringProtectText` | mauve will ask for it to enter, see, replace or remove a phrase | mauve спросит это, чтобы ввести, показать, заменить или удалить фразу |
| `OEKeyringScreenLock` | Screen lock | Блокировка экрана |
| `OEKeyringScreenLockInfo` | PIN, pattern or password for the whole phone. Works with fingerprint too. | PIN-код, графический ключ или пароль для всего телефона. Отпечаток тоже подойдёт. |
| `OEKeyringMaster` | Master password | Мастер-пароль |
| `OEKeyringMasterInfo` | Only for Keyring. Good if you don't want to lock the phone. | Только для Keyring. Подойдёт, если вы не хотите блокировать телефон. |
| `OEKeyringAndroidSettings` | Open Android settings | Открыть настройки Android |
| `OEKeyringContinue` | Continue | Продолжить |
| `OEKeyringProtectNote` | If you set a screen lock later, you can switch to it on the About page. | Если позже включите блокировку экрана, перейти на неё можно в разделе «О Keyring». |
| `OEKeyringCreate` | Create a master password | Придумайте мастер-пароль |
| `OEKeyringCreateText` | You will type it to enter, see, replace or remove a phrase | Он понадобится, чтобы ввести, показать, заменить или удалить фразу |
| `OEKeyringRepeat` | Repeat it | Повторите его |
| `OEKeyringMinLength` | At least 8 characters | Не меньше 8 символов |
| `OEKeyringMismatch` | The passwords don't match | Пароли не совпадают |
| `OEKeyringNoRecovery` | mauve can't recover this password. If you forget it, you will have to clear Keyring and save your phrases again. | mauve не сможет восстановить этот пароль. Если забудете его, придётся очистить Keyring и сохранить фразы заново. |
| `OEKeyringMasterWarning` | Weaker than a screen lock: any plugin, even one without permissions, could read this password and open all your phrases. | Слабее блокировки экрана: любой плагин, даже без разрешений, может прочитать этот пароль и открыть все ваши фразы. |
| `OEKeyringSavePassword` | Save password | Сохранить пароль |
| `OEKeyringPassword` | Password | Пароль |
| `OEKeyringWrong` | Wrong password | Неверный пароль |
| `OEKeyringWait` | Too many wrong passwords. Try again in %1$s. | Слишком много неверных паролей. Попробуйте через %1$s. |
| `OEKeyringForgot` | Forgot password? | Забыли пароль? |
| `OEKeyringForgotTitle` | Forgot password | Забытый пароль |
| `OEKeyringForgotText` | mauve can't recover it. You can clear Keyring and save your phrases again: they still work in Aether. | mauve не может его восстановить. Очистите Keyring и сохраните фразы заново: в Aether они по-прежнему работают. |
| `OEKeyringChange` | Change master password | Сменить мастер-пароль |
| `OEKeyringChangeTitle` | Change password | Смена пароля |
| `OEKeyringCurrentPassword` | Current password | Текущий пароль |
| `OEKeyringNewPassword` | New password | Новый пароль |
| `OEKeyringRepeatNew` | Repeat new password | Повторите новый пароль |
| `OEKeyringUseLock` | Use the screen lock instead | Перейти на блокировку экрана |
| `OEKeyringUseLockInfo` | Set one up in Android settings first | Сначала включите её в настройках Android |

"Use the screen lock instead" has no second line when the phone already has a screen lock.

### About and history

| Key | English | Russian |
|-----|---------|---------|
| `OEKeyringAboutText` | Keeps the phrases of your Aether archives and enters them for you | Хранит фразы архивов Aether и вводит их за вас |
| `OEKeyringProtection` | Protection | Защита |
| `OEKeyringOnlyHere` | Only on this phone | Только на этом телефоне |
| `OEKeyringOnlyHereInfo` | Phrases are not sent to Mauve or Orbit | Фразы не отправляются в Mauve и Orbit |
| `OEKeyringEncrypted` | Encrypted | Зашифрованы |
| `OEKeyringEncryptedInfo` | With a key from Android Keystore | Ключом из Android Keystore |
| `OEKeyringByLock` | Opens with your screen lock | Открывается блокировкой экрана |
| `OEKeyringByMaster` | Opens with a master password | Открывается мастер-паролем |
| `OEKeyringByInfo` | To enter, see, replace or remove a phrase | Чтобы ввести, показать, заменить или удалить фразу |
| `OEKeyringGoodToKnow` | Good to know | Полезно знать |
| `OEKeyringOpenPage` | This page has no lock | Эта страница не заперта |
| `OEKeyringOpenPageInfo` | Anyone holding the phone sees which accounts have a phrase, but not the phrase itself. | Любой, у кого в руках телефон, увидит, для каких аккаунтов есть фраза, но не саму фразу. |
| `OEKeyringAnyPlugin` | Any plugin could read a phrase | Любой плагин может прочитать фразу |
| `OEKeyringAnyPluginInfo` | Even one without permissions, while Keyring is open. Install only plugins you trust. | Даже без разрешений, пока Keyring открыт. Ставьте только плагины, которым доверяете. |
| `OEKeyringAnyPluginMaster` | Any plugin could open Keyring | Любой плагин может открыть Keyring |
| `OEKeyringAnyPluginMasterInfo` | Even one without permissions could read your master password. Install only plugins you trust. | Даже плагин без разрешений может прочитать мастер-пароль. Ставьте только те, которым доверяете. |
| `OEKeyringInBot` | The phrase itself changes in the bot | Сама фраза меняется в боте |
| `OEKeyringInBotInfo` | Here you only replace the saved copy | Здесь вы меняете только сохранённую копию |
| `OEKeyringPitch` | Enters it for you | Вводит фразу за вас |
| `OEKeyringPitchInfo` | When the Aether bot asks for the archive phrase | Когда бот Aether спрашивает фразу архива |
| `OEKeyringStays` | Stays on this phone | Остаётся на телефоне |
| `OEKeyringStaysInfo` | Encrypted with a key from Android Keystore | Зашифрована ключом из Android Keystore |
| `OEKeyringEntryAuto` | Entered automatically | Введена автоматически |
| `OEKeyringEntryAsked` | Entered after you confirmed | Введена после вашего согласия |
| `OEKeyringEntryPill` | Entered by the button in the chat | Введена по кнопке в чате |
| `OEKeyringEntryDeclined` | You chose not to enter it | Вы решили не вводить |
| `OEKeyringEntryRejected` | Rejected by Aether | Aether не принял фразу |
| `OEKeyringEntrySilent` | Aether didn't answer | Aether не ответил |
| `OEKeyringHistoryNote` | History stays on this phone and never contains the phrases themselves. | Журнал хранится только на этом телефоне, самих фраз в нём нет. |
| `OEKeyringClearHistory` | Clear history | Очистить журнал |
| `OEKeyringClearHistoryText` | The list of entries goes away. Saved phrases stay. | Записи исчезнут, сохранённые фразы останутся. |

Every plural has all five forms (`_one`, `_two`, `_few`, `_many`, `_other`) in both files, or
the Russian ones are dropped by the build.
