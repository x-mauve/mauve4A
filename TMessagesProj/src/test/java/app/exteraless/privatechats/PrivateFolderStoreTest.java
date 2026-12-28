package app.exteraless.privatechats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PrivateFolderStoreTest {

    private static final String FIRST = "correct horse";
    private static final String SECOND = "battery staple";

    private final MemoryStorage storage = new MemoryStorage();
    private int changes;
    private PrivateFolderStore store = open();

    @Test
    public void startsEmpty() {
        assertTrue(store.isEmpty());
        assertTrue(store.hiddenPeers().isEmpty());
        assertNull(store.unlockOld(FIRST));
        assertNull(storage.json);
    }

    @Test
    public void hiddenPeersAreReadyAfterConstruction() {
        final String a = store.add("work");
        store.addPeers(a, peers(1, -2));
        assertEquals(setOf(1, -2), open().hiddenPeers());
        assertFalse(open().isEmpty());
    }

    @Test
    public void eachOldPhraseOpensItsOwnFolder() {
        final String a = old(FIRST);
        final String b = old(SECOND);
        assertNotEquals(a, b);
        assertEquals(a, store.unlockOld(FIRST));
        assertEquals(b, store.unlockOld("Battery Staple "));
        assertNull(store.unlockOld("something else"));
    }

    @Test
    public void aPeerCanBeInSeveralFolders() {
        final String a = old(FIRST);
        final String b = old(SECOND);
        store.addPeers(a, peers(5));
        store.addPeers(b, peers(5, 6));
        assertEquals(setOf(5, 6), store.peers(b));
        store.removePeers(a, peers(5));
        assertEquals("still in the other folder", setOf(5, 6), store.hiddenPeers());
        store.addPeers(a, peers(5));
        store.delete(b);
        assertEquals(setOf(5), store.hiddenPeers());
    }

    @Test
    public void upgradedGroupIsReplacedInEveryFolder() {
        final String a = old(FIRST);
        final String b = old(SECOND);
        store.addPeers(a, peers(-10));
        store.addPeers(b, peers(-10, -20));
        final int before = changes;
        store.replacePeer(-10, -20);
        assertEquals(setOf(-20), store.peers(a));
        assertEquals(setOf(-20), store.peers(b));
        assertEquals("one change, not one per folder", before + 1, changes);
    }

    @Test
    public void deleteReturnsItsPeers() {
        final String a = old(FIRST);
        final String b = old(SECOND);
        store.addPeers(a, peers(1, 2));
        store.addPeers(b, peers(3));
        store.delete(a);
        assertEquals(setOf(3), store.hiddenPeers());
        assertNull(store.unlockOld(FIRST));
        assertTrue(store.peers(a).isEmpty());
    }

    @Test
    public void removedPeersAreNoLongerHidden() {
        final String a = old(FIRST);
        store.addPeers(a, peers(1, 2));
        store.removePeers(a, peers(1, 9));
        assertEquals(setOf(2), store.hiddenPeers());
    }

    @Test
    public void upgradedGroupStaysHidden() {
        final String a = old(FIRST);
        store.addPeers(a, peers(-10));
        store.replacePeer(-10, -20);
        assertEquals(setOf(-20), store.hiddenPeers());
        assertEquals(setOf(-20), open().peers(a));
    }

    @Test
    public void everyChangeIsReportedOnce() {
        final String a = store.add("work");
        assertEquals(1, changes);
        store.addPeers(a, peers(1, 2));
        assertEquals(2, changes);
        store.addPeers(a, peers(1));
        store.addPeers(a, Collections.emptyList());
        store.addPeers("missing", peers(7));
        store.removePeers(a, peers(7));
        store.replacePeer(7, 8);
        store.delete("missing");
        assertEquals(2, changes);
        assertEquals(2, storage.writes);
        store.clear();
        assertEquals(3, changes);
        assertTrue(store.isEmpty());
        assertNull(storage.json);
    }

    @Test
    public void unknownDocumentFieldsSurviveAChange() {
        storage.json = "{\"schema_version\": 1, \"folders\": [], \"device\": \"phone\"}";
        open().add("work");
        final JsonObject json = JsonParser.parseString(storage.json).getAsJsonObject();
        assertEquals("phone", json.get("device").getAsString());
        assertEquals(1, json.get("schema_version").getAsInt());
        assertEquals(1, json.getAsJsonArray("folders").size());
    }

    @Test
    public void newerSchemaIsKeptAndStillHides() {
        storage.json = "{\"schema_version\": 7, \"folders\": [{\"id\": \"x\", \"kdf\": {\"name\": \"argon2id\"}, \"peers\": [4]}, \"later\"]}";
        final PrivateFolderStore newer = open();
        assertEquals(setOf(4), newer.hiddenPeers());
        newer.add("work");
        final JsonObject json = JsonParser.parseString(storage.json).getAsJsonObject();
        assertEquals(7, json.get("schema_version").getAsInt());
        assertEquals(3, json.getAsJsonArray("folders").size());
        assertEquals(setOf(4), open().hiddenPeers());
    }

    @Test
    public void damagedDataIsKeptUntilTheUserChangesSomething() {
        storage.json = "{oops";
        final PrivateFolderStore damaged = open();
        assertTrue(damaged.isEmpty());
        assertNull(damaged.unlockOld(FIRST));
        damaged.addPeers("a", peers(1));
        assertEquals("{oops", storage.json);
        final String a = damaged.add("work");
        assertEquals(a, open().findByHandle("work").id);
    }

    @Test
    public void findsAFolderByItsId() {
        final String a = store.add("Work");
        assertEquals(a, store.findByHandle(" work ").id);
        assertNull(store.findByHandle("works"));
        assertNull(store.findByHandle(""));
        assertEquals("Work", open().findByHandle("work").handle);
    }

    @Test
    public void anIdIsUnique() {
        final String a = store.add("work");
        assertNull(store.add("WORK"));
        final String b = store.add("home");
        assertFalse(store.setHandle(b, "Work"));
        assertTrue("its own ID in another case", store.setHandle(a, "Work"));
        assertEquals("Work", store.folder(a).handle);
    }

    @Test
    public void thePhraseOfAnOldFolderIsNotAnId() {
        final String old = old(FIRST);
        assertNull(store.add(FIRST));
        assertTrue("the folder itself may take it", store.setHandle(old, FIRST));
    }

    @Test
    public void anIdEndsTheOldWayOfOpening() {
        final String a = old(FIRST);
        assertTrue(store.hasOldFolders());
        assertEquals(a, store.unlockOld(FIRST));
        assertTrue(store.setHandle(a, "work"));
        assertFalse(store.hasOldFolders());
        assertNull(store.unlockOld(FIRST));
        assertTrue(store.checkPhrase(a, FIRST));
    }

    @Test
    public void anOldFolderKeepsItsPhraseUntilItHasAnId() {
        final String a = old(FIRST);
        assertFalse(store.setPhrase(a, SECOND));
        assertFalse(store.removePhrase(a));
        assertEquals(a, store.unlockOld(FIRST));
    }

    @Test
    public void phraseIsOptional() {
        final String a = store.add("work");
        assertFalse(store.folder(a).hasPhrase());
        assertFalse(store.checkPhrase(a, "1234"));
        assertTrue(store.setPhrase(a, "1234"));
        assertTrue(store.checkPhrase(a, "1234"));
        assertFalse(store.checkPhrase(a, "4321"));
        assertTrue(store.removePhrase(a));
        assertFalse(store.folder(a).hasPhrase());
    }

    @Test
    public void listShowsOnlyListedFolders() {
        old(FIRST);
        final String a = store.add("work");
        final String b = store.add("home");
        assertEquals(Arrays.asList(a, b), ids(store.listed()));
        store.setListed(a, false);
        assertEquals(Collections.singletonList(b), ids(open().listed()));
        assertEquals("still opens by its ID", a, store.findByHandle("work").id);
    }

    @Test
    public void renamingTouchesOneFolderAndReportsOnce() {
        final String a = store.add("work");
        final String b = store.add("home");
        final int before = changes;
        store.setName(a, "Work");
        assertEquals("Work", open().folder(a).name);
        assertNull(store.folder(b).name);
        assertEquals(before + 1, changes);
    }

    @Test
    public void equalIdsFromSyncLoseNothing() {
        storage.json = "{\"folders\": [{\"id\": \"a\", \"handle\": \"work\", \"peers\": [1]},"
                + "{\"id\": \"b\", \"handle\": \"Work\", \"peers\": [2]}]}";
        final PrivateFolderStore synced = open();
        assertEquals("a", synced.findByHandle("work").id);
        assertEquals(setOf(1, 2), synced.hiddenPeers());
        assertTrue(synced.setHandle("b", "home"));
        assertEquals("b", synced.findByHandle("home").id);
    }

    @Test
    public void changesToAMissingFolderDoNothing() {
        store.setName(null, "x");
        store.setListed("missing", true);
        assertFalse(store.setHandle(null, "work"));
        assertFalse(store.setPhrase("missing", "1234"));
        assertFalse(store.checkPhrase(null, "1234"));
        assertFalse(store.removePhrase(null));
        assertNull(store.folder(null));
        assertEquals(0, changes);
    }

    @Test
    public void invalidIdsAndPhrasesAreRefused() {
        assertNull(store.add(" ab "));
        final String a = store.add("work");
        assertFalse("an ID can't be removed", store.setHandle(a, " "));
        assertFalse("nothing could open it", store.setPhrase(a, "123"));
        assertEquals("work", store.folder(a).handle);
        assertFalse(store.folder(a).hasPhrase());
    }

    @Test
    public void unreadablePhraseKeepsTheFolderLocked() {
        storage.json = "{\"folders\": [{\"id\": \"a\", \"kdf\": {\"name\": \"argon2id\"}, \"check\": \"x\", \"peers\": [1]}]}";
        final PrivateFolderStore newer = open();
        assertNull(newer.unlockOld(FIRST));
        assertFalse(newer.checkPhrase("a", FIRST));
        assertTrue(newer.folder("a").hasPhrase());
        assertEquals(setOf(1), newer.hiddenPeers());
    }

    @Test
    public void damagedOrLostDataComesBackFromTheCopy() {
        final String a = store.add("work");
        store.addPeers(a, peers(5));
        final String good = storage.json;
        for (String damaged : new String[]{"{oops", "", "[]", "{\"folders\": 5}", null}) {
            storage.json = damaged;
            final PrivateFolderStore restored = open();
            assertEquals(damaged, setOf(5), restored.hiddenPeers());
            assertEquals(damaged, a, restored.findByHandle("work").id);
            assertTrue(restored.wasRestored());
            assertEquals("the next start doesn't need the copy", good, storage.json);
        }
        assertFalse(open().wasRestored());
    }

    @Test
    public void damagedTextIsKeptAside() {
        storage.json = "{oops";
        storage.copy = "{oops too";
        final PrivateFolderStore damaged = open();
        assertFalse(damaged.wasRestored());
        damaged.add("work");
        assertEquals("{oops", storage.damaged);
        assertEquals("the copy follows the new data", storage.json, storage.copy);
    }

    @Test
    public void dataWrittenBeforeThereWasACopyGetsOne() {
        old(FIRST);
        assertEquals(storage.json, storage.copy);
        assertEquals("reading isn't a change", 0, changes);
    }

    @Test
    public void clearLeavesNothingBehind() {
        storage.json = "{oops";
        store = open();
        store.add("work");
        store.clear();
        assertNull(storage.json);
        assertNull(storage.copy);
        assertNull(storage.damaged);
        assertTrue(open().isEmpty());
    }

    /** Adds a folder made before IDs and opens the store again. Returns the id of the folder. */
    private String old(String phrase) {
        final PrivateFolder folder = PrivateFolder.create(null).withLock(PrivateFolder.Lock.of(phrase));
        final JsonObject document = storage.json == null ? new JsonObject() : JsonParser.parseString(storage.json).getAsJsonObject();
        if (!document.has("folders")) {
            document.add("folders", new JsonArray());
        }
        document.getAsJsonArray("folders").add(folder.toJson());
        storage.json = document.toString();
        store = open();
        return folder.id;
    }

    private PrivateFolderStore open() {
        return new PrivateFolderStore(storage, () -> changes++);
    }

    private static List<String> ids(List<PrivateFolder> folders) {
        final List<String> out = new ArrayList<>();
        for (PrivateFolder folder : folders) {
            out.add(folder.id);
        }
        return out;
    }

    private static List<Long> peers(long... ids) {
        final Long[] out = new Long[ids.length];
        for (int i = 0; i < ids.length; i++) {
            out[i] = ids[i];
        }
        return Arrays.asList(out);
    }

    private static Set<Long> setOf(long... ids) {
        return new HashSet<>(peers(ids));
    }

    private static final class MemoryStorage implements PrivateFolderStore.Storage {
        String json;
        String copy;
        String damaged;
        int writes;

        @Override
        public String read() {
            return json;
        }

        @Override
        public void write(String value) {
            json = value;
            writes++;
        }

        @Override
        public String readCopy() {
            return copy;
        }

        @Override
        public void writeCopy(String value) {
            copy = value;
        }

        @Override
        public void keepDamaged(String value) {
            damaged = value;
        }
    }
}
