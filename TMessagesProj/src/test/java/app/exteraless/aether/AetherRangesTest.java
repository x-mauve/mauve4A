package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static app.exteraless.aether.AetherRanges.OPEN;
import static app.exteraless.aether.AetherRanges.add;
import static app.exteraless.aether.AetherRanges.holes;
import static app.exteraless.aether.AetherRanges.portion;

import org.junit.Test;

import java.util.List;

import app.exteraless.aether.AetherRanges.Range;

public class AetherRangesTest {

    @Test
    public void asksOnlyForWhatIsMissing() {
        List<Range> covered = List.of(new Range(10, 20), new Range(40, 50));
        assertEquals(List.of(new Range(51, 60), new Range(21, 39), new Range(5, 9)), holes(covered, 5, 60));
        assertEquals(List.of(), holes(covered, 12, 18));
        assertEquals(List.of(new Range(1, 9)), holes(List.of(new Range(10, OPEN)), 1, OPEN));
    }

    @Test
    public void asksForEverythingWhenNothingIsCovered() {
        assertEquals(List.of(new Range(1, OPEN)), holes(List.of(), 1, OPEN));
        assertEquals(List.of(new Range(OPEN, OPEN)), holes(List.of(), OPEN, OPEN));
    }

    @Test
    public void asksForNothingAboveAnOpenRange() {
        assertEquals(List.of(), holes(List.of(new Range(10, OPEN)), 10, OPEN));
        assertEquals(List.of(), holes(List.of(new Range(10, OPEN)), OPEN, OPEN));
        assertEquals(List.of(new Range(21, OPEN)), holes(List.of(new Range(10, 20)), 15, OPEN));
        assertEquals(List.of(new Range(OPEN, OPEN)), holes(List.of(new Range(10, OPEN - 1)), 15, OPEN));
    }

    @Test
    public void theOrderOfTheCoveredRangesDoesNotMatter() {
        List<Range> covered = List.of(new Range(40, 50), new Range(10, 20), new Range(15, 30));
        assertEquals(List.of(new Range(51, 60), new Range(31, 39), new Range(5, 9)), holes(covered, 5, 60));
    }

    @Test
    public void mergesNeighbors() {
        assertEquals(List.of(new Range(1, 30)), add(List.of(new Range(1, 10), new Range(21, 30)), new Range(11, 20)));
        assertEquals(List.of(new Range(1, OPEN)), add(List.of(new Range(5, OPEN)), new Range(1, 4)));
        assertEquals(List.of(new Range(1, 2), new Range(4, 5)), add(List.of(new Range(1, 2)), new Range(4, 5)));
    }

    @Test
    public void mergesWhatOverlaps() {
        assertEquals(List.of(new Range(1, 30)), add(List.of(new Range(1, 10), new Range(12, 14), new Range(20, 30)), new Range(5, 25)));
        assertEquals(List.of(new Range(1, 30)), add(List.of(new Range(1, 30)), new Range(5, 6)));
    }

    @Test
    public void anOpenRangeTakesInWhatIsAboveIt() {
        assertEquals(List.of(new Range(5, OPEN)), add(List.of(new Range(5, OPEN)), new Range(10, 20)));
        assertEquals(List.of(new Range(5, OPEN)), add(List.of(new Range(5, OPEN)), new Range(OPEN, OPEN)));
        assertEquals(List.of(new Range(5, OPEN)), add(List.of(new Range(5, 9), new Range(20, 30)), new Range(10, OPEN)));
    }

    @Test
    public void opensAtTheBottom() {
        // Messages deleted after the newest live one have greater ids
        assertEquals(new Range(100, OPEN), portion(100, 200, 0, 0, false, true));
    }

    @Test
    public void joinsWhatIsAlreadyOnTheScreen() {
        assertEquals(new Range(50, 99), portion(50, 95, 100, 200, false, false));    // scrolled up
        assertEquals(new Range(201, 260), portion(205, 260, 100, 200, false, false)); // scrolled down
    }

    @Test
    public void goesToTheVeryStart() {
        assertEquals(new Range(1, 99), portion(50, 95, 100, 200, true, false));
        assertEquals(new Range(1, 99), portion(0, 0, 100, 200, true, false));
    }

    @Test
    public void goesToTheVeryEnd() {
        assertEquals(new Range(201, OPEN), portion(205, 260, 100, 200, false, true));
        assertEquals(new Range(201, OPEN), portion(0, 0, 100, 200, false, true));
    }

    /** The chat remembers that it reached an end, also while it goes the other way. */
    @Test
    public void theOtherEndDoesNotStretchThePortion() {
        assertEquals(new Range(50, 99), portion(50, 95, 100, 200, false, true));
        assertEquals(new Range(201, 260), portion(205, 260, 100, 200, true, false));
    }

    @Test
    public void aReloadedScreenReachesItsEnds() {
        assertEquals(new Range(100, OPEN), portion(100, 200, 100, 200, false, true));
        assertEquals(new Range(1, 200), portion(100, 200, 100, 200, true, false));
        assertEquals(new Range(90, 210), portion(90, 210, 100, 200, false, false));
    }

    @Test
    public void aPortionInsideTheScreenStandsForItself() {
        assertEquals(new Range(100, 150), portion(100, 150, 100, 200, false, false));
        assertEquals(new Range(1, 150), portion(100, 150, 100, 200, true, true));
        assertEquals(new Range(150, OPEN), portion(150, 200, 100, 200, true, true));
    }

    @Test
    public void anEmptyChatIsOneRange() {
        assertEquals(new Range(1, OPEN), portion(0, 0, 0, 0, true, true));
    }

    @Test
    public void nothingIsKnownFromAnEmptyPortion() {
        assertNull(portion(0, 0, 0, 0, false, true));
        assertNull(portion(0, 0, 0, 0, true, false));
        assertNull(portion(0, 0, 100, 200, false, false));
    }

    @Test
    public void thereIsNothingBeyondTheEdges() {
        assertNull(portion(0, 0, 1, 200, true, false));
        assertNull(portion(0, 0, 100, OPEN, false, true));
    }
}
