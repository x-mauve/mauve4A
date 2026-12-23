package app.exteraless.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Tracks queued by hand, kept apart from the playlist. The playlist is keyed by message ID and
 * re-sorted on every loaded page, so tracks from other chats can't live in it.
 */
public final class TrackQueue<T> {

    private final ArrayList<T> next = new ArrayList<>();
    private final ArrayList<T> last = new ArrayList<>();
    private final BiPredicate<T, T> same;

    public TrackQueue(BiPredicate<T, T> same) {
        this.same = same;
    }

    /** Puts the tracks ahead of everything queued, in the given order. */
    public void addFirst(List<T> tracks) {
        next.addAll(0, takeOut(tracks));
    }

    /** @param afterPlaylist wait for the playlist to run out instead of interrupting it */
    public void addLast(List<T> tracks, boolean afterPlaylist) {
        list(afterPlaylist).addAll(takeOut(tracks));
    }

    /** Queueing a track again moves it, so drop the old entry and repeats within the batch. */
    private ArrayList<T> takeOut(List<T> tracks) {
        ArrayList<T> unique = new ArrayList<>();
        for (T track : tracks) {
            if (indexOf(unique, track) < 0) {
                unique.add(track);
                remove(track);
            }
        }
        return unique;
    }

    /** The first track that can be played, or null. Tracks that can't stay in the queue. */
    public T peek(boolean afterPlaylist, Predicate<T> playable) {
        for (T track : list(afterPlaylist)) {
            if (playable.test(track)) {
                return track;
            }
        }
        return null;
    }

    public boolean remove(T track) {
        return remove(next, track) || remove(last, track);
    }

    public void removeIf(Predicate<T> filter) {
        next.removeIf(filter);
        last.removeIf(filter);
    }

    public boolean move(boolean afterPlaylist, int from, int to) {
        ArrayList<T> list = list(afterPlaylist);
        if (from == to || from < 0 || to < 0 || from >= list.size() || to >= list.size()) {
            return false;
        }
        list.add(to, list.remove(from));
        return true;
    }

    public void clear() {
        next.clear();
        last.clear();
    }

    public void clear(boolean afterPlaylist) {
        list(afterPlaylist).clear();
    }

    public List<T> tracks(boolean afterPlaylist) {
        return Collections.unmodifiableList(list(afterPlaylist));
    }

    private ArrayList<T> list(boolean afterPlaylist) {
        return afterPlaylist ? last : next;
    }

    private boolean remove(ArrayList<T> list, T track) {
        int index = indexOf(list, track);
        if (index < 0) {
            return false;
        }
        list.remove(index);
        return true;
    }

    private int indexOf(ArrayList<T> list, T track) {
        for (int i = 0; i < list.size(); i++) {
            if (same.test(list.get(i), track)) {
                return i;
            }
        }
        return -1;
    }
}
