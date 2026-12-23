# Private chats

## Intent

Keep some chats out of sight of anyone who picks up the unlocked phone. Typing a
secret phrase into the chat search opens a private folder; its chats show up
nowhere else. The model is Hidden Chats in the Telegram for macOS beta.

## Goals

- Several private folders per account. Each has its own phrase and its own chats.
- Nothing outside a folder shows that it, or the feature, is in use.
- Settings live in mauve Preferences → Privacy → Private Chats. Privacy is a new
  screen, listed right after Appearance. No existing setting moves there yet.

## Opening and closing

- The folder opens as soon as the whole phrase is typed into the main chat search.
  The search field is cleared. A wrong phrase is an ordinary search.
- Phrases have at least 8 characters, in any script. Case and outer spaces don't
  matter, because keyboards capitalize the first letter.
- With at least one folder set up, text of 8 or more characters is checked before
  it reaches the search, so the full phrase is never sent to Telegram. Earlier
  prefixes can be.
- The folder closes when the user leaves it, when the screen turns off, and after
  5 minutes without touches, in the app or away from it. Closing also closes the
  chats opened from it and stops their playback.
- While a folder is open, screenshots and the preview in recent apps are blocked.

## Inside a folder

- An ordinary chat list with an "Add chats" button and a "Remove from folder"
  action in the selection menu. Chats are added only from here.
- The picker shows only chats visible outside, so it can't expose another folder.
- Saved Messages, Telegram service notifications (login codes) and the archive
  row can't be hidden.
- Hiding a user also hides secret chats with them. A group upgraded to a
  supergroup stays hidden.

## What gets hidden

A hidden chat is left out of the following, whether its folder is open or closed:

- the main list, the archive, chat folders and all their unread counters;
- the app icon badge and all notifications, including those already shown;
- search: chats, messages, media, recent, frequent, and public results;
- forwarding, the share sheet, chat and contact pickers, system share targets;
- contacts, the call log, stories, home screen widgets and launcher shortcuts;
- mauve's own lists: Feed, bookmarks, deleted chats.

Incoming calls from a hidden chat are ignored without being declined while its
folder is closed: the phone stays silent and the caller hears it ring. The missed
call shows in the chat. While the folder is open, calls ring as usual.

## Settings screen

The screen looks the same whether or not any folder exists. It has one action,
"Open or create a folder", which asks for a phrase:

- the phrase of an existing folder opens its settings: open the folder, change the
  phrase, delete the folder (its chats return to the usual lists);
- any other phrase offers to create a folder and asks to repeat it.

The text below explains what the feature doesn't protect from, and that a
forgotten phrase can't be recovered.

## Storage

- Per account, on the device only, in a preferences file of its own: a salted hash
  of each phrase and the ids of its chats. Never the phrase.
- The file is left out of the cloud backup and of the export to a file.
- Logging out of the account deletes it. That is the only way out of a forgotten
  phrase; the chats themselves stay on the server.

## Known limits

- The chats are visible on other devices, to anyone who can read the app's files,
  and possibly to plugins allowed to read chats.
- A direct link, a username or a shared group's member list still opens the chat.

## Non-goals

- Encrypting messages, syncing folders between devices, a fake phrase that wipes
  data, moving other settings into Privacy.

## Approaches

1. **Chosen:** one registry of hidden ids, applied where `MessagesController` builds
   its chat lists. Most screens read those lists, so they need no change. Search,
   notifications, counters, calls, contacts, stories and widgets have their own
   sources and each ask the registry. The folder reuses the chat list screen, the
   way the archive does.
2. Filter in every screen: rejected. Over 30 files read the chat lists, and each
   one missed, now or after an upstream sync, exposes a chat.
3. Drop hidden chats from memory and the database until unlocked: rejected. Updates
   and sync rely on them, and a mistake would lose drafts or history.
4. Use a Telegram folder or the archive: rejected. Both sync to other devices and
   still show the chats there.

## Constraints

- The registry is read from the UI, storage and notification threads, so readers
  get an immutable snapshot.
- It has to be ready before the first push is handled in a cold process.
- Folder and archive counters are computed in the database, so hidden chats must
  be excluded there, not only in the lists.
- A hidden chat may be older than the loaded part of the chat list. The folder
  loads its chats by id.
- The registry, phrase matching and closing rules are plain Java, tested on the
  JVM. The rest is checked on a device.
- Atomic commits, each one that affects the APK bumps `MAUVE_VERSION_CODE`.

## Left to the builder

Class names, the hash parameters, icons, exact strings, and the commit order.
