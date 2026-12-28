# Private chats: IDs, names and a folder list

Changes the design in `2026-12-23-private-chats-design.md`. Where they differ, this
document wins; everything it doesn't mention stays as it was.

## Intent

Today one secret phrase does two jobs: it finds a private folder and it locks it. The
owner wants to split them. A folder gets an ID that opens it, and a name and a phrase
only if the user wants them. Folders become easy to tell apart and to manage, and a
folder can still be kept out of sight.

## Goals

- **ID**, required: typed into the chat search, it opens the folder.
- **Name**, optional.
- **Phrase**, optional: asked for after the ID.
- **A list of folders** in Preferences → Privacy → Private Chats. Each folder can be
  taken off the list, and then only its ID leads to it.
- **A chat can be in several private folders.**
- The data can later sync through Mauve Orbit, apart from the settings backup.

## Non-goals

- The sync itself, folder icons and colors, limits on wrong phrases, recovery of a
  forgotten ID or phrase.

## ID, name, phrase

| | ID | Name | Phrase |
| --- | --- | --- | --- |
| Required | yes | no | no |
| Length, in characters | 3 to 32 | up to 32 | 4 or more |
| Stored as | plain text | plain text | salted hash |
| Unique in the account | yes | no | no |

- Outer spaces are dropped. IDs and phrases are compared without case, as phrases are
  now. An ID is shown the way it was typed. Any script and any characters are fine.
- An ID that another folder uses is refused, and so is the phrase of a folder that has
  no ID yet: both open folders from the same places.
- The name is the title of the folder and of its settings. Without one the title stays
  "Private folder", and the list shows the ID.
- The phrase had 8 characters because it was matched against ordinary searches. Now it
  is typed only into its own dialog, so 4 are enough.
- The phrase is no longer checked on every keystroke, so new hashes use 200,000
  iterations instead of 10,000. Existing hashes keep theirs until the phrase changes.

## Opening from the search

- The folder opens when its ID is in the main chat search and the user presses Search
  on the keyboard, or Enter. Typing alone never opens it, so `work` doesn't get in the
  way of `workshop`.
- With a phrase, a dialog asks for it. A wrong one shows an error and the dialog stays.
- Text that equals an ID isn't passed to the search, so the ID never reaches Telegram.
  The previous results stay on the screen. The beginning of an ID can still be sent, as
  the beginning of a phrase can now.
- Without a matching ID, Search does what it did before.
- The ID leaves the search field when the phrase dialog closes without opening the
  folder, and when the chat list goes to the background, with the screen off or not.
  Other text stays.

## Private Chats screen

```
← Private Chats
  Work                     ›
  family                   ›     no name, so its ID
------------------------------
  New folder
  Open by ID
------------------------------
  (explanation)
```

- The list has only folders with "Show in list" on, in the order they were created.
  Without any, the whole section is absent. Nothing on the screen says that there are
  folders outside the list.
- A folder in the list opens its settings, after its phrase if it has one.
- **New folder** asks for an ID, creates the folder and opens its settings. A new folder
  is in the list and has no name and no phrase.
- **Open by ID** asks for an ID, then the phrase if there is one, and opens the
  settings. It also accepts the phrase of a folder that has no ID yet. An unknown ID is
  an error in the dialog.
- The explanation says how to open a folder, what the feature doesn't protect from, and
  that a forgotten ID or phrase can't be recovered.

## Folder settings

```
← Work
  Open folder
  ID                    work
  Name                  Work
  Phrase                  On
  Show in list          [on]
  Delete folder
------------------------------
  Hide in Saved Messages [on]
```

- **ID** and **Name** open a dialog with the current value. An empty name removes it;
  an ID can be changed but not removed.
- **Phrase:** when off, a tap sets one and asks to repeat it. When on, a tap offers to
  change or remove it.
- **Show in list:** the text below says that a folder outside the list opens only by
  its ID.
- **Delete folder:** its chats return to the usual lists, except those that are also in
  another private folder. The text always says so, whether or not there are any, because
  a different text would give the other folder away.

## Folders made before this change

They came out in 1.0.0-preview.1. Their phrases exist only as hashes, so they can't be
turned into IDs.

- Such a folder keeps opening the old way: as soon as its whole phrase is typed into the
  search. It is not in the list until the user turns that on, since it was created with
  the promise that nothing shows it.
- Its settings show "Not set" for the ID. Setting one switches the folder to the new
  way: the ID opens it, then it asks for the phrase. The dialog says so, and warns that
  the phrase typed in the search would now go to Telegram as an ordinary search.
