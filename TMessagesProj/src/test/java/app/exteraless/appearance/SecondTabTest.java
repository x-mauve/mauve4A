package app.exteraless.appearance;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;

public class SecondTabTest {

    @Test
    public void feedWinsThePlace() {
        assertEquals(SecondTab.FEED, SecondTab.resolve(true, false, false, true, true, true));
        assertEquals(SecondTab.FEED, SecondTab.resolve(true, true, false, true, true, true));
    }

    @Test
    public void whoeverHidContactsGetsNoOrbitTab() {
        assertEquals(SecondTab.NONE, SecondTab.resolve(false, true, false, true, true, true));
    }

    @Test
    public void contactsStayWithoutAnOrbitAddress() {
        assertEquals(SecondTab.CONTACTS, SecondTab.resolve(false, false, false, true, true, false));
    }

    @Test
    public void contactsComeBackWhenChosen() {
        assertEquals(SecondTab.CONTACTS, SecondTab.resolve(false, false, false, true, false, true));
    }

    @Test
    public void orbitIsTheDefault() {
        assertEquals(SecondTab.ORBIT, SecondTab.resolve(false, false, false, true, true, true));
    }

    @Test
    public void aetherTakesThePlaceWhenChosen() {
        assertEquals(SecondTab.AETHER, SecondTab.resolve(false, false, true, true, true, true));
        assertEquals(SecondTab.AETHER, SecondTab.resolve(false, false, true, true, false, false));
    }

    @Test
    public void withoutAetherThePreviousChoiceIsBack() {
        assertEquals(SecondTab.ORBIT, SecondTab.resolve(false, false, true, false, true, true));
        assertEquals(SecondTab.CONTACTS, SecondTab.resolve(false, false, true, false, false, true));
    }

    @Test
    public void aBackupThatDoesNotKnowAetherTakesItsPlace() {
        assertTrue(SecondTab.replacesAether(JsonParser.parseString("{\"OEAppearanceOrbitTab\":false}").getAsJsonObject()));
        assertFalse(SecondTab.replacesAether(JsonParser.parseString(
                "{\"OEAppearanceOrbitTab\":false,\"OEAppearanceAetherTab\":true}").getAsJsonObject()));
        // Says nothing about the tab at all
        assertFalse(SecondTab.replacesAether(JsonParser.parseString("{\"OEAppearanceDividerStyle\":2}").getAsJsonObject()));
    }

    @Test
    public void feedAndHiddenWinOverAether() {
        assertEquals(SecondTab.FEED, SecondTab.resolve(true, false, true, true, true, true));
        assertEquals(SecondTab.NONE, SecondTab.resolve(false, true, true, true, true, true));
    }

    @Test
    public void theOpenTabStaysOpenWhenThePlaceGoesAway() {
        assertEquals(0, SecondTab.positionAfter(0, true, false));
        assertEquals(0, SecondTab.positionAfter(1, true, false));
        assertEquals(1, SecondTab.positionAfter(2, true, false));
        assertEquals(2, SecondTab.positionAfter(3, true, false));
    }

    @Test
    public void theOpenTabStaysOpenWhenThePlaceComesBack() {
        assertEquals(0, SecondTab.positionAfter(0, false, true));
        assertEquals(2, SecondTab.positionAfter(1, false, true));
        assertEquals(1, SecondTab.positionAfter(1, true, true));
    }
}
