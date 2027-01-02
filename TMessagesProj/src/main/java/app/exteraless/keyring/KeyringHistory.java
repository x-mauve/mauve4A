package app.exteraless.keyring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The last attempts to enter a phrase, in history.json. Thread safe, and reading never waits for the disk. */
final class KeyringHistory {

    static final int LIMIT = 200;

    private final KeyringFile file;
    /** Newest first. Never changed, only replaced. */
    private volatile List<KeyringEntry> lines = Collections.emptyList();
    private long next = 1;

    KeyringHistory(KeyringFile file) {
        this.file = file;
        try {
            JsonObject data = file.read();
            if (data != null) {
                load(data);
            }
        } catch (Exception e) {
            log("read", e);
        }
    }

    /** Returns the id of the line. */
    synchronized long add(long userId, long time, KeyringEntry.Way way, KeyringEntry.Result result) {
        long id = next++;
        List<KeyringEntry> changed = new ArrayList<>(lines);
        changed.add(0, new KeyringEntry(id, userId, time, way, result));
        replace(changed.size() > LIMIT ? changed.subList(0, LIMIT) : changed);
        return id;
    }

    /** A line that is gone is ignored. */
    synchronized void change(long id, KeyringEntry.Result result) {
        List<KeyringEntry> changed = new ArrayList<>(lines);
        for (int i = 0; i < changed.size(); i++) {
            KeyringEntry line = changed.get(i);
            if (line.id() == id) {
                changed.set(i, new KeyringEntry(id, line.userId(), line.time(), line.way(), result));
                replace(changed);
                return;
            }
        }
    }

    /** Newest first. */
    List<KeyringEntry> all() {
        return lines;
    }

    /** When a phrase was sent last, 0 for never. User 0 means any account. */
    long last(long userId) {
        for (KeyringEntry line : lines) {
            if (line.result() != KeyringEntry.Result.DECLINED && (userId == 0 || line.userId() == userId)) {
                return line.time();
            }
        }
        return 0;
    }

    synchronized void forget(long userId) {
        List<KeyringEntry> changed = new ArrayList<>(lines);
        if (changed.removeIf(line -> line.userId() == userId)) {
            replace(changed);
        }
    }

    synchronized void clear() {
        replace(new ArrayList<>());
    }

    /** With the file. Ids go on from where they were while the process lives. */
    synchronized void delete() {
        lines = Collections.emptyList();
        file.delete();
    }

    private void load(JsonObject data) {
        List<KeyringEntry> loaded = new ArrayList<>();
        for (JsonElement element : data.getAsJsonArray("lines")) {
            try {
                JsonObject line = element.getAsJsonObject();
                loaded.add(new KeyringEntry(line.get("id").getAsLong(), line.get("userId").getAsLong(),
                        line.get("time").getAsLong(),
                        KeyringEntry.Way.valueOf(line.get("way").getAsString()),
                        KeyringEntry.Result.valueOf(line.get("result").getAsString())));
            } catch (RuntimeException e) {
                log("read a line of", e);
            }
        }
        lines = Collections.unmodifiableList(loaded);
        // A broken "next" must not give a new line the id of an old one
        for (KeyringEntry line : loaded) {
            next = Math.max(next, line.id() + 1);
        }
        next = Math.max(next, data.get("next").getAsLong());
    }

    private void replace(List<KeyringEntry> changed) {
        lines = Collections.unmodifiableList(changed);
        JsonObject data = new JsonObject();
        // Kept apart from the lines: an id must not come back after they are cleared
        data.addProperty("next", next);
        JsonArray saved = new JsonArray();
        for (KeyringEntry line : changed) {
            JsonObject one = new JsonObject();
            one.addProperty("id", line.id());
            one.addProperty("userId", line.userId());
            one.addProperty("time", line.time());
            one.addProperty("way", line.way().name());
            one.addProperty("result", line.result().name());
            saved.add(one);
        }
        data.add("lines", saved);
        try {
            file.write(data, null);
        } catch (Exception e) {
            log("write", e);
        }
    }

    private static void log(String action, Exception e) {
        FileLog.e("keyring: can't " + action + " the history: " + e.getClass().getName());
    }
}
