package app.exteraless.keyring;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

import okio.ByteString;

public class KeyringVaultTest {

    private static final String PHRASE = "test phrase — ё";
    private static final String OTHER = "another test phrase";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final SecureRandom random = new SecureRandom();
    private final VaultKey key = VaultKey.random(random);
    private final VaultKey wrongKey = VaultKey.random(random);
    private File file;
    private KeyringVault vault;

    @Before
    public void makeVault() throws IOException {
        file = new File(folder.getRoot(), "vault.json");
        vault = open();
        assertFalse(vault.exists());
        assertEquals(KeyringProtection.NONE, vault.protection());
        vault.create(key, KeyringProtection.SCREEN_LOCK, wrapped("first"));
    }

    @Test
    public void returnsWhatWasPut() throws Exception {
        put(1, PHRASE);
        put(2, OTHER);
        assertEquals(PHRASE, get(vault, 1));
        assertEquals(OTHER, get(vault, 2));
        assertNull(vault.get(key, 3));
        put(1, OTHER);
        assertEquals(OTHER, get(vault, 1));
        assertEquals(Set.of(1L, 2L), vault.users());
    }

    @Test
    public void survivesReopening() throws Exception {
        put(1, PHRASE);
        KeyringVault reopened = open();
        assertTrue(reopened.exists());
        assertFalse(reopened.wasBroken());
        assertEquals(KeyringProtection.SCREEN_LOCK, reopened.protection());
        assertEquals("first", reopened.wrapped().get("alias").getAsString());
        assertEquals(PHRASE, get(reopened, 1));
    }

    @Test
    public void theFileHoldsNoPhrase() throws Exception {
        put(1, OTHER);
        assertFalse(content().contains(OTHER));
        assertFalse(content().contains(ByteString.encodeUtf8(OTHER).base64()));
    }

    @Test
    public void whatALockWroteIsACopy() {
        vault.wrapped().addProperty("alias", "changed");
        assertEquals("first", vault.wrapped().get("alias").getAsString());
    }

    @Test
    public void aWrongKeyOpensNothing() throws Exception {
        put(1, PHRASE);
        assertNull(assertThrows(VaultException.class, () -> vault.get(wrongKey, 1)).getMessage());
    }

    @Test
    public void aWrongKeyWritesNothing() throws Exception {
        put(1, PHRASE);
        String before = content();
        try (KeyringPhrase phrase = KeyringPhrase.of(OTHER)) {
            assertThrows(VaultException.class, () -> vault.put(wrongKey, 1, phrase));
            assertThrows(VaultException.class, () -> vault.put(wrongKey, 2, phrase));
        }
        assertThrows(VaultException.class,
                () -> vault.rewrap(wrongKey, KeyringProtection.MASTER_PASSWORD, wrapped("second")));
        assertEquals(before, content());
        assertEquals(KeyringProtection.SCREEN_LOCK, vault.protection());
        assertEquals(PHRASE, get(vault, 1));
    }

    @Test
    public void anExistingVaultIsntReplaced() throws Exception {
        put(1, PHRASE);
        assertThrows(IllegalStateException.class,
                () -> vault.create(wrongKey, KeyringProtection.SCREEN_LOCK, wrapped("second")));
        assertEquals(PHRASE, get(open(), 1));
    }

    @Test
    public void swappedRecordsDontOpen() throws Exception {
        put(1, PHRASE);
        put(2, OTHER);
        JsonObject data = new KeyringFile(file).read();
        JsonObject phrases = data.getAsJsonObject("phrases");
        JsonObject first = phrases.getAsJsonObject("1");
        phrases.add("1", phrases.get("2"));
        phrases.add("2", first);
        new KeyringFile(file).write(data, null);
        KeyringVault swapped = open();
        assertThrows(VaultException.class, () -> swapped.get(key, 1));
        assertThrows(VaultException.class, () -> swapped.get(key, 2));
    }

    @Test
    public void aChangedByteDoesntOpen() throws Exception {
        byte[] secret = PHRASE.getBytes(StandardCharsets.UTF_8);
        JsonObject sealed = Sealed.seal(key.bytes(), secret, "test", random);
        assertArrayEquals(secret, Sealed.open(key.bytes(), sealed, "test"));
        assertThrows(VaultException.class, () -> Sealed.open(key.bytes(), sealed, "other"));
        for (String field : new String[]{"n", "d"}) {
            // The last 16 bytes of "d" are the tag
            int length = bytes(sealed, field).length;
            for (int i = 0; i < length; i++) {
                byte[] changed = bytes(sealed, field);
                changed[i] ^= 1;
                JsonObject broken = sealed.deepCopy();
                broken.addProperty(field, ByteString.of(changed).base64());
                assertThrows(field + i, VaultException.class, () -> Sealed.open(key.bytes(), broken, "test"));
            }
        }
    }

    @Test
    public void aRecordOfAnotherShapeDoesntOpen() {
        for (String json : new String[]{"{}", "{\"n\":1,\"d\":2}", "{\"n\":null,\"d\":null}", "{\"n\":[],\"d\":{}}",
                "{\"n\":\"!\",\"d\":\"!\"}", "{\"n\":\"\",\"d\":\"\"}", "{\"n\":\"AAAAAAAAAAAAAAAA\",\"d\":\"AAAA\"}"}) {
            JsonObject sealed = JsonParser.parseString(json).getAsJsonObject();
            assertThrows(json, VaultException.class, () -> Sealed.open(key.bytes(), sealed, "test"));
        }
        assertThrows(VaultException.class, () -> Sealed.open(key.bytes(), null, "test"));
    }

