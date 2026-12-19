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
    /** Side of the LED grid, 0 for a strip channel. */
    final int grid;
    /** Horizontal position on the grid, 0 at the left and 1 at the right. */
    final double x;
    /** Vertical position on the grid, 0 at the top and 1 at the bottom. */
    final double y;

    private GlyphChannel(int index, int count, int segment, int segmentCount, double position,
                         int grid, double x, double y) {
        this.index = index;
        this.count = count;
        this.segment = segment;
        this.segmentCount = segmentCount;
        this.position = position;
        this.grid = grid;
        this.x = x;
        this.y = y;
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
                channels[index] = new GlyphChannel(index, count, segment, segmentCount, position,
                        0, 0, 0);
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
            double a = angle(dx, dy);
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
        double span = side > 1 ? side - 1 : 1;
        for (int i = 0; i < count; i++) {
            int col = i % side;
            int row = i / side;
            channels[i] = new GlyphChannel(ranks[i], count, segments[i], MATRIX_SECTORS, positions[i],
                    side, col / span, row / span);
        }
        return channels;
    }

    /**
     * One channel per LED on the outer ring of a {@code side x side} matrix,
     * numbered clockwise from twelve o'clock; the other LEDs are null. Filling
     * effects run around the ring from the position of each channel.
     */
    static GlyphChannel[] ring(int side) {
        if (side <= 0) {
            return new GlyphChannel[0];
        }
        int count = side * side;
        double c = (side - 1) / 2.0;
        double[] angles = new double[count];
        double[] distances = new double[count];
        Integer[] order = new Integer[count];
        int n = 0;
        for (int i = 0; i < count; i++) {
            int row = i / side;
            int col = i % side;
            double dx = col - c;
            double dy = row - c;
            double distance = Math.hypot(dx, dy);
            if (Math.abs(distance - c) > 0.5) {
                continue;
            }
            angles[i] = angle(dx, dy);
            distances[i] = distance;
            order[n++] = i;
        }
        // The same clockwise order as matrix(), so the ring starts at the top.
        Arrays.sort(order, 0, n, (a, b) -> {
            int byAngle = Double.compare(angles[a], angles[b]);
            if (byAngle != 0) {
                return byAngle;
            }
            int byDistance = Double.compare(distances[a], distances[b]);
            return byDistance != 0 ? byDistance : Integer.compare(a, b);
        });
        GlyphChannel[] channels = new GlyphChannel[count];
        double span = side > 1 ? side - 1 : 1;
        for (int rank = 0; rank < n; rank++) {
            int led = order[rank];
            double position = n > 1 ? (double) rank / (n - 1) : 0;
            channels[led] = new GlyphChannel(rank, n, 0, 1, position,
                    side, (led % side) / span, (led / side) / span);
        }
        return channels;
    }

    /** Clockwise angle from twelve o'clock; y grows downward. */
    private static double angle(double dx, double dy) {
        double a = dx == 0 && dy == 0 ? 0 : Math.atan2(dx, -dy);
        return a < 0 ? a + 2 * Math.PI : a;
    }
}
