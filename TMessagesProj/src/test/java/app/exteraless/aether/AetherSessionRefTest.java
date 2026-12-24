package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public class AetherSessionRefTest {

    /** Computed with sha256sum. */
    @Test
    public void isTheStartOfAHash() {
        assertEquals("796e2bd44ca576ed", AetherSessionRef.of(1, 1764633600, 4));
        assertEquals("762031e52f070337", AetherSessionRef.of(2, 1764633600, 4));
    }

    @Test
    public void dependsOnEveryPart() {
        String ref = AetherSessionRef.of(1, 1764633600, 4);
        assertNotEquals(ref, AetherSessionRef.of(1, 1764633601, 4));
        assertNotEquals(ref, AetherSessionRef.of(1, 1764633600, 5));
    }
}
