package app.exteraless.updater;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MauveVersionTest {

    @Test
    public void rendersSpecExamples() {
        assertEquals("Mauve 0.4.1", MauveVersion.displayName("0.4.1"));
        assertEquals("Mauve 0.4", MauveVersion.displayName("0.4.0"));
        assertEquals("Mauve 1.0", MauveVersion.displayName("1.0.0"));
        assertEquals("Mauve 0.4 Developer Preview 1", MauveVersion.displayName("0.4.0-preview.1"));
        assertEquals("Mauve 0.4 Developer Preview 2", MauveVersion.displayName("0.4.0-preview.2"));
        assertEquals("Mauve 0.6 Release Candidate 2", MauveVersion.displayName("0.6.0-rc.2"));
        assertEquals("Mauve 0.4.2 Developer Preview 1", MauveVersion.displayName("0.4.2-preview.1"));
    }

    @Test
    public void unparseableFallsBackToRaw() {
        assertEquals("Mauve nightly", MauveVersion.displayName("nightly"));
    }

    @Test
    public void findsVersionInsideTagsAndNames() {
        assertEquals("0.5.1-rc.1", MauveVersion.parse("v0.5.1-rc.1").tag());
        assertEquals("0.5.0", MauveVersion.parse("mauve v0.5.0 release").tag());
        assertEquals("Mauve 0.5", MauveVersion.parse("0.5.0+abc1234").displayName());
    }

    @Test
    public void ordersPreviewBeforeRcBeforeFinal() {
        MauveVersion preview = MauveVersion.parse("0.5.0-preview.2");
        MauveVersion rc = MauveVersion.parse("0.5.0-rc.1");
        MauveVersion fin = MauveVersion.parse("0.5.0");
        MauveVersion next = MauveVersion.parse("0.5.1-preview.1");
        assertTrue(preview.compareTo(rc) < 0);
        assertTrue(rc.compareTo(fin) < 0);
        assertTrue(fin.compareTo(next) < 0);
        assertTrue(next.compareTo(preview) > 0);
        assertEquals(0, fin.compareTo(MauveVersion.parse("v0.5.0")));
    }

    @Test
    public void parseNullAndGarbage() {
        assertNull(MauveVersion.parse(null));
        assertNull(MauveVersion.parse("abc"));
        assertEquals("0.5.0", MauveVersion.parseFirst(null, "x", "0.5.0").tag());
    }
}
