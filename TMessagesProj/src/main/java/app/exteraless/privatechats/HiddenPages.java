package app.exteraless.privatechats;

/**
 * A page of search results can consist of hidden chats alone. The list doesn't grow then,
 * so nothing would ask for the next page.
 */
public final class HiddenPages {

    /** Keeps a busy hidden chat from turning one search into an endless row of requests. */
    static final int MAX_IN_A_ROW = 10;

    private int skipped;

    /** True when the next page has to be loaded right away. */
    public boolean shouldSkip(int loaded, int shown) {
        if (loaded == 0 || shown > 0 || skipped == MAX_IN_A_ROW) {
            skipped = 0;
            return false;
        }
        skipped++;
        return true;
    }
}
