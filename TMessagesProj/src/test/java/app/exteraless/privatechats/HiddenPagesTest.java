package app.exteraless.privatechats;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HiddenPagesTest {

    private final HiddenPages pages = new HiddenPages();

    @Test
    public void onlyPagesWithNothingToShowAreSkipped() {
        assertTrue(pages.shouldSkip(20, 0));
        assertFalse(pages.shouldSkip(20, 1));
        assertFalse("the search is over", pages.shouldSkip(0, 0));
    }

    @Test
    public void stopsAfterManyHiddenPagesInARow() {
        for (int i = 0; i < HiddenPages.MAX_IN_A_ROW; i++) {
            assertTrue(pages.shouldSkip(20, 0));
        }
        assertFalse(pages.shouldSkip(20, 0));
        assertTrue("the user scrolled for more", pages.shouldSkip(20, 0));
    }

    @Test
    public void aVisibleMessageRestartsTheCount() {
        for (int i = 0; i < HiddenPages.MAX_IN_A_ROW; i++) {
            pages.shouldSkip(20, 0);
        }
        pages.shouldSkip(20, 5);
        assertTrue(pages.shouldSkip(20, 0));
    }
}