    @Test
    public void everyWriteHasItsOwnNonce() throws Exception {
        Set<String> nonces = new HashSet<>();
        Set<String> data = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            put(1, PHRASE);
            JsonObject record = new KeyringFile(file).read().getAsJsonObject("phrases").getAsJsonObject("1");
            assertEquals(12, bytes(record, "n").length);
            nonces.add(record.get("n").getAsString());
            data.add(record.get("d").getAsString());
        }
        assertEquals(50, nonces.size());
        assertEquals(50, data.size());
    }

    @Test
    public void rewrapKeepsThePhrases() throws Exception {
        put(1, PHRASE);
        put(2, OTHER);
        vault.rewrap(key, KeyringProtection.MASTER_PASSWORD, wrapped("second"));
        for (KeyringVault each : new KeyringVault[]{vault, open()}) {
            assertEquals(KeyringProtection.MASTER_PASSWORD, each.protection());
            assertEquals("second", each.wrapped().get("alias").getAsString());
            assertEquals(PHRASE, get(each, 1));
            assertEquals(OTHER, get(each, 2));
        }
    }

    @Test
    public void aFailedWriteKeepsTheOldProtection() throws Exception {
        put(1, PHRASE);
        blockWriting();
        assertThrows(IOException.class,
                () -> vault.rewrap(key, KeyringProtection.MASTER_PASSWORD, wrapped("second")));
        assertThrows(IOException.class, () -> put(1, OTHER));
        assertThrows(IOException.class, () -> vault.remove(1));
        for (KeyringVault each : new KeyringVault[]{vault, open()}) {
            assertEquals(KeyringProtection.SCREEN_LOCK, each.protection());
            assertEquals("first", each.wrapped().get("alias").getAsString());
            assertEquals(PHRASE, get(each, 1));
        }
    }

    @Test
    public void removingLeavesTheRest() throws Exception {
        put(1, PHRASE);
        put(2, OTHER);
        vault.remove(1);
        vault.remove(3);
        for (KeyringVault each : new KeyringVault[]{vault, open()}) {
            assertNull(each.get(key, 1));
            assertEquals(OTHER, get(each, 2));
            assertEquals(Set.of(2L), each.users());
        }
    }

    @Test
    public void deletingLeavesNoVault() throws Exception {
        put(1, PHRASE);
        vault.delete();
        for (KeyringVault each : new KeyringVault[]{vault, open()}) {
            assertFalse(each.exists());
            assertFalse(each.wasBroken());
            assertEquals(Set.of(), each.users());
            assertNull(each.wrapped());
            assertNull(each.get(key, 1));
        }
    }

    @Test
    public void aBrokenFileIsNoVault() throws Exception {
        String whole = content();
        for (String broken : new String[]{"", "{\"half", "{}", "{\"v\":1}", "{\"v\":\"x\"}", "{\"v\":[]}",
                whole.replace("\"screen\"", "\"other\""), whole.replace("\"phrases\":{}", "\"phrases\":[]"),
                whole.replace("\"phrases\":{}", "\"phrases\":{\"me\":{}}")}) {
            isNoVault(broken);
        }
        KeyringVault again = open();
        again.create(key, KeyringProtection.SCREEN_LOCK, wrapped("second"));
        assertTrue(again.exists());
        assertFalse(again.wasBroken());
        assertFalse(open().wasBroken());
    }

    @Test
    public void aNewerVersionIsNoVault() throws Exception {
        isNoVault(content().replace("\"v\":1", "\"v\":2"));
    }

    @Test
    public void aKeyIsWipedAndHas32Bytes() {
        assertThrows(IllegalArgumentException.class, () -> VaultKey.of(new byte[16]));
        VaultKey one = VaultKey.random(random);
        byte[] bytes = one.bytes();
        VaultKey copy = one.copy();
        assertArrayEquals(bytes, copy.bytes());
        one.close();
        one.close();
        assertArrayEquals(new byte[32], bytes);
        assertThrows(IllegalStateException.class, one::bytes);
        assertThrows(IllegalStateException.class, one::copy);
        assertEquals(32, copy.bytes().length);
    }

    private void isNoVault(String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        KeyringVault broken = open();
        assertFalse(content, broken.exists());
        assertTrue(content, broken.wasBroken());
        assertEquals(KeyringProtection.NONE, broken.protection());
        assertEquals(Set.of(), broken.users());
    }

    /** A directory that isn't empty stands where the temporary file goes. */
    private void blockWriting() throws IOException {
        File temporary = new File(file.getPath() + ".tmp");
        assertTrue(temporary.mkdir());
        assertTrue(new File(temporary, "something").createNewFile());
    }

    private KeyringVault open() {
        return new KeyringVault(new KeyringFile(file), random);
    }

    private void put(long userId, String text) throws Exception {
        try (KeyringPhrase phrase = KeyringPhrase.of(text)) {
            vault.put(key, userId, phrase);
        }
    }

    private String get(KeyringVault from, long userId) throws VaultException {
        try (KeyringPhrase phrase = from.get(key, userId)) {
            return phrase.toText();
        }
    }

    private String content() throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(JsonObject sealed, String field) {
        return ByteString.decodeBase64(sealed.get(field).getAsString()).toByteArray();
    }

    private static JsonObject wrapped(String alias) {
        JsonObject wrapped = new JsonObject();
        wrapped.addProperty("alias", alias);
        return wrapped;
    }
}
