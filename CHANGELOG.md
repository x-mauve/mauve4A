# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- **Media viewer:** the three-dot menu shows Show in Chat, Reply, Forward, Share
  and Delete. The other actions are in the Other side panel. Media Viewer Menu in
  preferences now picks what stays in the main list instead of removing actions.

## [1.0.0-preview.3] - 2026-12-30

### Added

- **Navigation:** swipe the avatar in the navigation bar up or down to switch
  accounts. Preferences → App Navigation → Account Switcher turns it on and picks
  the accounts. Needs Compact Mode and two accounts. The page follows the swipe as
  in Predictive Back, and the other account comes from the opposite side. The page
  can blur during the swipe, with a switch on the same page. The blur needs
  Android 12 and Enable Blur. The card with the account can be on the left, in
  the center or on the right.
- **Message menu:** the chat blurs behind the menu, and the message you picked
  stays sharp. The menu opens above the message instead of covering it, and a
  message too long for the screen scrolls. Preferences → Appearance → Blur turns
  it off; it needs Enable Blur.
- **Aether:** the chat stays blurred behind the edit history too, with the same
  switch as the message menu. The message slides back to its place when the
  history opens.
- **Chats:** messages blur smoothly under the header and the message field, as in
  profiles. Each side has its own switch in Preferences → Appearance → Blur.
  Needs Android 12.
- **Navigation:** pages blur smoothly under the floating navigation bar. The switch
  is on the same page.
- **Private chats:** Preferences → Privacy → Private Chats now lists your folders.
  Each has an ID that opens it, an optional name, and a phrase only if you want one.
  Turn off Show in list, and only the ID leads to the folder. Folders you already have
  stay out of the list and open by their phrase until you give them an ID.
- **Private chats:** a chat can be in several private folders. "Add chats" also shows
  chats that are already in your other private folders.

### Changed

- **Accounts:** switching to another account is faster.
- **Privacy:** Preferences → Privacy is split into groups with headers, and shows
  whether Ghost Mode is on and how many private folders are in the list.
- **Private chats:** the Private Chats page has a preview of how a folder opens,
  icons, and the number of chats in each folder without a phrase.
- **Message menu:** the menu opens at the side of its message: on the right for
  yours, on the left for others.
- **Appearance:** everything about blur is on its own page, Preferences →
  Appearance → Blur. Force Blur is now called Enable Blur; while it is off, the
  options that need it are grayed out.
- **Navigation:** Hide Titles is now called Compact Mode. With it on, the floating
  navigation bar is almost as tall as with titles, and the unread counter stays
  next to the icon.
- **Settings:** the version line at the bottom of Settings is gone. Logs and the
  debug menu moved to Preferences → Other → Debug.
- **Private chats:** to open a folder, type its ID in the chat search and tap Search on
  the keyboard. If the folder has a phrase, mauve asks for it next.

### Fixed

- **Private chats:** chats stay hidden if the file with your private folders gets
  damaged. mauve keeps a copy and restores the folders from it.
- **Private chats:** a folder no longer closes after 5 minutes while you are using a
  dialog or a menu that slides up from the bottom.

## [1.0.0-preview.2] - 2026-12-26

### Added

- **Privacy:** Preferences → Privacy can ask for the screen lock of your device
  (a fingerprint, a face, or the PIN) every time you open it. Off by default.
- **Aether:** deleted messages and edit history from your Aether account, right
  in your private chats. Connect with one tap in mauve Preferences → Mauve
  Services → Aether; mauve sends the bot a code and removes it from the chat.
  Deleted messages stay in their places, whoever deleted them, and arrive in the
  background, also for the time the phone was off. Files aren't loaded, only
  their type. To take a message off this device, tick "Also remove from mauve"
  while deleting, or delete it once more; Aether → Deleted messages → Removed
  messages brings it back, and the list can be moved to another phone as a file
  without texts. Hold an edited message and tap "Edit history" to see what it
  said before, as far back as your plan goes. The Aether page also shows your
  plan, balance, limits and the settings of the bot. Ending a session in Devices
  closes its access to Aether.
- **Navigation:** the second tab can show Aether.
- **Devices:** show only mauve sessions, and see which ones are connected to
  Aether.

### Changed

- **Mauve Services:** the row of Orbit in mauve Preferences says what Orbit is for
  and whether this account is connected.
- **Mauve Orbit:** a backup now shows the device name from the system settings
  instead of a model code like 2311DRK48G. The name is saved in the backup, and
  older copies keep the code until the next save.
