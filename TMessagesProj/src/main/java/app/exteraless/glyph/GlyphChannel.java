package app.exteraless.glyph;

import java.util.Arrays;

/** Where a channel sits among the channels of one rule. Free of Android types. */
final class GlyphChannel {

    /** Sectors the chase rotates over on the matrix. */
    private static final int MATRIX_SECTORS = 8;

    /** Position among all channels of the rule, in layout order. */
    final int index;
    /** Number of channels in the rule. */
    final int count;
    /** The zone the channel belongs to, among the zones of the rule. */
    final int segment;
    /** Number of zones in the rule that have at least one channel. */
    final int segmentCount;
    /** Where the channel sits along the path of moving effects, 0 at the start and 1 at the end. */
    final double position;

    private GlyphChannel(int index, int count, int segment, int segmentCount, double position) {
        this.index = index;
        this.count = count;
        this.segment = segment;
        this.segmentCount = segmentCount;
        this.position = position;
    }

    /**
     * One entry per channel, in order. Segment sizes are the channel counts of
     * the zones of the rule; empty segments don't count and don't take a number.
     */
    static GlyphChannel[] layout(int... segmentSizes) {
        int count = 0;
        int segmentCount = 0;
        for (int size : segmentSizes) {
            if (size > 0) {
                count += size;
                segmentCount++;
            }
        }
        GlyphChannel[] channels = new GlyphChannel[count];
        int index = 0;
        int segment = 0;
        for (int size : segmentSizes) {
            if (size <= 0) {
                continue;
            }
            for (int i = 0; i < size; i++) {
                double position = count > 1 ? (double) index / (count - 1) : 0;
                channels[index] = new GlyphChannel(index, count, segment, segmentCount, position);
                index++;
            }
            segment++;
        }
        return channels;
    }

    /**
     * One channel per LED of a {@code side x side} matrix, row by row. Moving
     * effects run outward from the center, filling effects go clockwise from
     * twelve o'clock, and the chase rotates over sectors.
     */
    static GlyphChannel[] matrix(int side) {
        if (side <= 0) {
            return new GlyphChannel[0];
        }
        int count = side * side;
        double c = (side - 1) / 2.0;
        double maxDistance = Math.hypot(c, c);
        double[] angles = new double[count];
        double[] positions = new double[count];
        int[] segments = new int[count];
        for (int i = 0; i < count; i++) {
            int row = i / side;
            int col = i % side;
            double dx = col - c;
            double dy = row - c;
            // y grows downward, so 12 o'clock is negative dy and the angle runs clockwise.
            double a = dx == 0 && dy == 0 ? 0 : Math.atan2(dx, -dy);
            if (a < 0) {
                a += 2 * Math.PI;
            }
            angles[i] = a;
            positions[i] = maxDistance > 0 ? Math.hypot(dx, dy) / maxDistance : 0;
            segments[i] = Math.min(MATRIX_SECTORS - 1,
                    (int) (a / (2 * Math.PI) * MATRIX_SECTORS));
        }
        // Rank by clockwise order, then distance, then LED number, so every LED gets its own index.
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> {
            int byAngle = Double.compare(angles[a], angles[b]);
            if (byAngle != 0) {
                return byAngle;
            }
            int byDistance = Double.compare(positions[a], positions[b]);
            return byDistance != 0 ? byDistance : Integer.compare(a, b);
        });
        int[] ranks = new int[count];
        for (int rank = 0; rank < count; rank++) {
            ranks[order[rank]] = rank;
        }
        GlyphChannel[] channels = new GlyphChannel[count];
        for (int i = 0; i < count; i++) {
            channels[i] = new GlyphChannel(ranks[i], count, segments[i], MATRIX_SECTORS, positions[i]);
        }
        return channels;
    }
}
