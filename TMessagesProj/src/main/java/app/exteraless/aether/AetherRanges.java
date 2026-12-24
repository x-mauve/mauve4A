package app.exteraless.aether;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Works out which parts of a chat Aether is still to be asked for. Ranges are of message ids, both ends included. */
final class AetherRanges {

    /** No upper end: messages deleted after the newest live one have greater ids. */
    static final int OPEN = Integer.MAX_VALUE;

    static final class Range {
        final int min;
        final int max;

        Range(int min, int max) {
            this.min = min;
            this.max = max;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Range && ((Range) other).min == min && ((Range) other).max == max;
        }

        @Override
        public int hashCode() {
            return Objects.hash(min, max);
        }

        @Override
        public String toString() {
            return min + "-" + max;
        }
    }

    private AetherRanges() {
    }

    /** The parts of [min, max] that aren't covered, from newest to oldest. */
    static List<Range> holes(List<Range> covered, int min, int max) {
        List<Range> holes = new ArrayList<>();
        int next = min;
        for (Range range : merged(covered)) {
            if (range.max < next) {
                continue;
            }
            if (range.min > max) {
                break;
            }
            if (range.min > next) {
                holes.add(new Range(next, range.min - 1));
            }
            // Leaving here also keeps OPEN + 1 from being computed
            if (range.max >= max) {
                Collections.reverse(holes);
                return holes;
            }
            next = range.max + 1;
        }
        if (next <= max) {
            holes.add(new Range(next, max));
        }
        Collections.reverse(holes);
        return holes;
    }

    /** covered with one more range, sorted and merged with its neighbors. */
    static List<Range> add(List<Range> covered, Range range) {
        List<Range> all = new ArrayList<>(covered);
        all.add(range);
        return merged(all);
    }

    private static List<Range> merged(List<Range> ranges) {
        List<Range> sorted = new ArrayList<>(ranges);
        sorted.sort(Comparator.comparingInt(range -> range.min));
        List<Range> result = new ArrayList<>(sorted.size());
        for (Range range : sorted) {
            Range last = result.isEmpty() ? null : result.get(result.size() - 1);
            // Ids start at 1, so this side can't overflow, unlike last.max + 1
            if (last != null && range.min - 1 <= last.max) {
                result.set(result.size() - 1, new Range(last.min, Math.max(last.max, range.max)));
            } else {
                result.add(range);
            }
        }
        return result;
    }

    /**
     * What a loaded portion of history stands for. Zero ids mean "none".
     *
     * @param screenMin with screenMax: what was on the screen before the portion. With the portion
     *                  counted in, nothing would tell where it joins the rest
     * @return null when the portion says nothing about any range
     */
    static Range portion(int batchMin, int batchMax, int screenMin, int screenMax, boolean reachedStart, boolean reachedEnd) {
        boolean hasBatch = batchMax != 0;
        boolean hasScreen = screenMax != 0;
        if (!hasBatch && !hasScreen) {
            return reachedStart && reachedEnd ? new Range(1, OPEN) : null;
        }
        if (!hasBatch) {
            if (reachedStart && reachedEnd) {
                // Which way it was loaded is unknown, and what is already covered isn't asked again
                return new Range(1, OPEN);
            }
            if (reachedStart && screenMin > 1) {
                return new Range(1, screenMin - 1);
            }
            return reachedEnd && screenMax < OPEN ? new Range(screenMax + 1, OPEN) : null;
        }
        boolean below = hasScreen && batchMin < screenMin;
        boolean above = hasScreen && batchMax > screenMax;
        // The chat remembers both ends, so each counts only for the portion next to it
        boolean atStart = reachedStart && (!hasScreen || batchMin <= screenMin);
        boolean atEnd = reachedEnd && (!hasScreen || batchMax >= screenMax);
        int min = atStart ? 1 : above && !below ? screenMax + 1 : batchMin;
        int max = atEnd ? OPEN : below && !above ? screenMin - 1 : batchMax;
        return new Range(min, max);
    }
}
