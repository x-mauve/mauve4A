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
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class PrivateFolderTest {

    private static final String PHRASE = "correct horse";
    /** Made by 1.0.0-preview.1 with 10,000 iterations. */
    private static final String OLD_JSON = "{\"id\":\"4a2f3d84-9bed-4c54-90fb-1b5059e49f97\",\"peers\":[123,-456],"
            + "\"kdf\":{\"name\":\"pbkdf2-sha256\",\"iterations\":10000,\"salt\":\"rdHAhSLOJFPCDIFLvZAZng==\"},\"check\":\"axCpZUqmoqWEWrc6LKEI+TlT6sPP2lNWejMzwEaWx9E=\"}";
    private static final Set<Long> PEERS = new HashSet<>(Arrays.asList(123L, -456L));

    @Test
    public void matchesOnlyItsPhrase() {
        final PrivateFolder folder = old(PHRASE);
        assertTrue(folder.matches(PHRASE));
        assertTrue(folder.matches("Correct horse "));
        assertFalse(folder.matches("correct horses"));
    }

    @Test
    public void survivesJson() {
        final PrivateFolder folder = old(PHRASE).withPeers(PEERS);
        final PrivateFolder restored = reload(folder);
        assertEquals(folder.id, restored.id);
        assertEquals(PEERS, restored.peers);
        assertTrue(restored.matches(PHRASE));
    }

    @Test
    public void neverStoresThePhrase() {
        assertFalse(old(PHRASE).toJson().toString().contains(PHRASE));
    }

    @Test
    public void keepsUnknownFields() {
        final JsonObject json = old(PHRASE).toJson();
        json.addProperty("color", 3);
        final PrivateFolder folder = PrivateFolder.fromJson(json).withPeers(PEERS);
        assertEquals(3, reload(folder).toJson().get("color").getAsInt());
    }

    @Test
    public void newPhraseReplacesTheOld() {
        final PrivateFolder old = old(PHRASE).withPeers(PEERS);
        final PrivateFolder changed = reload(old.withLock(PrivateFolder.Lock.of("battery staple")));
        assertEquals(old.id, changed.id);
        assertEquals(PEERS, changed.peers);
        assertTrue(changed.matches("battery staple"));
        assertFalse(changed.matches(PHRASE));
        assertNotEquals(old.toJson().get("kdf"), changed.toJson().get("kdf"));
    }

    @Test
    public void unknownKdfKeepsPeersButNeverMatches() {
        final JsonObject json = old(PHRASE).withPeers(PEERS).toJson();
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
        old(PHRASE).withPeers(PEERS).peers.add(7L);
    }

    @Test
    public void newFolderIsListedAndHasNoPhrase() {
        final PrivateFolder folder = reload(PrivateFolder.create(" Work "));
        assertEquals("Work", folder.handle);
        assertNull(folder.name);
        assertTrue(folder.listed);
        assertFalse(folder.hasPhrase());
        assertFalse(folder.matches(""));
        assertFalse(folder.toJson().has("kdf"));
    }

    @Test
    public void folderMadeBeforeIdsIsReadAsBefore() {
        final PrivateFolder folder = reload(old(PHRASE).withPeers(PEERS));
        assertNull(folder.handle);
        assertFalse(folder.listed);
        assertTrue(folder.matches(PHRASE));
        assertEquals(PEERS, folder.peers);
    }

    @Test
    public void newPhrasesAreHashedLongerThanOldOnes() {
        final JsonObject json = PrivateFolder.create("work").withLock(PrivateFolder.Lock.of(PHRASE)).toJson();
        assertEquals(200_000, json.getAsJsonObject("kdf").get("iterations").getAsInt());
        assertTrue(PrivateFolder.fromJson(JsonParser.parseString(OLD_JSON).getAsJsonObject()).matches(PHRASE));
    }

    @Test
    public void changesKeepEverythingElse() {
        final PrivateFolder folder = reload(PrivateFolder.create("work").withName("Work").withPeers(PEERS)
                .withLock(PrivateFolder.Lock.of("1234")).withListed(false).withHandle("job"));
        assertEquals("job", folder.handle);
        assertEquals("Work", folder.name);
        assertFalse(folder.listed);
        assertTrue(folder.matches("1234"));
        assertEquals(PEERS, folder.peers);
    }

    @Test
    public void phraseAndNameCanBeRemoved() {
        final PrivateFolder folder = reload(PrivateFolder.create("work").withName("Work").withLock(PrivateFolder.Lock.of(PHRASE)));
        assertFalse(reload(folder.withLock(null)).hasPhrase());
        assertFalse(folder.withLock(null).toJson().has("check"));
        assertFalse(folder.withName(" ").toJson().has("name"));
    }

    @Test
    public void unknownLockIsNotAnOpenFolder() {
        for (String lock : new String[]{"\"kdf\": {\"name\": \"argon2id\"}", "\"kdf\": 5", "\"check\": []"}) {
            final PrivateFolder folder = PrivateFolder.fromJson(JsonParser.parseString(
                    "{\"id\": \"a\", \"handle\": \"work\", " + lock + "}").getAsJsonObject());
            assertTrue(lock, folder.hasPhrase());
            assertFalse(lock, folder.matches(PHRASE));
        }
    }

    @Test
    public void damagedNewFieldsAreIgnored() {
        final PrivateFolder folder = PrivateFolder.fromJson(JsonParser.parseString(
                "{\"id\": \"a\", \"handle\": {}, \"name\": 5.5, \"listed\": \"x\", \"peers\": [1]}").getAsJsonObject());
        assertNull(folder.handle);
        assertNull(folder.name);
        assertFalse(folder.listed);
        assertEquals(Collections.singleton(1L), folder.peers);
    }

    /** Like the folders made before IDs. */
    private static PrivateFolder old(String phrase) {
        return PrivateFolder.create(null).withLock(PrivateFolder.Lock.of(phrase));
    }

    private static PrivateFolder reload(PrivateFolder folder) {
        return PrivateFolder.fromJson(JsonParser.parseString(folder.toJson().toString()).getAsJsonObject());
    }
}
