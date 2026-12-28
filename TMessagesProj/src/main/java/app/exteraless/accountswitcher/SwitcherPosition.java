package app.exteraless.accountswitcher;

/** Where the switcher stands between accounts: 0 is the first one, 1.5 is halfway from the second to the third. */
public final class SwitcherPosition {

    private static final float DP_PER_ACCOUNT = 36;
    private static final float MAX_OVERSHOOT = 0.25f;
    private static final float FLING_DP_PER_SECOND = 600;
    private static final int DOTS_IN_VIEW = 5;

    private SwitcherPosition() {
    }

    /** The position after the finger moved up by {@code dragUpDp} from the account {@code start}. */
    public static float at(int start, float dragUpDp, int count) {
        final float position = start + dragUpDp / DP_PER_ACCOUNT;
        final int last = Math.max(0, count - 1);
        if (position > last) {
            return last + rubberBand(position - last);
        }
        if (position < 0) {
            return -rubberBand(-position);
        }
        return position;
    }

    private static float rubberBand(float overshoot) {
        return MAX_OVERSHOOT * overshoot / (overshoot + 1);
    }

    /** The account to settle on when the finger lifts. */
    public static int target(int start, float position, float velocityUpDp, int count) {
        int target = Math.round(position);
        // a short quick flick moves one account
        if (target == start && Math.abs(velocityUpDp) > FLING_DP_PER_SECOND) {
            target += velocityUpDp > 0 ? 1 : -1;
        }
        return clamp(target, count);
    }

    public static int clamp(int index, int count) {
        return Math.max(0, Math.min(count - 1, index));
    }

    /** The first dot in view. Fractional, so the dots scroll along with the position. */
    public static float windowStart(float position, int count) {
        if (count <= DOTS_IN_VIEW) {
            return 0;
        }
        return Math.max(0, Math.min(count - DOTS_IN_VIEW, position - DOTS_IN_VIEW / 2));
    }

    public static int dotsInView(int count) {
        return Math.min(count, DOTS_IN_VIEW);
    }
}
