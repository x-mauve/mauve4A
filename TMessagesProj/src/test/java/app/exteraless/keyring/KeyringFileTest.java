package app.exteraless.keyring;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.google.gson.JsonObject;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class KeyringFileTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private File directory;
    private KeyringFile file;

    @Before
    public void makeFile() {
        directory = folder.getRoot();
        file = new KeyringFile(new File(directory, "vault.json"));
    }

    @Test
    public void readsWhatWasWritten() throws IOException {
        file.write(data("first — ё"), null);
        assertEquals(data("first — ё"), file.read());
        file.write(data("second"), null);
        assertEquals(data("second"), file.read());
    }

    @Test
    public void isNullBeforeTheFirstWrite() throws IOException {
        assertNull(file.read());
    }

    @Test
    public void checksWhatIsOnTheDisk() throws IOException {
        JsonObject[] seen = new JsonObject[1];
        file.write(data("first"), written -> seen[0] = written);
        assertEquals(data("first"), seen[0]);
    }

    @Test
    public void aFailedCheckKeepsTheOldFile() throws IOException {
        file.write(data("old"), null);
        assertThrows(IOException.class, () -> file.write(data("new"), written -> {
            throw new Exception("no");
        }));
        assertEquals(data("old"), file.read());
        assertArrayEquals(new String[]{"vault.json"}, directory.list());
    }

    @Test
    public void aLeftTemporaryFileIsIgnored() throws IOException {
        put("vault.json.tmp", "{\"half");
        assertNull(file.read());
        file.write(data("old"), null);
        put("vault.json.tmp", "{\"half");
        assertEquals(data("old"), file.read());
        file.write(data("new"), null);
        assertEquals(data("new"), file.read());
    }

    @Test
    public void aBrokenFileIsAnIOException() throws IOException {
        for (String content : new String[]{"", "{\"half", "[1]", "text", "{} {}"}) {
            put("vault.json", content);
            assertThrows(content, IOException.class, file::read);
        }
    }

    @Test
    public void makesItsDirectory() throws IOException {
        KeyringFile nested = new KeyringFile(new File(directory, "keyring/vault.json"));
        nested.write(data("first"), null);
        assertEquals(data("first"), nested.read());
    }

    @Test
    public void deleteLeavesNothing() throws IOException {
        file.write(data("old"), null);
        put("vault.json.tmp", "{\"half");
        file.delete();
        assertNull(file.read());
        assertArrayEquals(new String[0], directory.list());
    }

    private void put(String name, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(new File(directory, name))) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static JsonObject data(String value) {
        JsonObject data = new JsonObject();
        data.addProperty("value", value);
        return data;
    }
}
