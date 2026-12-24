package app.exteraless.privatechats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FolderTextTest {

    @Test
    public void idsAreComparedLikeKeyboardsTypeThem() {
        assertTrue(FolderText.same("work", " Work "));
        assertTrue(FolderText.same("мой чай", "Мои\u0306 чаи\u0306"));
        assertFalse(FolderText.same("work", "works"));
        assertFalse(FolderText.same(null, null));
    }

    @Test
    public void keepsTheCaseItWasTypedIn() {
        assertEquals("Work 2", FolderText.clean("  Work 2\u00a0"));
        assertEquals("", FolderText.clean(null));
    }

    @Test
    public void idHas3To32Characters() {
        assertFalse(FolderText.isId(" ab "));
        assertTrue(FolderText.isId("abc"));
        assertTrue(FolderText.isId("😀😀😀"));
        assertTrue(FolderText.isId("a".repeat(32)));
        assertFalse(FolderText.isId("a".repeat(33)));
        assertFalse(FolderText.isId(null));
    }

    @Test
    public void nameCanBeEmpty() {
        assertTrue(FolderText.isName("  "));
        assertFalse(FolderText.isName("a".repeat(33)));
    }
}
