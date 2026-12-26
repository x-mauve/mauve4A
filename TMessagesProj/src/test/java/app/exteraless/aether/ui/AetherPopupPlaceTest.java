package app.exteraless.aether.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AetherPopupPlaceTest {

    private static void assertPlace(boolean above, int maxHeight, int roomAbove, int roomBelow) {
        AetherPopupPlace place = AetherPopupPlace.of(600, 200, roomAbove, roomBelow);
        assertEquals(above, place.above);
        assertEquals(maxHeight, place.maxHeight);
    }

    @Test
    public void standsBelowWhenItFits() {
        assertPlace(false, 600, 800, 600);
        assertPlace(false, 600, 0, 700);
    }

    @Test
    public void takesTheSideWithMoreRoom() {
        assertPlace(true, 600, 700, 100);
        assertPlace(true, 450, 450, 400);
        assertPlace(false, 450, 400, 450);
    }

    /** A message as high as the screen. */
    @Test
    public void coversTheMessageWhenThereIsNoRoom() {
        assertPlace(true, 600, 150, 100);
        assertPlace(false, 600, -300, -200);
    }
}
