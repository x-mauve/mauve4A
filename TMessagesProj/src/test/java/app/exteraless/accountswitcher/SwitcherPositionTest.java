package app.exteraless.accountswitcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SwitcherPositionTest {

    private static final float DELTA = 0.001f;

    @Test
    public void followsTheFinger() {
        assertEquals(2, SwitcherPosition.at(1, 36, 3), DELTA);
        assertEquals(0, SwitcherPosition.at(1, -36, 3), DELTA);
        assertEquals(0.5f, SwitcherPosition.at(0, 18, 3), DELTA);
    }

    @Test
    public void rubberBandsPastTheEnds() {
        final float top = SwitcherPosition.at(2, 3600, 3);
        assertTrue(top > 2 && top <= 2.25f);
        final float bottom = SwitcherPosition.at(0, -3600, 3);
        assertTrue(bottom >= -0.25f && bottom < 0);
    }

    @Test
    public void meetsTheEndsAtTheSpeedOfTheFinger() {
        final float before = SwitcherPosition.at(0, 72, 3) - SwitcherPosition.at(0, 71.9f, 3);
        final float after = SwitcherPosition.at(0, 72.1f, 3) - SwitcherPosition.at(0, 72, 3);
        assertEquals(before, after, before * 0.05f);
    }

    @Test
    public void pullsThePageWithoutAWall() {
        assertEquals(0, SwitcherPosition.pull(0, 0, 2), DELTA);
        assertEquals(0.5f, SwitcherPosition.pull(0, 36, 2), DELTA);
        assertEquals(-0.5f, SwitcherPosition.pull(1, -36, 2), DELTA);
        // goes on past the last account
        assertTrue(SwitcherPosition.pull(0, 144, 2) > SwitcherPosition.pull(0, 72, 2) + 0.1f);
        assertTrue(SwitcherPosition.pull(0, 3600, 2) < 1);
    }

    @Test
    public void pullsLessWhereThereIsNoAccount() {
        assertEquals(-0.2f, SwitcherPosition.pull(0, -36, 2), DELTA);
        assertEquals(0.2f, SwitcherPosition.pull(1, 36, 2), DELTA);
    }

    @Test
    public void settlesOnTheNearestAccountOrFlings() {
        assertEquals(0, SwitcherPosition.target(0, 0.4f, 0, 3));
        assertEquals(1, SwitcherPosition.target(0, 0.6f, 0, 3));
        assertEquals(1, SwitcherPosition.target(0, 0.2f, 700, 3));
        assertEquals(0, SwitcherPosition.target(1, 0.8f, -700, 3));
        assertEquals(2, SwitcherPosition.target(2, 2.2f, 700, 3));
        assertEquals(2, SwitcherPosition.target(0, 2f, 0, 3));
    }

    @Test
    public void scrollsTheDotsOnlyWhenThereAreMoreThanFive() {
        assertEquals(0, SwitcherPosition.windowStart(4, 5), DELTA);
        assertEquals(0, SwitcherPosition.windowStart(0, 8), DELTA);
        assertEquals(2, SwitcherPosition.windowStart(4, 8), DELTA);
        assertEquals(3, SwitcherPosition.windowStart(7, 8), DELTA);
    }
}
