package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class KeyringSettingsTest {

    private static final long ANNA = 1, BORIS = 7_000_000_000L;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private File file;

    @Before
    public void makeFile() {
        file = new File(folder.getRoot(), "state.json");
    }

    @Test
    public void hasTheDefaultsOfTheSpec() {
        assertDefaults(open());
    }

    @Test
    public void aSavedPhraseIsANewStart() {
        KeyringSettings settings = open();
        settings.setMode(ANNA, KeyringMode.AUTOMATIC);
        settings.setRejected(ANNA, 1);
        settings.setOffers(ANNA, false);
        settings.setLost(true);
        settings.setSaved(ANNA, null);
        settings.setSaved(BORIS, KeyringMode.OFF);
        for (KeyringSettings each : new KeyringSettings[]{settings, open()}) {
            assertEquals(KeyringMode.AUTOMATIC, each.mode(ANNA));
            assertEquals(0, each.rejectedAt(ANNA));
            assertTrue(each.offers(ANNA));
            assertFalse(each.isLost());
            assertEquals(KeyringMode.OFF, each.mode(BORIS));
        }
    }

    @Test
    public void aTryThatCannotBeSavedIsAnError() throws IOException {
        // A file in the place of the directory
        File blocked = new File(folder.newFile("blocked"), "state.json");
        KeyringSettings settings = new KeyringSettings(new KeyringFile(blocked));
        assertThrows(java.io.UncheckedIOException.class, () -> settings.setPasswords(1, 0));
        assertEquals(1, settings.wrongPasswords());
    }

    @Test
    public void remembersEverything() {
        KeyringSettings settings = open();
        settings.setMode(ANNA, KeyringMode.AUTOMATIC);
        settings.setMode(BORIS, KeyringMode.OFF);
        settings.setPaused(true);
        settings.setConfirm(KeyringConfirm.UNTIL_RESTART);
        settings.setOffers(BORIS, false);
        settings.setRejected(BORIS, 1_798_000_000_000L);
        settings.setLost(true);
        settings.setPasswords(6, 60_000);
        for (KeyringSettings each : new KeyringSettings[]{settings, open()}) {
            assertEquals(KeyringMode.AUTOMATIC, each.mode(ANNA));
            assertEquals(KeyringMode.OFF, each.mode(BORIS));
            assertTrue(each.isPaused());
            assertEquals(KeyringConfirm.UNTIL_RESTART, each.confirm());
            assertTrue(each.offers(ANNA));
            assertFalse(each.offers(BORIS));
            assertEquals(0, each.rejectedAt(ANNA));
            assertEquals(1_798_000_000_000L, each.rejectedAt(BORIS));
            assertTrue(each.isLost());
            assertEquals(6, each.wrongPasswords());
            assertEquals(60_000, each.passwordWait());
        }
    }

    @Test
    public void anUnknownNameIsTheDefault() throws IOException {
        put("{\"paused\":true,\"confirm\":\"WEEK\",\"accounts\":{\"1\":{\"mode\":\"SMART\",\"rejectedAt\":5}}}");
        KeyringSettings settings = open();
        assertEquals(KeyringConfirm.EVERY_TIME, settings.confirm());
        assertEquals(KeyringMode.ASK, settings.mode(ANNA));
        assertTrue(settings.isPaused());
        assertEquals(5, settings.rejectedAt(ANNA));
    }

    @Test
    public void aBrokenFileMeansDefaultsAndAsking() throws IOException {
        for (String content : new String[]{"", "{\"confirm\":\"HOUR\",\"accounts\":{\"1\":{\"mode\":\"AUTOM", "[]",
                "{\"confirm\":[],\"paused\":{},\"lost\":null,\"wrongPasswords\":\"many\",\"accounts\":[]}",
                "{\"accounts\":{\"1\":{\"mode\":{},\"offers\":[],\"rejectedAt\":\"then\"}}}",
                "{\"accounts\":{\"1\":5,\"someone\":{\"mode\":\"AUTOMATIC\"}}}"}) {
            put(content);
            assertDefaults(open());
        }
        open().setPaused(true);
        assertTrue(open().isPaused());
    }

    @Test
    public void forgettingTouchesOneAccount() {
        KeyringSettings settings = open();
        for (long userId : new long[]{ANNA, BORIS}) {
            settings.setMode(userId, KeyringMode.AUTOMATIC);
            settings.setOffers(userId, false);
            settings.setRejected(userId, 5);
        }
        settings.setPaused(true);
        settings.forget(ANNA);
        for (KeyringSettings each : new KeyringSettings[]{settings, open()}) {
            assertEquals(KeyringMode.ASK, each.mode(ANNA));
            assertTrue(each.offers(ANNA));
            assertEquals(0, each.rejectedAt(ANNA));
            assertEquals(KeyringMode.AUTOMATIC, each.mode(BORIS));
            assertFalse(each.offers(BORIS));
            assertEquals(5, each.rejectedAt(BORIS));
            assertTrue(each.isPaused());
        }
    }

    @Test
    public void clearLeavesNothing() {
        KeyringSettings settings = open();
        settings.setMode(ANNA, KeyringMode.AUTOMATIC);
        settings.setOffers(ANNA, false);
        settings.setRejected(ANNA, 5);
        settings.setPaused(true);
        settings.setConfirm(KeyringConfirm.HOUR);
        settings.setLost(true);
        settings.setPasswords(6, 60_000);
        settings.clear();
        assertFalse(file.exists());
        assertDefaults(settings);
        assertDefaults(open());
    }

    @Test
    public void aFailedWriteKeepsTheValueInMemory() throws IOException {
        // A file where the directory should be
        put("text");
        KeyringSettings settings = new KeyringSettings(new KeyringFile(new File(file, "state.json")));
        settings.setPaused(true);
        settings.setMode(ANNA, KeyringMode.OFF);
        assertTrue(settings.isPaused());
        assertEquals(KeyringMode.OFF, settings.mode(ANNA));
    }

    private static void assertDefaults(KeyringSettings settings) {
        assertEquals(KeyringMode.ASK, settings.mode(ANNA));
        assertFalse(settings.isPaused());
        assertEquals(KeyringConfirm.EVERY_TIME, settings.confirm());
        assertTrue(settings.offers(ANNA));
        assertEquals(0, settings.rejectedAt(ANNA));
        assertFalse(settings.isLost());
        assertEquals(0, settings.wrongPasswords());
        assertEquals(0, settings.passwordWait());
    }

    private KeyringSettings open() {
        return new KeyringSettings(new KeyringFile(file));
    }

    private void put(String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