- **Deleted messages:** the icon stands next to the word instead of replacing it,
  and the mark is in the accent color until you pick another one. A color you
  picked before stays. How they look is now set in Mauve Services → Aether →
  Deleted messages, with a preview. Their cache can be cleared there too.
- **AyuMoments:** gone from Preferences → Other. Ghost Mode, local last seen, read
  dates and regex filters are now in Preferences → Privacy, together with asking
  before opening a story and forwarding from protected chats. Your choices stay.
- **Forward from protected chats:** media that isn't on the phone yet is no longer
  downloaded by itself. mauve asks you to download it first.

### Removed

- **Saving messages on the phone:** mauve no longer keeps deleted messages and
  the earlier versions of edited ones by itself. Without Aether they disappear and
  change as in Telegram, also while you are watching or listening to them. In
  groups, channels and secret chats they always do. The option to keep your own
  deleted messages and the exceptions for single chats are gone too.
- **Everything saved before:** the update erases the messages mauve kept and the
  "Saved Attachments" folder in Downloads. It can't be undone, and there is no
  export. Files you saved yourself stay. If you changed the save folder before,
  delete "Saved Attachments" in the old one yourself.
- **AyuGram database:** exporting, importing and clearing it.
- **AyuMoments:** the button that turned all of its features off. Every option has
  its own switch.
- **Saved messages:** the "View Deleted" and "Clear Deleted" items of the chat
  menu, the list of deleted messages and the edit history screen.
- **Self-destructing media:** mauve no longer saves it, and opening a view-once
  photo, video or voice message uses it up, as in Telegram. "Save to Gallery",
  "Save to Downloads" and "Burn" are gone from its menu.
- **Bookmarks:** a bookmark no longer brings back the text of a deleted message.

### Fixed

- **Badges:** a badge next to a name in a chat now also shows for people without
  Telegram Premium, and its highlight fits the badge.
- **Badges:** the description of a badge tapped in a chat points at the badge
  instead of covering the message below, and goes away when you scroll.
- **Compact mode:** the admin label and the time no longer overlap the badge next
  to a name.
- **Blocked users:** "Block user" in Privacy and Security → Blocked Users opens
  the list of chats and contacts again instead of crashing the app.
- **Chat header:** with a centered title, a long "typing" line keeps its
  beginning and the dots next to it, and fades out only at the end.
- **Formatting:** with "Disable Markdown" on, quotes, bold and other formatting
  picked from the menu are no longer lost when the message is sent.
- **Wide channel posts:** the line above the comments button of an album reaches
  the edge of the post in channels that show author profiles.
- **Translation:** with automatic translation on, a channel post is no longer
  translated again when only its reactions or views change.

## [1.0.0-preview.1] - 2026-12-23

### Added

- **Mauve Orbit:** badges, the client mark and the cloud backup now use Mauve's
  own server. If it switches a broken feature off, the feature hides until it's
  fixed, without an app update.
- **Orbit page:** Mauve Orbit has its own page, the second tab at the bottom.
  To bring Contacts back, hold the tab or open Preferences → Appearance → App
  Navigation → Second tab. The page is always in Preferences → Mauve Services
  too. Without a connection it shows the last known state and lets you try again.
- **Orbit is opt-in:** nothing about your account goes to the mauve server until
  you tap Connect on the Orbit page. Each account connects separately and can
  disconnect at any time.
- **Your data:** the Orbit page → My data shows everything the mauve server keeps
  about an account and can delete it.
- **Marks and badges:** other people's marks and badges can be hidden separately.
- **Supported versions:** mauve asks to update when your version is outdated.
  When it's no longer supported, badges and the cloud backup turn off and a
  banner stays in the chat list. Messaging keeps working.
- **Music queue:** while music plays, a track's menu offers "Play next" and "Add to
  queue", also for tracks from other chats and for several selected ones. The
  player shows the queue, where you can reorder, remove or clear tracks.
- **Player settings:** a new screen in Preferences → General. It sets whether added
  tracks play before the rest of the playlist or after it.
- **Private chats:** type a secret phrase in the chat search to open a folder whose
  chats mauve shows nowhere else: not in lists, search, notifications or widgets.
  A switch can also leave them out of the Chats tab in Saved Messages. They stay
  visible on your other devices. Set it up in Preferences → Privacy.
- **Hide Saved Messages:** a switch in Preferences → Privacy removes the chat and
  its buttons and mutes its reminders. Saving and forwarding there still work. Hold
  the chat list title or the Settings tab to open it.

### Changed

