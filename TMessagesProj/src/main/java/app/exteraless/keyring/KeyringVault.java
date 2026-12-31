package app.exteraless.keyring;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Phrases encrypted by one vault key, and what a lock needs to give that key back. Thread safe. */
final class KeyringVault {

    private static final int VERSION = 1;
    private static final String CONTEXT = "mauve.keyring.v1|";
    private static final String CHECK_CONTEXT = CONTEXT + "check";

    private final KeyringFile file;
    private final SecureRandom random;

    // Always what the file holds: replaced only after a write went well. Null when there is no vault
    private JsonObject data;
    private boolean broken;

    /** Reads the file. */
    KeyringVault(KeyringFile file, SecureRandom random) {
        this.file = file;
        this.random = random;
        read();
    }

    private void read() {
        broken = false;
        try {
            JsonObject read = file.read();
            if (read != null) {
                validate(read);
                data = read;
            }
        } catch (IOException | RuntimeException e) {
            broken = true;
        }
    }

    synchronized boolean exists() {
        return data != null;
    }

    /**
     * There is a file, but it can't be read or has another version. True until {@link #create}.
     * It may be whole and only unreadable for now, so the keys that open it must stay.
     */
    synchronized boolean wasBroken() {
        return broken;
    }

    synchronized KeyringProtection protection() {
        return data == null ? KeyringProtection.NONE : protection(data);
    }

    /** What a lock wrote, a copy. Null when there is no vault. */
    synchronized JsonObject wrapped() {
        return data == null ? null : data.getAsJsonObject("lock").deepCopy();
    }

    synchronized Set<Long> users() {
        Set<Long> users = new HashSet<>();
        if (data != null) {
            for (String user : data.getAsJsonObject("phrases").keySet()) {
                users.add(Long.parseLong(user));
            }
        }
        return users;
    }

    /** @throws IOException also when a file that couldn't be read before turns out to be whole: it's in use again */
    synchronized void create(VaultKey key, KeyringProtection protection, JsonObject wrapped) throws IOException {
        if (data != null) {
            // The phrases in it would be lost
            throw new IllegalStateException("there is a vault already");
        }
        if (broken) {
            // Reading can fail for a moment, as with too many open files. Don't replace good phrases for that
            read();
            if (data != null) {
                throw new IOException("the vault can be read again");
            }
        }
        JsonObject next = new JsonObject();
        next.addProperty("v", VERSION);
        next.add("lock", lock(protection, wrapped));
        next.add("check", Sealed.seal(key.bytes(), new byte[0], CHECK_CONTEXT, random));
        next.add("phrases", new JsonObject());
        write(next, written -> check(key, written));
        broken = false;
    }

    synchronized void put(VaultKey key, long userId, KeyringPhrase phrase) throws IOException, VaultException {
        check(key, data);
        JsonObject next = data.deepCopy();
        next.getAsJsonObject("phrases").add(Long.toString(userId),
                Sealed.seal(key.bytes(), phrase.bytes(), phraseContext(userId), random));
        write(next, written -> {
            try (KeyringPhrase saved = phrase(key, userId, written)) {
                if (saved == null || !saved.sameAs(phrase)) {
                    throw new VaultException();
                }
            }
        });
    }

    /** Null when there is none. */
    synchronized KeyringPhrase get(VaultKey key, long userId) throws VaultException {
        return data == null ? null : phrase(key, userId, data);
    }

    synchronized void remove(long userId) throws IOException {
        if (data == null || !data.getAsJsonObject("phrases").has(Long.toString(userId))) {
            return;
        }
        JsonObject next = data.deepCopy();
        next.getAsJsonObject("phrases").remove(Long.toString(userId));
        write(next, null);
    }

    /** The vault key stays the same, so the phrases aren't touched. */
    synchronized void rewrap(VaultKey key, KeyringProtection protection, JsonObject wrapped)
            throws IOException, VaultException {
        check(key, data);
        JsonObject next = data.deepCopy();
        next.add("lock", lock(protection, wrapped));
        write(next, written -> check(key, written));
    }

    synchronized void delete() {
        file.delete();
        data = null;
        broken = false;
    }

    private void write(JsonObject next, KeyringFile.Check check) throws IOException {
        file.write(next, written -> {
            if (!written.equals(next)) {
                throw new VaultException();
            }
            if (check != null) {
                check.run(written);
            }
        });
        data = next;
    }

    private static void check(VaultKey key, JsonObject from) throws VaultException {
        if (from == null) {
            throw new VaultException();
        }
        Sealed.open(key.bytes(), from.getAsJsonObject("check"), CHECK_CONTEXT);
    }

    private static KeyringPhrase phrase(VaultKey key, long userId, JsonObject from) throws VaultException {
        JsonObject record = from.getAsJsonObject("phrases").getAsJsonObject(Long.toString(userId));
        return record == null ? null
                : KeyringPhrase.fromBytes(Sealed.open(key.bytes(), record, phraseContext(userId)));
    }

    private static String phraseContext(long userId) {
        return CONTEXT + "phrase|" + userId;
    }

    private static JsonObject lock(KeyringProtection protection, JsonObject wrapped) {
        JsonObject lock = wrapped.deepCopy();
        lock.addProperty("kind", kind(protection));
        return lock;
    }

    private static String kind(KeyringProtection protection) {
        switch (protection) {
            case SCREEN_LOCK:
                return "screen";
            case MASTER_PASSWORD:
                return "password";
            default:
                throw new IllegalArgumentException("a vault needs a protection");
        }
    }

    private static KeyringProtection protection(JsonObject from) {
        String kind = from.getAsJsonObject("lock").get("kind").getAsString();
        for (KeyringProtection protection : Arrays.asList(KeyringProtection.SCREEN_LOCK,
                KeyringProtection.MASTER_PASSWORD)) {
            if (kind(protection).equals(kind)) {
                return protection;
            }
        }
        throw new IllegalArgumentException("unknown lock");
    }

    /** Throws some RuntimeException unless the file has the shape the rest of the class relies on. */
    private static void validate(JsonObject read) {
        if (read.get("v").getAsInt() != VERSION) {
            throw new IllegalArgumentException("another version");
        }
        protection(read);
        requireObject(read.get("check"));
        JsonObject phrases = read.getAsJsonObject("phrases");
        for (String user : phrases.keySet()) {
            Long.parseLong(user);
            requireObject(phrases.get(user));
        }
    }

    private static void requireObject(JsonElement element) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("not an object");
        }
    }
}
