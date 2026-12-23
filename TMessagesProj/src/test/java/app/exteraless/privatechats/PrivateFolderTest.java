package app.exteraless.privatechats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class PrivateFolderTest {

    private static final String PHRASE = "correct horse";
    private static final Set<Long> PEERS = new HashSet<>(Arrays.asList(123L, -456L));

    @Test
    public void matchesOnlyItsPhrase() {
        final PrivateFolder folder = PrivateFolder.create(PHRASE);
        assertTrue(folder.matches(PHRASE));
        assertTrue(folder.matches("Correct horse "));
        assertFalse(folder.matches("correct horses"));
    }

    @Test
    public void survivesJson() {
        final PrivateFolder folder = PrivateFolder.create(PHRASE).withPeers(PEERS);
        final PrivateFolder restored = reload(folder);
        assertEquals(folder.id, restored.id);
        assertEquals(PEERS, restored.peers);
        assertTrue(restored.matches(PHRASE));
    }

    @Test
    public void neverStoresThePhrase() {
        assertFalse(PrivateFolder.create(PHRASE).toJson().toString().contains(PHRASE));
    }

    @Test
    public void keepsUnknownFields() {
        final JsonObject json = PrivateFolder.create(PHRASE).toJson();
        json.addProperty("color", 3);
        final PrivateFolder folder = PrivateFolder.fromJson(json).withPeers(PEERS);
        assertEquals(3, reload(folder).toJson().get("color").getAsInt());
    }

    @Test
    public void newPhraseReplacesTheOld() {
        final PrivateFolder old = PrivateFolder.create(PHRASE).withPeers(PEERS);
        final PrivateFolder changed = reload(old.withPhrase("battery staple"));
        assertEquals(old.id, changed.id);
        assertEquals(PEERS, changed.peers);
        assertTrue(changed.matches("battery staple"));
        assertFalse(changed.matches(PHRASE));
        assertNotEquals(old.toJson().get("kdf"), changed.toJson().get("kdf"));
    }

    @Test
    public void unknownKdfKeepsPeersButNeverMatches() {
        final JsonObject json = PrivateFolder.create(PHRASE).withPeers(PEERS).toJson();
        json.getAsJsonObject("kdf").addProperty("name", "argon2id");
        json.getAsJsonObject("kdf").addProperty("memory", 65536);
        final PrivateFolder folder = PrivateFolder.fromJson(json);
        assertEquals(PEERS, folder.peers);
        assertFalse(folder.matches(PHRASE));
        assertEquals(json, folder.toJson());
        assertEquals(json.get("kdf"), folder.withPeers(PEERS).toJson().get("kdf"));
    }

    @Test
    public void damagedFieldsKeepWhatCanBeRead() {
        final PrivateFolder folder = PrivateFolder.fromJson(JsonParser.parseString(
                "{\"id\": \"a\", \"kdf\": 5, \"check\": [], \"peers\": [1, \"x\", null, -2]}").getAsJsonObject());
        assertEquals(new HashSet<>(Arrays.asList(1L, -2L)), folder.peers);
        assertFalse(folder.matches(PHRASE));
        assertNull(PrivateFolder.fromJson(new JsonObject()));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void peersCantBeChanged() {
        PrivateFolder.create(PHRASE).withPeers(PEERS).peers.add(7L);
    }

    private static PrivateFolder reload(PrivateFolder folder) {
        return PrivateFolder.fromJson(JsonParser.parseString(folder.toJson().toString()).getAsJsonObject());
    }
}
