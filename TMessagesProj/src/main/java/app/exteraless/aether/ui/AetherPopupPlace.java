package app.exteraless.aether.ui;

/** On which side of a message a popup that will grow has more room, and how high it may become there. */
final class AetherPopupPlace {

    final boolean above;
    final int maxHeight;

    private AetherPopupPlace(boolean above, int maxHeight) {
        this.above = above;
        this.maxHeight = maxHeight;
    }

    /**
     * @param wanted the most it may take anywhere
     * @param least  with less room than this it is better to cover the message
     * @param above  the room above the message, may be negative like the one below
     */
    static AetherPopupPlace of(int wanted, int least, int above, int below) {
        boolean isAbove = below < wanted && above > below;
        int room = isAbove ? above : below;
        return new AetherPopupPlace(isAbove, room >= least ? Math.min(wanted, room) : wanted);
    }
}