- **Cloud backup:** settings are saved to the mauve server instead of Telegram's
  Mini App storage. Old cloud copies aren't moved: connect to Orbit and save
  your settings again. If auto-sync was on in 0.6, it goes on after you connect.
  With several accounts you can choose which one holds the backup, and a copy
  from another device is never replaced without asking.
  The Orbit page shows when and on which device the last copy was made. One
  device saves automatically at a time: when another one updates the copy,
  saving turns off here and mauve tells you.
- **Preferences:** the Cloud screen and the mark, badge and data rows of General
  moved to the Orbit page. Old links open the new screens.

### Removed

- **Cloud backup:** API keys, local names, bookmarks, per-chat filters and the
  weather location are no longer uploaded, because the cloud copy isn't encrypted
  yet. Exporting to a file still includes them.

### Fixed

- **Link previews:** previews of posts padded with spaces no longer stretch past
  the edge of the screen.
- **Profiles:** the photo counter over an expanded photo no longer hides behind
  the edit button.
- **Video player:** the seek bar uses the real length of a video when the sender
  declared a longer one.
- **Video player:** videos whose file header claims a shorter length no longer
  run past the end of the seek bar, and can be seeked to the very end.
- **Chats:** the timer on an autoplaying video counts down from its real length
  when the sender declared a longer one.

## [0.6.0] - 2026-12-19

### Added

- **Version names:** the version now reads like Mauve 0.6
  in About and the updater. Tap it to copy the raw version. Other → Appearance →
  Enable legacy version render brings back the old look.
- **Holiday greetings:** greeting sheets over the chat list for Christmas and
  New Year, and a welcome sheet for 0.6 that stays until mid-January.
- **New Year icon:** the New Year icon is now the default launcher icon.
- **About:** a snowfall easter egg on the version.
- **Glyph:** Fireworks and Snowfall animations on the Glyph Matrix of Phone (3)
  and Phone (4a) Pro. They're not tested on a real phone yet.

### Changed

- **mauve Preferences:** Links is now General, with a link to the mauve website
  instead of the source code. A new For Developers section links to the
  @mauveDev channel, Labs, the documentation and the source code.

## [0.5.0] - 2026-12-13

### Added

- **Message filters:** a list of chats where filters, shadow bans and hiding of
  blocked users don't apply.
- **Chat list:** an optional Saved Messages button next to search. It's off by
  default, turn it on in Appearance.
- **Pinned messages:** the message menu in the pinned messages list now has
  Show in chat. It works with Wide posts and compact mode too, which hide the
  button next to the message.

### Changed

- **Glyph:** everything new on the Glyph Matrix of Phone (3) and Phone (4a) Pro
  below is not tested on a real phone yet and may look off. The hint at the
  bottom of the Glyph screen says so too.
- **Glyph:** the Glyph Matrix now shows what happened instead of the mauve logo:
  a speech bubble for messages, a phone for calls and a microphone for voice
  and video recording.
- **Glyph:** the Glyph Matrix now plays the animation picked in the rule over
  the event icon instead of a fixed picture. Wave and Ping-pong run as rings
  from the center, Chase rotates around the matrix, Fill fills it clockwise like
  a clock, Sparkle twinkles single pixels, and the rest change the brightness
  of the whole icon. Brightness, speed and repeats in a rule, and advanced
  mode, work there too.
- **Glyph:** with the Unread count animation, the Glyph Matrix shows how many
  unread messages the chat has instead of the speech bubble: 1 to 99, and 99+
  past that. The number stays lit for about two and a half seconds instead of
  flashing.
- **Glyph:** with the Voice animation, the Glyph Matrix shows how loud you are
  while you record: bars that scroll like the waveform of a voice message,
  instead of the microphone.
- **Glyph:** with the Recording timer animation, a ring along the edge of the
  Glyph Matrix fills up over a minute, with a dim microphone in the middle.
- **Upstream:** synced with exteraless, now based on Telegram for Android 13.4.3.
  This brings captions for videos and stories, dictation languages, Gram staking
  and spam labels on chats. Some of these depend on your account.
- **Icons:** the Solar, Remix and interface icons are rebuilt from the official
  open-source sets. The design credits are gone from the settings with them.
- **Chats marked as spam** don't show name badges, the same way they don't show
  an emoji status.
- **Plugins:** direct access to the message database and session files now goes
  through plugin permissions.
- **Camera:** the camera tile in the attach menu shows the live camera again.
  Disable Instant Camera is now off by default, unless you turned it on
  yourself.
