package app.exteraless.privatechats;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import okio.ByteString;

/**
 * A private folder: the ID that opens it, an optional name, the check value of its
 * phrase if it has one, and the server ids of its chats.
 * The JSON is meant to move between devices, so fields unknown to this version are kept.
 */
public final class PrivateFolder {

    /** About 0.6 s on a phone. Folders made before IDs have 10,000: their phrases are checked while the user types. */
    static final int ITERATIONS = 200_000;

    private static final String KDF_NAME = "pbkdf2-sha256";
    private static final int SALT_LENGTH = 16;

    /** Random and never changes. The ID that the user knows is the handle. */
    public final String id;
    /** Null in folders made before IDs. */
    public final String handle;
    /** Null when there is none. */
    public final String name;
    public final boolean listed;
    /** User ids and negative chat ids. */
    public final Set<Long> peers;

    private final JsonObject source;

    private PrivateFolder(String id, Set<Long> peers, JsonObject source) {
        this.id = id;
        handle = readText(source, "handle");
        name = readText(source, "name");
        listed = readFlag(source, "listed");
        this.peers = Collections.unmodifiableSet(peers);
        this.source = source;
    }

    /** In the list and without a phrase. Null makes a folder like those before IDs, outside the list. */
    static PrivateFolder create(String handle) {
        final JsonObject json = new JsonObject();
        json.addProperty("id", UUID.randomUUID().toString());
        json.add("peers", new JsonArray());
        final PrivateFolder folder = fromJson(json);
        return handle == null ? folder : folder.withHandle(handle).withListed(true);
    }

    /** Also true for a phrase this version can't check: such a folder must stay locked. */
    public boolean hasPhrase() {
        return source.has("kdf") || source.has("check");
    }

    boolean matches(String phrase) {
        // An empty key is an error for HMAC, not just a wrong phrase
        if (!PhraseKey.isLongEnough(phrase)) {
            return false;
        }
        try {
            final JsonObject kdf = source.getAsJsonObject("kdf");
            final int iterations = kdf.get("iterations").getAsInt();
            final ByteString salt = ByteString.decodeBase64(kdf.get("salt").getAsString());
            final ByteString check = ByteString.decodeBase64(source.get("check").getAsString());
            if (!KDF_NAME.equals(kdf.get("name").getAsString()) || iterations <= 0 || salt == null || check == null) {
                return false;
            }
            final byte[] key = PhraseKey.derive(phrase, salt.toByteArray(), iterations);
            return MessageDigest.isEqual(PhraseKey.check(key), check.toByteArray());
        } catch (RuntimeException e) {
            // Gson throws several kinds of them for a missing or mistyped field
            return false;
        }
    }

    PrivateFolder withHandle(String handle) {
        return withText("handle", handle);
    }

    /** A blank name removes it. */
    PrivateFolder withName(String name) {
        return withText("name", name);
    }

    PrivateFolder withListed(boolean listed) {
        final JsonObject json = toJson();
        json.addProperty("listed", listed);
        return new PrivateFolder(id, peers, json);
    }

    /** Null removes the phrase. */
    PrivateFolder withLock(Lock lock) {
        final JsonObject json = toJson();
        json.remove("kdf");
        json.remove("check");
        if (lock != null) {
            json.add("kdf", lock.kdf.deepCopy());
            json.addProperty("check", lock.check);
        }
        return new PrivateFolder(id, peers, json);
    }

    private PrivateFolder withText(String field, String text) {
        final String clean = FolderText.clean(text);
        final JsonObject json = toJson();
        if (clean.isEmpty()) {
            json.remove(field);
        } else {
            json.addProperty(field, clean);
        }
        return new PrivateFolder(id, peers, json);
    }

    PrivateFolder withPeers(Collection<Long> peers) {
        final Set<Long> copy = new LinkedHashSet<>(peers);
        final JsonArray array = new JsonArray();
        for (Long peer : copy) {
            array.add(peer);
        }
        final JsonObject json = toJson();
        json.add("peers", array);
        return new PrivateFolder(id, copy, json);
    }

    JsonObject toJson() {
        return source.deepCopy();
    }

    /** Null without an id: such a folder can't be changed or synced. */
    static PrivateFolder fromJson(JsonObject json) {
        final JsonElement id = json.get("id");
        if (id == null || !id.isJsonPrimitive() || id.getAsString().isEmpty()) {
            return null;
        }
        final Set<Long> peers = new LinkedHashSet<>();
        final JsonElement array = json.get("peers");
        if (array != null && array.isJsonArray()) {
            for (JsonElement peer : array.getAsJsonArray()) {
                try {
                    peers.add(peer.getAsLong());
                } catch (RuntimeException ignore) {
                    // One bad id is no reason to show the other chats
                }
            }
        }
        return new PrivateFolder(id.getAsString(), peers, json.deepCopy());
    }

    /** Null for a blank text or another type. */
    private static String readText(JsonObject json, String field) {
        final JsonElement value = json.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || FolderText.clean(value.getAsString()).isEmpty()) {
            return null;
        }
        return value.getAsString();
    }

    private static boolean readFlag(JsonObject json, String field) {
        final JsonElement value = json.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
    }

    /** The stored side of a phrase. Slow to make, so it's made before the store takes its lock. */
    static final class Lock {

        private final JsonObject kdf;
        private final String check;

        private Lock(JsonObject kdf, String check) {
            this.kdf = kdf;
            this.check = check;
        }

        static Lock of(String phrase) {
            final byte[] salt = new byte[SALT_LENGTH];
            new SecureRandom().nextBytes(salt);
            final JsonObject kdf = new JsonObject();
            kdf.addProperty("name", KDF_NAME);
            kdf.addProperty("iterations", ITERATIONS);
            kdf.addProperty("salt", ByteString.of(salt).base64());
            return new Lock(kdf, ByteString.of(PhraseKey.check(PhraseKey.derive(phrase, salt, ITERATIONS))).base64());
        }
    }
}
