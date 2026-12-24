package app.exteraless.chats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public class OldAttachmentsTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void erasesTheFolderWithEverythingInIt() throws IOException {
        File saved = folder.newFolder("mauve", "Saved Attachments");
        File nested = new File(saved, "nested");
        assertTrue(nested.mkdir());
        assertTrue(new File(saved, ".nomedia").createNewFile());
        assertTrue(new File(saved, "voice.ogg").createNewFile());
        assertTrue(new File(nested, "photo.jpg").createNewFile());
        assertTrue(OldAttachments.erase(saved));
        assertFalse(saved.exists());
    }

    @Test
    public void leavesWhatIsNextToIt() throws IOException {
        File parent = folder.newFolder("mauve");
        File kept = new File(parent, "photo.jpg");
        assertTrue(kept.createNewFile());
        File saved = new File(parent, "Saved Attachments");
        assertTrue(saved.mkdir());
        assertTrue(OldAttachments.erase(saved));
        assertTrue(kept.exists());
    }

    @Test
    public void doesNotFollowASymbolicLink() throws IOException {
        File parent = folder.newFolder("mauve");
        File sibling = new File(parent, "Pictures");
        assertTrue(sibling.mkdir());
        File kept = new File(sibling, "photo.jpg");
        assertTrue(kept.createNewFile());
        File saved = new File(parent, "Saved Attachments");
        assertTrue(saved.mkdir());
        Files.createSymbolicLink(new File(saved, "link").toPath(), sibling.toPath());
        assertTrue(OldAttachments.erase(saved));
        assertFalse(saved.exists());
        assertTrue(kept.exists());
    }

    @Test
    public void doesNotFollowTheFolderItselfWhenItIsALink() throws IOException {
        File parent = folder.newFolder("mauve");
        File sibling = new File(parent, "Pictures");
        assertTrue(sibling.mkdir());
        File kept = new File(sibling, "photo.jpg");
        assertTrue(kept.createNewFile());
        File saved = new File(parent, "Saved Attachments");
        Files.createSymbolicLink(saved.toPath(), sibling.toPath());
        assertTrue(OldAttachments.erase(saved));
        assertFalse(Files.isSymbolicLink(saved.toPath()));
        assertTrue(kept.exists());
    }

    @Test
    public void nothingToEraseCountsAsDone() {
        assertTrue(OldAttachments.erase(new File(folder.getRoot(), "Saved Attachments")));
        assertEquals(0, folder.getRoot().list().length);
    }
}
