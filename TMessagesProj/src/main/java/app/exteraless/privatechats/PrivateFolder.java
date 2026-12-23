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
 * A private folder: the check value of its phrase and the server ids of its chats.
 * The JSON is meant to move between devices, so fields unknown to this version are kept.
 */
public final class PrivateFolder {

    /** Runs while the user types: about 30 ms on a phone. */
    static final int ITERATIONS = 10_000;

    private static final String KDF_NAME = "pbkdf2-sha256";
    private static final int SALT_LENGTH = 16;

    public final String id;
    /** User ids and negative chat ids. */
    public final Set<Long> peers;

    private final JsonObject source;

    private PrivateFolder(String id, Set<Long> peers, JsonObject source) {
        this.id = id;
        this.peers = Collections.unmodifiableSet(peers);
        this.source = source;
    }

    static PrivateFolder create(String phrase) {
        final JsonObject json = new JsonObject();
        json.addProperty("id", UUID.randomUUID().toString());
        json.add("peers", new JsonArray());
        return fromJson(json).withPhrase(phrase);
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

    PrivateFolder withPhrase(String phrase) {
        final byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);
        final JsonObject kdf = new JsonObject();
        kdf.addProperty("name", KDF_NAME);
        kdf.addProperty("iterations", ITERATIONS);
        kdf.addProperty("salt", ByteString.of(salt).base64());
        final JsonObject json = toJson();
        json.add("kdf", kdf);
        json.addProperty("check", ByteString.of(PhraseKey.check(PhraseKey.derive(phrase, salt, ITERATIONS))).base64());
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
}