- **Settings:** the hint about the ID and data center is now right under Show ID
  and DC instead of below the whole Profile section.

### Fixed

- **Plugins:** if an update fails to load, the previous version and its
  permissions come back.
- **Proxy:** reading a QR code from an image works on more pictures.
- **Emoji:** the Segoe emoji pack now applies.
- **Settings:** the settings page no longer stops responding to touch when
  Hide Settings Sections is on.
- **Floating window:** the window no longer has a forced minimum size, so the app
  should work in floating window mode.
- **Channels and groups:** if you are still over the public link limit after
  removing a link in the limit window, the window now opens again on its own.
  Before, you had to edit the link first.
- **Channels and groups:** removing several selected links at once in the limit
  window now works. Before, none of them were removed.
- **Navigation bar:** the icon of the tab you leave with the back gesture no
  longer stays filled.
- **Wide posts:** selecting messages no longer pushes wide posts off the right
  edge of the screen. They stay in place without a checkbox, like posts that are
  wide on their own.
- **Camera:** opening the camera from the attach menu no longer shows an empty
  background until it starts. The blurred placeholder stays until the first
  frame.
- **Camera:** with Disable Instant Camera on, closing the full camera now turns
  the camera off and puts the placeholder back in the tile, instead of keeping
  a live preview there.
- **Camera:** with Disable Instant Camera on, going back from a photo you just
  took now resets the zoom and hides the status bar again.

## [0.4.0] - 2026-12-07

### Added

- **Folders:** an opt-in setting in Appearance shows your chat folders as tabs
  in the archive. Each tab lists only the archived chats that match the folder,
  and folders that exclude archived chats are hidden there.
- **Glyph:** pick an animation for each rule. Messages can use Pulse, Blink,
  Heartbeat, Fade, Wave, Chase, Ping-pong, Sparkle, Fill or Unread count; calls
  and voice recording can use Breathe, Solid, Wave, Chase, Ping-pong, Sparkle
  or Fill. Each animation list is one row that opens a picker, and the glyphs
  play the picked animation once.
- **Glyph:** a Voice animation for recording: the glyphs follow how loud you
  speak and keep a dim glow in silence.
- **Glyph:** a Recording timer animation: the glyphs fill up over the first
  minute of a recording and then stay lit. A switch in the recording rule makes
  it start over every minute instead.
- **Glyph:** an Unread count animation for messages: the glyphs flash once for
  every unread message from that chat, up to five times.
- **Glyph:** recording a video message now lights the glyphs too, like a voice
  message.
- **Glyph:** a brightness slider in each rule, so every chat can have its own.
  It has five levels from 15% to 100% and sits right after the glyph list.
  Releasing it briefly lights the glyphs at the new level, and the Glyph screen
  shows each rule's brightness next to its glyphs.
- **Glyph:** every rule has a speed for each of its animations: Slow, Normal
  or Fast.
- **Glyph:** an Advanced settings switch at the bottom of the Glyph screen. It
  turns the speed into a fine slider from 0.1× to 2.0×, lets brightness go
  anywhere from 1% to 100%, lets a message play its animation up to three
  times, and gives chat rules separate brightness for messages and calls. The
  Glyph screen then shows a rule's speed, repeats and both brightness levels
  when they differ from the defaults. With the switch off, rules keep their
  fine values but play the nearest standard step, once.
- **Glyph:** chat rules have two preview rows: Preview message and Preview
  call.

### Changed

- **Upstream:** synced with exteraless, now based on Telegram for Android 13.3.1.
  This brings plugin SDK parity with exteraGram 1.4.6.5, a harder plugin sandbox,
  plugin list sorting, forwarding to chats on another account, Android system
  speech recognition for voice transcription, QR scanning from the gallery,
  local custom emoji icons for folders, an outlined meme text style in the photo
  editor, a Disable Markdown option in the text selection menu, cleanup of
  incomplete downloads, and many memory leak and crash fixes.
- **Chats:** the Unlimited stickers and GIFs group is replaced by three limit
  sliders: recent stickers (5, 10, 20, 50, 100, ∞), favorite stickers
  (5, 10, 20, 50, 100, ∞), and saved GIFs (50, 100, 200, 400, ∞). Favorite
  stickers and GIFs default to the account's Telegram limit. Previous
  unlimited settings carry over as ∞. The Unlimited pinned dialogs switch moved
  from General to Chats, and its duplicate rows were removed from Experimental
  Features and NagramX chat settings.

### Fixed

