package app.exteraless.badges;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.FakePreferences;

public class BadgeSettingsTest {

    private final FakePreferences preferences = new FakePreferences();

    @Test
    public void whoeverHidBadgesSeesNoMarksEither() {
        preferences.edit().putBoolean("OEShowExtraBadges", false).apply();
        BadgeSettings.migrate(preferences);
        assertFalse(preferences.getBoolean("OEShowOthersMarks", true));
    }

    @Test
    public void everybodyElseGetsTheDefault() {
        BadgeSettings.migrate(preferences);
        preferences.edit().putBoolean("OEShowExtraBadges", true).apply();
        BadgeSettings.migrate(preferences);
        assertFalse(preferences.contains("OEShowOthersMarks"));
    }

    @Test
    public void aChoiceMadeAfterTheSplitStays() {
        preferences.edit().putBoolean("OEShowExtraBadges", false).putBoolean("OEShowOthersMarks", true).apply();
        BadgeSettings.migrate(preferences);
        assertTrue(preferences.getBoolean("OEShowOthersMarks", false));
    }

    @Test
    public void hidingOnlyBadgesKeepsTheMarks() {
        preferences.edit().putBoolean("OEShowExtraBadges", false).apply();
        BadgeSettings.onChanged(preferences);
        BadgeSettings.migrate(preferences);
        assertTrue(preferences.getBoolean("OEShowOthersMarks", false));
    }
}
