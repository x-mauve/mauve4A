package app.exteraless.privatechats;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * All private folders of an account. Every change goes through this class and is
 * reported, so sync will be able to listen here and write here.
 */
public final class PrivateFolderStore {

    interface Storage {
        /** Null when nothing is stored. */
        String read();

        /** Null deletes what is stored. */
        void write(String json);
    }

    private static final int SCHEMA_VERSION = 1;

    private final Storage storage;
    private final Runnable onChanged;

    // Replaced as a whole, so any thread can read it without a lock
    private volatile State state;

    PrivateFolderStore(Storage storage, Runnable onChanged) {
        this.storage = storage;
        this.onChanged = onChanged;
        state = parse(storage.read());
    }

    boolean isEmpty() {
        return state.folders.isEmpty();
    }

    /** Immutable snapshot, safe on any thread. */
    Set<Long> hiddenPeers() {
        return state.hiddenPeers;
    }

    /** Immutable snapshot, safe on any thread. */
    Set<Long> peers(String folderId) {
        final PrivateFolder folder = state.find(folderId);
        return folder == null ? Collections.emptySet() : folder.peers;
    }

    /** Folder id, or null if no folder has this phrase. Slow, not for the UI thread. */
    String unlock(String phrase) {
        for (PrivateFolder folder : state.folders) {
            if (folder.matches(phrase)) {
                return folder.id;
            }
        }
        return null;
    }

    /** Folder id. Slow, not for the UI thread. */
    String create(String phrase) {
        final String existing = unlock(phrase);
        if (existing != null) {
            return existing;
        }
        final PrivateFolder folder = PrivateFolder.create(null).withLock(PrivateFolder.Lock.of(phrase));
        synchronized (this) {
            final List<PrivateFolder> folders = new ArrayList<>(state.folders);
            folders.add(folder);
            save(folders);
        }
        onChanged.run();
        return folder.id;
    }

    /** False if another folder has this phrase. Slow, not for the UI thread. */
    boolean changePhrase(String folderId, String phrase) {
        final String owner = unlock(phrase);
        if (owner != null && !owner.equals(folderId)) {
            return false;
        }
        final PrivateFolder.Lock lock = PrivateFolder.Lock.of(phrase);
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            if (folder == null) {
                return false;
            }
            replace(folder, folder.withLock(lock));
        }
        onChanged.run();
        return true;
    }

    void delete(String folderId) {
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            if (folder == null) {
                return;
            }
            replace(folder, null);
        }
        onChanged.run();
    }

    /** Skips peers of other folders. */
    void addPeers(String folderId, Collection<Long> peers) {
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            if (folder == null) {
                return;
            }
            final Set<Long> updated = new LinkedHashSet<>(folder.peers);
            for (Long peer : peers) {
                if (!state.hiddenPeers.contains(peer)) {
                    updated.add(peer);
                }
            }
            if (updated.equals(folder.peers)) {
                return;
            }
            replace(folder, folder.withPeers(updated));
        }
        onChanged.run();
    }

    void removePeers(String folderId, Collection<Long> peers) {
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            if (folder == null) {
                return;
            }
            final Set<Long> updated = new LinkedHashSet<>(folder.peers);
            if (!updated.removeAll(new HashSet<>(peers))) {
                return;
            }
            replace(folder, folder.withPeers(updated));
        }
        onChanged.run();
    }

    /** A group became a supergroup. */
    void replacePeer(long from, long to) {
        synchronized (this) {
            PrivateFolder folder = null;
            for (PrivateFolder item : state.folders) {
                if (item.peers.contains(from)) {
                    folder = item;
                    break;
                }
            }
            if (folder == null || from == to) {
                return;
            }
            final Set<Long> updated = new LinkedHashSet<>(folder.peers);
            updated.remove(from);
            if (!state.hiddenPeers.contains(to)) {
                updated.add(to);
            }
            replace(folder, folder.withPeers(updated));
        }
        onChanged.run();
    }

    void clear() {
        synchronized (this) {
            storage.write(null);
            state = parse(null);
        }
        onChanged.run();
    }

    private void replace(PrivateFolder old, PrivateFolder updated) {
        final List<PrivateFolder> folders = new ArrayList<>(state.folders);
        final int index = folders.indexOf(old);
        if (updated == null) {
            folders.remove(index);
        } else {
            folders.set(index, updated);
        }
        save(folders);
    }

    private void save(List<PrivateFolder> folders) {
        final State updated = new State(state.document, state.unreadable, folders);
        storage.write(updated.toJson().toString());
        state = updated;
    }

    private static State parse(String json) {
        final List<PrivateFolder> folders = new ArrayList<>();
        final List<JsonElement> unreadable = new ArrayList<>();
        JsonObject document = new JsonObject();
        if (json != null) {
            try {
                document = JsonParser.parseString(json).getAsJsonObject();
                final JsonElement array = document.remove("folders");
                if (array != null && array.isJsonArray()) {
                    for (JsonElement item : array.getAsJsonArray()) {
                        final PrivateFolder folder = item.isJsonObject() ? PrivateFolder.fromJson(item.getAsJsonObject()) : null;
                        if (folder != null) {
                            folders.add(folder);
                        } else {
                            unreadable.add(item);
                        }
                    }
                }
            } catch (RuntimeException e) {
                // The stored text stays as it is until the user changes something
                document = new JsonObject();
            }
        }
        if (!document.has("schema_version")) {
            document.addProperty("schema_version", SCHEMA_VERSION);
        }
        return new State(document, unreadable, folders);
    }

    private static final class State {

        /** The document without its folders. A newer version may have added fields to it. */
        final JsonObject document;
        final List<JsonElement> unreadable;
        final List<PrivateFolder> folders;
        final Set<Long> hiddenPeers;

        State(JsonObject document, List<JsonElement> unreadable, List<PrivateFolder> folders) {
            this.document = document;
            this.unreadable = unreadable;
            this.folders = Collections.unmodifiableList(folders);
            final Set<Long> peers = new HashSet<>();
            for (PrivateFolder folder : folders) {
                peers.addAll(folder.peers);
            }
            hiddenPeers = Collections.unmodifiableSet(peers);
        }

        PrivateFolder find(String folderId) {
            for (PrivateFolder folder : folders) {
                if (folder.id.equals(folderId)) {
                    return folder;
                }
            }
            return null;
        }

        JsonObject toJson() {
            final JsonArray array = new JsonArray();
            for (PrivateFolder folder : folders) {
                array.add(folder.toJson());
            }
            for (JsonElement item : unreadable) {
                array.add(item);
            }
            final JsonObject json = document.deepCopy();
            json.add("folders", array);
            return json;
        }
    }
}
