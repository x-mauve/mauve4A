package app.exteraless.orbit.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.AUTO_SAVE;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.BADGE;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.COMING_SOON;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.MARK_SWITCH;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.MARK_VALUE;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.MY_DATA;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.MY_DATA_DISABLED;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.NOT_NOW;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.OFF_UNTIL_UPDATE;
import static app.exteraless.orbit.ui.OrbitPageRows.Row.WHAT_YOU_GET;
import static app.exteraless.orbit.ui.OrbitPageRows.select;
import static app.exteraless.orbit.ui.OrbitPageState.BACKUP_OFF;
import static app.exteraless.orbit.ui.OrbitPageState.CHECKING;
import static app.exteraless.orbit.ui.OrbitPageState.CONFLICT;
import static app.exteraless.orbit.ui.OrbitPageState.EMPTY;
import static app.exteraless.orbit.ui.OrbitPageState.FIRST_LAUNCH;
import static app.exteraless.orbit.ui.OrbitPageState.NEWER_FORMAT;
import static app.exteraless.orbit.ui.OrbitPageState.NO_CONNECTION;
import static app.exteraless.orbit.ui.OrbitPageState.OUTDATED;
import static app.exteraless.orbit.ui.OrbitPageState.SAVED;
import static app.exteraless.orbit.ui.OrbitPageState.SAVED_ELSEWHERE;

import org.junit.Test;

import java.util.EnumSet;

public class OrbitPageRowsTest {

    @Test
    public void everydayStates() {
        assertEquals(EnumSet.of(AUTO_SAVE, MARK_SWITCH, BADGE, COMING_SOON, MY_DATA), select(SAVED, true, true, true));
        assertEquals(select(SAVED, true, true, true), select(SAVED_ELSEWHERE, true, true, true));
        assertEquals(EnumSet.of(AUTO_SAVE, MARK_SWITCH, COMING_SOON, MY_DATA), select(EMPTY, true, true, false));
        assertEquals(EnumSet.of(MARK_SWITCH, BADGE, COMING_SOON, MY_DATA), select(BACKUP_OFF, true, true, true));
    }

    @Test
    public void checkingLooksLikeWhatUsuallyFollows() {
        assertEquals(select(SAVED, true, true, true), select(CHECKING, true, true, true));
    }

    @Test
    public void autoSaveWaitsForAChoice() {
        assertEquals(EnumSet.of(NOT_NOW, MARK_SWITCH, BADGE, COMING_SOON, MY_DATA), select(CONFLICT, true, true, true));
        assertFalse(select(NEWER_FORMAT, true, true, true).contains(AUTO_SAVE));
    }

    @Test
    public void withoutAConnectionTheMarkIsOnlyShown() {
        assertEquals(EnumSet.of(AUTO_SAVE, MARK_VALUE, BADGE, COMING_SOON, MY_DATA_DISABLED), select(NO_CONNECTION, true, true, true));
    }

    @Test
    public void switchedOffModulesHideTheirRows() {
        assertEquals(EnumSet.of(AUTO_SAVE, COMING_SOON, MY_DATA), select(SAVED, false, false, true));
        assertEquals(EnumSet.of(AUTO_SAVE, COMING_SOON, MY_DATA_DISABLED), select(NO_CONNECTION, false, false, true));
    }

    @Test
    public void statesWithTheirOwnList() {
        assertEquals(EnumSet.of(WHAT_YOU_GET), select(FIRST_LAUNCH, true, true, false));
        assertEquals(EnumSet.of(OFF_UNTIL_UPDATE), select(OUTDATED, true, true, true));
    }
}
