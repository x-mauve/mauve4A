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
import java.util.function.UnaryOperator;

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

        /** The last good data, kept in another file in case the first one is damaged. */
        String readCopy();

        void writeCopy(String json);

        /** Text that can't be read, so that nothing overwrites it. Null deletes it. */
        void keepDamaged(String text);
    }

    private static final int SCHEMA_VERSION = 1;

    private final Storage storage;
    private final Runnable onChanged;

    // Replaced as a whole, so any thread can read it without a lock
    private volatile State state;
    private boolean restored;

    PrivateFolderStore(Storage storage, Runnable onChanged) {
        this.storage = storage;
        this.onChanged = onChanged;
        state = load();
    }

    private State load() {
        final String json = storage.read();
        final String copy = storage.readCopy();
        final State current = parse(json);
        if (current != null) {
            if (!json.equals(copy)) {
                storage.writeCopy(json);
            }
            return current;
        }
        if (json != null) {
            storage.keepDamaged(json);
        }
        final State previous = parse(copy);
        if (previous == null) {
            return State.empty();
        }
        storage.write(copy);
        restored = true;
        return previous;
    }

    /** The data was damaged or lost, and the copy replaced it. */
    boolean wasRestored() {
        return restored;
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

    /** Folders that the user keeps in the list, in the order they were created. */
    List<PrivateFolder> listed() {
        final List<PrivateFolder> listed = new ArrayList<>();
        for (PrivateFolder folder : state.folders) {
            if (folder.listed) {
                listed.add(folder);
            }
        }
        return listed;
    }

    /** Null for an unknown or null id. */
    PrivateFolder folder(String folderId) {
        return state.find(folderId);
    }

    /** By the ID that the user typed. The first one when two folders have the same, null when none has it. */
    PrivateFolder findByHandle(String text) {
        for (PrivateFolder folder : state.folders) {
            if (FolderText.same(folder.handle, text)) {
                return folder;
            }
        }
        return null;
    }

    /** Folders made before IDs open by their phrase alone. */
    boolean hasOldFolders() {
        for (PrivateFolder folder : state.folders) {
            if (folder.handle == null) {
                return true;
            }
        }
        return false;
    }

    /** Folder id, or null if no folder without an ID has this phrase. Slow, not for the UI thread. */
    String unlockOld(String phrase) {
        for (PrivateFolder folder : state.folders) {
            if (folder.handle == null && folder.matches(phrase)) {
                return folder.id;
            }
        }
        return null;
    }

    /** Folder id, or null when the ID is taken. Slow, not for the UI thread. */
    String add(String handle) {
        if (!FolderText.isId(handle) || unlockOld(handle) != null) {
            return null;
        }
        final PrivateFolder folder = PrivateFolder.create(handle);
        synchronized (this) {
            if (findByHandle(handle) != null) {
                return null;
            }
            final List<PrivateFolder> folders = new ArrayList<>(state.folders);
            folders.add(folder);
            save(folders);
        }
        onChanged.run();
        return folder.id;
    }

    /** False when the ID is taken or the folder is gone. Slow, not for the UI thread. */
    boolean setHandle(String folderId, String handle) {
        if (!FolderText.isId(handle) || state.find(folderId) == null) {
            return false;
        }
        // Both an ID and an old phrase open a folder from the same places
        final String owner = unlockOld(handle);
        if (owner != null && !owner.equals(folderId)) {
            return false;
        }
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            if (folder == null) {
                return false;
            }
            for (PrivateFolder other : state.folders) {
                if (other != folder && FolderText.same(other.handle, handle)) {
                    return false;
                }
            }
            replace(folder, folder.withHandle(handle));
        }
        onChanged.run();
        return true;
    }

    /** A blank name removes it. */
    void setName(String folderId, String name) {
        change(folderId, folder -> folder.withName(name));
    }

    void setListed(String folderId, boolean listed) {
        change(folderId, folder -> folder.withListed(listed));
    }

    /** Slow, not for the UI thread. */
    boolean checkPhrase(String folderId, String phrase) {
        final PrivateFolder folder = state.find(folderId);
        return folder != null && folder.matches(phrase);
    }

    /** False without a folder, or while it has no ID and the phrase is what opens it. Slow, not for the UI thread. */
    boolean setPhrase(String folderId, String phrase) {
        final PrivateFolder current = state.find(folderId);
        if (current == null || current.handle == null || !PhraseKey.isLongEnough(phrase)) {
            return false;
        }
        final PrivateFolder.Lock lock = PrivateFolder.Lock.of(phrase);
        return change(folderId, folder -> folder.handle == null ? null : folder.withLock(lock));
    }

    /** False without a folder, or while it has no ID and the phrase is what opens it. */
    boolean removePhrase(String folderId) {
        return change(folderId, folder -> folder.handle == null ? null : folder.withLock(null));
    }

    /** False when the folder is gone or the change returns null. */
    private boolean change(String folderId, UnaryOperator<PrivateFolder> change) {
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            final PrivateFolder updated = folder == null ? null : change.apply(folder);
            if (updated == null) {
                return false;
            }
            replace(folder, updated);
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

    /** A peer can be in several folders. */
    void addPeers(String folderId, Collection<Long> peers) {
        synchronized (this) {
            final PrivateFolder folder = state.find(folderId);
            if (folder == null) {
                return;
            }
            final Set<Long> updated = new LinkedHashSet<>(folder.peers);
            if (!updated.addAll(peers)) {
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
            if (from == to || !state.hiddenPeers.contains(from)) {
                return;
            }
            final List<PrivateFolder> folders = new ArrayList<>(state.folders);
            for (int i = 0; i < folders.size(); i++) {
                final PrivateFolder folder = folders.get(i);
                if (folder.peers.contains(from)) {
                    final Set<Long> updated = new LinkedHashSet<>(folder.peers);
                    updated.remove(from);
                    updated.add(to);
                    folders.set(i, folder.withPeers(updated));
                }
            }
            save(folders);
        }
        onChanged.run();
    }

    void clear() {
        synchronized (this) {
            storage.writeCopy(null);
            storage.keepDamaged(null);
            storage.write(null);
            state = State.empty();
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
        final String json = updated.toJson().toString();
        storage.write(json);
        storage.writeCopy(json);
        state = updated;
    }

    /** Null when there is nothing to read or it's damaged. */
    private static State parse(String json) {
        if (json == null) {
            return null;
        }
        final List<PrivateFolder> folders = new ArrayList<>();
        final List<JsonElement> unreadable = new ArrayList<>();
        final JsonObject document;
        try {
            document = JsonParser.parseString(json).getAsJsonObject();
            final JsonElement array = document.remove("folders");
            if (array != null) {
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
            return null;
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

        static State empty() {
            final JsonObject document = new JsonObject();
            document.addProperty("schema_version", SCHEMA_VERSION);
            return new State(document, new ArrayList<>(), new ArrayList<>());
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
