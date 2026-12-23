# Play next and Add to queue

## Intent

While music plays, line up tracks by hand without losing the playlist that is
playing. Today a track from another chat can only replace the whole playlist.

## Goals

- **Play next** puts tracks right after the current one, ahead of anything queued.
- **Add to queue** depends on a switch, on by default:
  - on: tracks play after the ones already queued, then the playlist goes on from
    where it stopped;
  - off: tracks play once the playlist runs out.
- Both appear only while music is playing or paused, in four places: the message
  menu, the selection menu in a chat, the selection in the Music tab of a profile,
  and the track lists of both players.
- The queue sheet of the new player gets sections: queued tracks after the current
  one, with remove, reorder and Clear, then the rest of the playlist. An empty
  queue leaves the sheet as it was.
- A new Player settings screen holds the switch and opens the player style editor.
  It is reachable from Preferences and from General.

## Rules

- A track is in the queue once: queueing it again moves it. It leaves the queue
  when it starts.
- Shuffle doesn't touch the queue. Repeating one track and "play once" hold it
  until the user skips.
- "Previous" on a queued track returns to the playlist track before it.
- Starting another playlist keeps the queue. Closing the player clears it, and so
  does an app restart.
- Deleted messages leave the queue. Scheduled and unsent ones can't be queued.
- Offline, tracks that aren't downloaded are skipped, as in a playlist.
- Only tracks of the account that is playing can be queued: the players are bound to
  one account. Starting music from another account drops the rest of the queue.
- Several selected tracks are queued in the order they are shown.

## Non-goals

- Saving the queue between launches.
- Showing the queue in the classic player. It plays there, but the list doesn't
  show it.
- Queueing voice messages and audio from articles.

## Approaches

1. **Chosen:** a separate queue next to the playlist. Playlist order, paging and
   shuffle stay untouched, and tracks from other chats are safe.
2. Insert into the playlist itself: rejected. It is keyed by message ID alone, so
   tracks from two chats can collide, and every loaded page re-sorts it.
3. Replace the playlist with a snapshot: rejected, paging would stop working.

## Constraints

- The queue logic is plain Java, tested on the JVM.
- Atomic commits, each one that affects the APK bumps `MAUVE_VERSION_CODE`.