- Its phrase can't be changed or removed before it has an ID. The phrase is what opens
  it, so it would need rules of its own; asking for an ID first is simpler.

## Chats in several folders

- "Add chats" also shows chats from the other private folders. Chats already in this
  folder are left out. Hidden chats that aren't loaded yet are found by its search.
- A chat is hidden while at least one private folder has it. Removing it from one folder
  doesn't bring it back to the usual lists if another still has it.
- Hiding, calls and everything else follow the same rules as now. A call rings when any
  folder with that chat is open.
- A group that becomes a supergroup is replaced in every folder that has it.

## Data

One JSON document per account, as now. New fields are optional, and `schema_version`
stays 1.

```json
{
  "id": "5b0e…",
  "handle": "work",
  "name": "Work",
  "listed": true,
  "kdf": {"name": "pbkdf2-sha256", "iterations": 200000, "salt": "…"},
  "check": "…",
  "peers": [123, -456]
}
```

- `id` is the random internal id and never changes. The user's ID is `handle`.
- `handle` is missing in folders made before this change, `name` when there is none,
  `kdf` and `check` when there is no phrase. A missing `listed` means the folder is not
  in the list.
- A folder with a `kdf` or `check` that this version can't read counts as locked: it
  stays hidden and doesn't open. It never counts as a folder without a phrase.
- 1.0.0-preview.1 can't open a folder without a phrase, but still hides its chats.
- All of it stays in the private chats' own file, outside the settings backup.
- A copy lies in a second file. When the first is damaged or gone, the folders come back
  from the copy, and the damaged text is kept aside. Logging out deletes everything.

## Ready for sync

Nothing is uploaded yet. Decided now, because the format depends on it:

- **A module of its own.** Private folders are stored and versioned in Orbit apart from
  the settings backup. Restoring one doesn't touch the other.
- **One Orbit phrase encrypts it all.** The whole document is encrypted on the device
  with a key from the Orbit phrase, the one planned for the backup in 1.1. Without that
  phrase private folders don't sync. This replaces the earlier idea of a key from each
  folder's phrase: a folder may not have one, and an ID is too easy to guess.
- **A new device** learns what to hide once the Orbit phrase is entered there. No folder
  has to be opened first.
- **The folder's phrase is only a lock** on the device. It syncs as the hash.
- **Merging** compares both sides with the last synced copy, folder by folder and field
  by field, so the format needs no timestamps or marks for deleted folders. The internal
  id tells which folder is which, whatever happens to its ID or name.

To decide with sync: what to do when two devices created folders with the same ID, and
when one deleted a folder that the other changed. Until then the data must survive two
folders with the same ID: the first one opens, and the chats of both stay hidden.

## Known limits

- **Any open folder shows the others' chats.** "Add chats" lists chats from all private
  folders, including those with a phrase and those outside the list. The owner chose
  this over adding from inside the first folder.
- A folder without a phrase opens for anyone who knows its ID or sees it in the list.
  Preferences → Privacy has a switch that locks these settings with the screen lock.
- Whoever types an ID learns that the folder exists, phrase or not.
- An ID can't be used as an ordinary search while its folder exists.
- IDs and names can be read by anyone who can read the app's files, like the ids of the
  hidden chats already.

## Approaches

1. **Chosen: extend the folder format.** Optional fields next to the ones there are, the
   ID in plain text. Old folders work without a migration, the ID can be shown and
   changed, and sync can notice equal IDs. The files give the ID away.
2. **Store the ID as a hash, like the phrase:** rejected. It can't be shown in the
   settings, every check is slow, and sync can't notice equal IDs. It protects little:
   the ids of the hidden chats lie next to it.
3. **A new format with a migration:** rejected. An old folder can't be converted before
   its phrase is typed, so both formats would have to stay.

## Constraints

- Every change still goes through `PrivateFolderStore`, which reports it.
- Edits in Telegram's files stay small: the search listener and the title in
  `DialogsActivity`, and the list and search filter in `UsersSelectActivity`.
- Phrase checks run off the UI thread. ID checks are instant and run on it.
- While a dialog waits for a check or a save, it shows progress, and the user can't close
  it. The timer and the screen still can.
- IDs, names and phrases never reach logs or crash reports.
- The store, the ID rules and the folder format are plain Java, tested on the JVM. The
  screens are checked on a device.
- Atomic commits, each one that affects the APK bumps `MAUVE_VERSION_CODE`. Strings in
  all six languages the feature has. `CHANGELOG.md` is updated.

## Left to the builder

Class and method names, exact strings, and the commit order.