- **Badges:** the mauve badge no longer sits far from the name or the premium
  star in search results, including the search when forwarding a message.
- **Badges:** names with a mauve badge no longer shift away from the avatar
  in search results in right-to-left languages.
- **Chat:** the keyboard no longer hides with an animation after you open a
  photo or video with the keyboard up and close it again.

## [0.3.0] - 2026-11-22

### Added

- **Glyph:** support for Nothing Phone (4b).
- **Glyph:** rules that pick which glyphs light up for new messages, incoming
  calls and voice recording, each with its own switch.
- **Glyph:** rules for single chats, which replace the event rules for
  messages and calls from that chat.
- **Glyph:** a preview in the rule editor that plays exactly the glyphs you
  picked.

### Changed

- **Glyph:** every message now flashes the glyphs right away. The 2.5 second
  pause between flashes is gone.
- **Glyph:** an incoming call takes the glyphs over from a voice recording
  and gives them back when it ends.
- **Glyph:** the settings moved from General to Experimental Features. The
  old per-event toggles are replaced by rules and reset to their defaults.
- **Glyph:** while Glyph Interface is off, the rest of its settings are
  dimmed.

### Fixed

- **Glyph:** the glyphs no longer flash for messages that show no notification,
  such as messages in the chat that is open or with notifications turned off.
- **Glyph:** the mauve logo on the Glyph Matrix of Phone (3) and Phone (4a) Pro
  is now larger and sharper, with two separate chevrons, the left one dimmer.

## [0.2.2] - 2026-11-13

### Fixed

- **Badges:** the mauve badge in the chat list now sits as close to the name as
  in the chat header and profile when the user has no Premium status.
- **Badges:** the Premium status and the mauve badge after it no longer sit
  above the middle of the name in the chat list.

## [0.2.1] - 2026-11-10

### Changed

- **Upstream:** synced with exteraless, now based on Telegram for Android 13.2.1.
  This brings word-synced lyrics from more sources, player covers from Apple Music,
  queue reordering by drag, category tabs in the channel feed, a startup folder
  option, bot privacy settings, units and currency rates in inline results,
  a wider plugin SDK with stricter permissions, and many crash fixes.

### Removed

- **Player:** the Last.fm now playing feature, removed upstream.
- **Profile:** the mute icon next to the name, dropped in the upstream profile redesign.

### Fixed

- **Badges:** the mauve badge no longer sits far from the premium star
  in the chat list, chat header, and profile.

## [0.2.0] - 2026-11-02

### Added

- **Updater:** the mauve settings header now shows a pill update button
  under the version when a newer release is found: download runs in the
  background, can be canceled or left and resumed, and the downloaded APK
  is remembered across restarts until a newer version is installed.

### Changed

- **Badges:** mauve badges now show next to names in the chat list, chats and
  user lists, even for Premium users, and never take the emoji status slot
  anymore. The client mark shows there too when there is no unique badge.
- **Badges:** the mauve User badge menu now lists "Aether Integration"
  (native integration with the Aether bot) instead of "Safe Plugins", and
  "Useful and Powerful Features" instead of "Deep Customization", with
  matching descriptions.

## [0.1.0] - 2026-10-27

### Changed

- **Notifications:** the status-bar notification icon now uses the mauve
  app-logo arrows instead of the old exteraless mark.

### Added

- **Profile badges:** tapping the custom badge next to a name now shows a
  bulletin with the badge description and a "Learn More" button that opens a
  sheet explaining the unique mauve badge.
- **Profile client mark:** the "This user uses mauve" line is now tappable and
  shows a bulletin with a "Learn More" button that opens a sheet about mauve.
- **Player API (experimental):** an internal API that can intercept music
  player controls: play, pause, next, previous, seek, shuffle/order and repeat.
  Groundwork for On-Device Playback Control. Turn it on in Experimental
  Features → Playback → Enable Player API.

### Fixed

- **Sticker Shape → Message:** read/delivery status ticks no longer shift left
  and stick to the time bubble on stickers (both in the chat and in the
  settings preview).
- **Appearance → Title Text:** the chat list preview now shows `mauve` when the
  "mauve" title option is selected instead of the leftover `exteraless`.

### Changed

- mauve now has its own version, independent of the upstream Telegram one,
  starting at `0.1.0-preview.1` (versionCode `10000`). The About screen and the
  update checker use it; plugins still check against the Telegram version.
- The default download folder for saved files is now `Downloads/mauve`
  (previously `Downloads/exteraless`). Existing users who did not override the
  setting are migrated to the new default on the next launch.
