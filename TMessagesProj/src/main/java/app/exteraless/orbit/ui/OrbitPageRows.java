package app.exteraless.orbit.ui;

import java.util.EnumSet;

/** Which rows go under the card of the Orbit page. */
final class OrbitPageRows {

    enum Row {
        AUTO_SAVE,
        NOT_NOW,
        MARK_SWITCH,
        /** The last known state of the mark, which can't be changed right now. */
        MARK_VALUE,
        BADGE,
        COMING_SOON,
        MY_DATA,
        MY_DATA_DISABLED,
        WHAT_YOU_GET,
        OFF_UNTIL_UPDATE
    }

    private OrbitPageRows() {
    }

    /** @param marksOn false only when a loaded config has the module or feature off; the same for badges */
    static EnumSet<Row> select(OrbitPageState state, boolean marksOn, boolean badgesOn, boolean hasBadge) {
        if (state == OrbitPageState.OUTDATED) {
            return EnumSet.of(Row.OFF_UNTIL_UPDATE);
        }
        if (state == OrbitPageState.FIRST_LAUNCH) {
            return EnumSet.of(Row.WHAT_YOU_GET);
        }
        boolean reachable = state != OrbitPageState.NO_CONNECTION;
        // My data stays whatever modules are on, so the data never gets stuck on the server
        EnumSet<Row> rows = EnumSet.of(Row.COMING_SOON, reachable ? Row.MY_DATA : Row.MY_DATA_DISABLED);
        switch (state) {
            case CONFLICT:
                rows.add(Row.NOT_NOW);
                break;
            case BACKUP_OFF:
            case NEWER_FORMAT:
                break;
            default:
                rows.add(Row.AUTO_SAVE);
                break;
        }
        if (marksOn) {
            rows.add(reachable ? Row.MARK_SWITCH : Row.MARK_VALUE);
        }
        if (badgesOn && hasBadge) {
            rows.add(Row.BADGE);
        }
        return rows;
    }
}
