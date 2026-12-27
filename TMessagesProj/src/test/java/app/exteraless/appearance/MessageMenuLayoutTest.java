package app.exteraless.appearance;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MessageMenuLayoutTest {

    private static MessageMenuLayout create(int menuHeight, int messageTop, int messageBottom) {
        return MessageMenuLayout.create(0, 1000, menuHeight, messageTop, messageBottom, 100, 200, 150);
    }

    @Test
    public void messageStaysWhenThereIsRoomAbove() {
        MessageMenuLayout layout = create(400, 600, 700);
        assertEquals(200, layout.popupY);
        assertEquals(0f, layout.getOffset(1f), 0f);
        assertEquals(0, layout.scrollRange);
    }

    @Test
    public void messageMovesDownFromUnderTheMenu() {
        MessageMenuLayout layout = create(400, 150, 250);
        assertEquals(0, layout.popupY);
        assertEquals(250f, layout.getOffset(1f), 0f);
        assertEquals(125f, layout.getOffset(.5f), 0f);
    }

    @Test
    public void messageMovesUpFromUnderTheInput() {
        MessageMenuLayout layout = create(400, 900, 1100);
        assertEquals(400, layout.popupY);
        assertEquals(-100f, layout.getOffset(1f), 0f);
        assertEquals(0, layout.scrollRange);
    }

    @Test
    public void longMessageScrollsToItsEnd() {
        MessageMenuLayout layout = create(400, 200, 1700);
        assertEquals(400, layout.viewportTop);
        assertEquals(900, layout.scrollRange);
        assertEquals(200f, layout.getOffset(1f), 0f);
        assertTrue(layout.scrollBy(5000));
        assertEquals(1000f, 1700 + layout.getOffset(1f), 0f);
        assertFalse(layout.scrollBy(1));
        assertTrue(layout.scrollBy(-5000));
        assertEquals(0, layout.getScroll());
    }

    @Test
    public void messageCutByTheTopKeepsItsPosition() {
        MessageMenuLayout layout = create(400, -300, 1700);
        assertEquals(700, layout.getScroll());
        assertEquals(0f, layout.getOffset(1f), 0f);
    }

    @Test
    public void tallMenuLeavesRoomForTheMessage() {
        MessageMenuLayout layout = create(950, 200, 1700);
        assertEquals(850, layout.menuHeight);
        assertEquals(850, layout.viewportTop);
    }

    @Test
    public void nothingFitsOnALowScreen() {
        assertNull(MessageMenuLayout.create(0, 300, 400, 50, 250, 0, 200, 150));
    }
}
