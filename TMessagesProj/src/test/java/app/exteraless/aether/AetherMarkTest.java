package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static app.exteraless.aether.AetherMark.ACCENT;
import static app.exteraless.aether.AetherMark.GRAY;
import static app.exteraless.aether.AetherMark.OWN;
import static app.exteraless.aether.AetherMark.RED;
import static app.exteraless.aether.AetherMark.UNSET;
import static app.exteraless.aether.AetherMark.resolve;

import org.junit.Test;

public class AetherMarkTest {

    private static final int GREEN = 0xFF00FF00;

    @Test
    public void isAccentUntilSomebodyChooses() {
        assertEquals(ACCENT, resolve(UNSET, 0));
    }

    @Test
    public void keepsAColorPickedBefore() {
        assertEquals(OWN, resolve(UNSET, GREEN));
    }

    @Test
    public void aSwatchWinsOverTheOldColor() {
        assertEquals(RED, resolve(RED, GREEN));
        assertEquals(GRAY, resolve(GRAY, GREEN));
        assertEquals(ACCENT, resolve(ACCENT, GREEN));
    }

    @Test
    public void ownWithoutAColorIsAccent() {
        assertEquals(OWN, resolve(OWN, GREEN));
        assertEquals(ACCENT, resolve(OWN, 0));
    }

    /** A backup of a newer mauve. */
    @Test
    public void anUnknownChoiceIsNoChoice() {
        assertEquals(ACCENT, resolve(9, 0));
        assertEquals(OWN, resolve(9, GREEN));
    }
}
