package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import app.exteraless.keyring.KeyringEntry.Result;
import app.exteraless.keyring.KeyringEntry.Way;

public class KeyringHistoryTest {

    private static final long ANNA = 1, BORIS = 7_000_000_000L;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private File file;
    private KeyringHistory history;

    @Before
    public void makeHistory() {
        file = new File(folder.getRoot(), "history.json");
        history = open();
    }

    @Test
    public void newestFirst() {
        long first = history.add(ANNA, 10, Way.AUTOMATIC, Result.ENTERED);
        long second = history.add(BORIS, 20, Way.PILL, Result.DECLINED);
        List<KeyringEntry> expected = List.of(
                new KeyringEntry(second, BORIS, 20, Way.PILL, Result.DECLINED),
                new KeyringEntry(first, ANNA, 10, Way.AUTOMATIC, Result.ENTERED));
        assertEquals(expected, history.all());
        assertEquals(expected, open().all());
    }

    @Test
    public void keepsTheLast200() {
        for (int i = 1; i <= KeyringHistory.LIMIT + 5; i++) {
            history.add(ANNA, i, Way.ASKED, Result.ENTERED);
        }
        for (KeyringHistory each : new KeyringHistory[]{history, open()}) {
            assertEquals(200, each.all().size());
            assertEquals(205, each.all().get(0).time());
            assertEquals(6, each.all().get(199).time());
        }
    }

    @Test
    public void changesTheResultOfALine() {
        long first = history.add(ANNA, 10, Way.ASKED, Result.ENTERED);
        history.add(ANNA, 20, Way.PILL, Result.ENTERED);
        history.change(first, Result.REJECTED);
        for (KeyringHistory each : new KeyringHistory[]{history, open()}) {
            assertEquals(Result.ENTERED, each.all().get(0).result());
            assertEquals(new KeyringEntry(first, ANNA, 10, Way.ASKED, Result.REJECTED), each.all().get(1));
        }
    }

    @Test
    public void aLineThatIsGoneCantBeChanged() {
        long gone = history.add(ANNA, 10, Way.ASKED, Result.ENTERED);
        history.clear();
        history.add(ANNA, 20, Way.ASKED, Result.ENTERED);
        history.change(gone, Result.REJECTED);
        assertEquals(1, history.all().size());
        assertEquals(Result.ENTERED, history.all().get(0).result());
    }

    @Test
    public void idsDontRepeatAfterReopening() {
        long first = history.add(ANNA, 10, Way.ASKED, Result.ENTERED);
        long second = open().add(ANNA, 20, Way.ASKED, Result.ENTERED);
        assertNotEquals(first, second);
        KeyringHistory reopened = open();
        reopened.forget(ANNA);
        long third = open().add(ANNA, 30, Way.ASKED, Result.ENTERED);
        assertTrue(third > second && second > first);
    }

    @Test
    public void lastIgnoresDeclinedLines() {
        assertEquals(0, history.last(0));
        history.add(ANNA, 10, Way.ASKED, Result.REJECTED);
        history.add(BORIS, 20, Way.ASKED, Result.SILENT);
        history.add(ANNA, 30, Way.ASKED, Result.DECLINED);
        assertEquals(10, history.last(ANNA));
        assertEquals(20, history.last(BORIS));
        assertEquals(20, history.last(0));
        assertEquals(0, history.last(5));
    }

    @Test
    public void forgetsOneAccount() {
        history.add(ANNA, 10, Way.ASKED, Result.ENTERED);
        history.add(BORIS, 20, Way.ASKED, Result.ENTERED);
        history.forget(ANNA);
        for (KeyringHistory each : new KeyringHistory[]{history, open()}) {
            assertEquals(1, each.all().size());
            assertEquals(BORIS, each.all().get(0).userId());
        }
    }

    @Test
    public void clearLeavesNoLines() {
        history.add(ANNA, 10, Way.ASKED, Result.ENTERED);
        history.clear();
        assertTrue(history.all().isEmpty());
        assertTrue(open().all().isEmpty());
    }

    @Test
    public void deleteTakesTheFileAndGoesOnCounting() {
        long first = history.add(ANNA, 10, Way.ASKED, Result.ENTERED);
        history.delete();
        assertTrue(history.all().isEmpty());
        assertFalse(file.exists());
        // An old id may still be waiting for its result
        assertTrue(history.add(ANNA, 20, Way.ASKED, Result.ENTERED) > first);
    }

    @Test
    public void aBrokenLineDoesntTakeTheRest() throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(("{\"next\":3,\"lines\":[{\"id\":1,\"userId\":1,\"time\":10,\"way\":\"ASKED\",\"result\":\"ENTERED\"},"
                    + "{\"id\":2,\"userId\":1,\"time\":20,\"way\":\"SMELL\",\"result\":\"ENTERED\"},7]}")
                    .getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(List.of(new KeyringEntry(1, ANNA, 10, Way.ASKED, Result.ENTERED)), open().all());
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("{\"next".getBytes(StandardCharsets.UTF_8));
        }
        assertTrue(open().all().isEmpty());
    }

    @Test
    public void aBrokenCounterDoesntRepeatIds() throws IOException {
        for (String next : new String[]{"", "\"next\":1,", "\"next\":\"x\","}) {
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(("{" + next + "\"lines\":[{\"id\":7,\"userId\":1,\"time\":10,\"way\":\"ASKED\","
                        + "\"result\":\"ENTERED\"}]}").getBytes(StandardCharsets.UTF_8));
            }
            assertEquals(8, open().add(ANNA, 20, Way.PILL, Result.ENTERED));
        }
    }

    private KeyringHistory open() {
        return new KeyringHistory(new KeyringFile(file));
    }
}
