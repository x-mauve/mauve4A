package app.exteraless.keyring;

import java.util.HashMap;
import java.util.Map;

/**
 * Decides what happens while the bot waits for a phrase. One per open chat, UI thread only.
 * Whenever an event can be read in two ways, it is read in the one that keeps the phrase here.
 */
final class KeyringRequests {

    /** What opens by itself now. */
    enum Step { NOTHING, SHEET, CONFIRM }

    /** What became of the phrase that was sent from Keyring. */
    enum Outcome { NONE, ACCEPTED, REJECTED, SILENT }

    enum Offer { NONE, SAVE, REPLACE }

    record Reaction(Step step, Outcome outcome, Offer offer) {
        static final Reaction NOTHING = new Reaction(Step.NOTHING, Outcome.NONE, Offer.NONE);

        private static Reaction of(Step step, Outcome outcome, Offer offer) {
            return step == Step.NOTHING && outcome == Outcome.NONE && offer == Offer.NONE
                    ? NOTHING : new Reaction(step, outcome, offer);
        }
    }

    /** Read anew on every event. */
    interface Account {
        boolean saved();
        boolean rejected();
        boolean paused();
        boolean offers();
        KeyringMode mode();
    }

    static final long ANSWER_TIME = 30_000;
    static final long TYPED_TIME = 60_000;

    /** ANSWERED: the answer was faster than the news that the phrase was sent, which is still to come. */
    private enum Entry { NONE, SENDING, AWAITED, ANSWERED }

    /** The newest known version of a message. {@code over}: it no longer asks. */
    private record Version(int date, KeyringMark mark, boolean over) {}

    private final Account account;
    private final KeyringClock clock;

    private final Map<Integer, Version> versions = new HashMap<>();
    /** The date of the newest mark. What is older says nothing about the bot of now. */
    private int newest;

    /** The message that asks, 0 for none. */
    private int asking;
    /**
     * The number of its request, and of the try to answer it. A message can ask more than once, and two
     * prompts can be open for one request, so its id isn't enough.
     */
    private int number;

    private Entry entry = Entry.NONE;
    private long sentAt;
    /** The account learns about a rejection from our reaction, which may take it a moment. */
    private boolean rejectedHere;

    private KeyringPhrase typed;
    private long typedAt;
    private boolean offered;
    /** A text typed by hand is on its way. If it is the right phrase, the bot no longer waits. */
    private boolean byHand;

    private boolean closed;

    KeyringRequests(Account account, KeyringClock clock) {
        this.account = account;
        this.clock = clock;
    }

    /** {@code date}: of the edit, or of the message. {@code live}: it arrived just now, in front of the person. */
    Reaction onMessage(int id, int date, KeyringMark mark, boolean live) {
        Version known = versions.get(id);
        if (closed || known != null && date < known.date) {
            return Reaction.NOTHING;
        }
        boolean marked = mark.asks() || mark.last() != KeyringMark.Last.NONE;
        if (!marked || date < newest) {
            if (known != null && !mark.asks()) {
                stop(id, date);
            }
            return Reaction.NOTHING;
        }
        // Loading a message again is no news. A live one may be the second wrong phrase within a second
        if (known != null && known.date == date && known.mark.equals(mark)
                && !(live && mark.last() == KeyringMark.Last.BAD && entry != Entry.NONE)) {
            return Reaction.NOTHING;
        }
        boolean sameSecond = date == newest;
        newest = date;

        boolean busy = entry != Entry.NONE;
        Outcome outcome = outcome(mark.last());
        Offer offer = offer(mark.last(), busy);

        if (!mark.asks()) {
            // The bot shows a result and doesn't ask, so an older message that does is out of date
            if (asking != 0) {
                stop(asking, date);
            }
            versions.put(id, new Version(date, mark, true));
            return Reaction.of(Step.NOTHING, outcome, offer);
        }
        if (known != null && known.over && known.date == date) {
            // Within one second there is no telling whether it stopped or asked last
            return Reaction.of(Step.NOTHING, outcome, offer);
        }
        versions.put(id, new Version(date, mark, false));
        if (sameSecond && id < asking) {
            return Reaction.of(Step.NOTHING, outcome, offer);
        }
        // After a right phrase it is a new request, even in the same message
        if (id != asking || mark.last() == KeyringMark.Last.OK) {
            asking = id;
            number++;
        }
        if (mark.last() != KeyringMark.Last.NONE) {
            byHand = false;
        }
        // After a wrong phrase it is the same request, even in a new message
        boolean isNew = (known == null || known.over) && mark.last() != KeyringMark.Last.BAD;
        return Reaction.of(isNew && live && pill() ? step() : Step.NOTHING, outcome, offer);
    }

    void onDeleted(int id) {
        stop(id, Integer.MAX_VALUE);
    }

    boolean pill() {
        return asking != 0 && entry == Entry.NONE && byHandLeft() <= 0 && account.saved() && !rejected() && !account.paused();
    }

    /**
     * The number of the request that stands, 0 for none. The caller remembers it for {@link #canEnter}.
     * It isn't the id of the message, and {@link #sending} changes it.
     */
    int request() {
        return asking != 0 ? number : 0;
    }

    /** Asked again after the confirmation, right before sending. False also while a phrase is on its way. */
    boolean canEnter(int request) {
        return request != 0 && request == request() && pill();
    }

    /** Not now, or a cancelled confirmation. The pill stays, and a request opens something only when it is new. */
    void declined() {
    }

    /** From here on no other confirmation of this request counts. */
    void sending() {
        number++;
        entry = Entry.SENDING;
    }

    /** The answer is awaited from here, unless it was faster. */
    void sent() {
        if (entry == Entry.SENDING) {
            entry = Entry.AWAITED;
            sentAt = clock.elapsed();
        } else if (entry == Entry.ANSWERED) {
            entry = Entry.NONE;
        }
    }

    void failed() {
        if (entry == Entry.SENDING || entry == Entry.ANSWERED) {
            entry = Entry.NONE;
        }
    }

    /** SILENT once the answer is late. */
    Reaction onTime() {
        if (typedLeft() <= 0) {
            wipe();
        }
        if (entry == Entry.AWAITED && answerLeft() <= 0) {
            entry = Entry.NONE;
            return new Reaction(Step.NOTHING, Outcome.SILENT, Offer.NONE);
        }
        return Reaction.NOTHING;
    }

    /** Milliseconds until {@link #onTime} has something to do or {@link #pill} may change, -1 for never. */
    long nextCheckIn() {
        long next = Long.MAX_VALUE;
        if (entry == Entry.AWAITED) {
            next = answerLeft();
        }
        if (typed != null) {
            next = Math.min(next, typedLeft());
        }
        if (byHandLeft() > 0) {
            next = Math.min(next, byHandLeft());
        }
        return next == Long.MAX_VALUE ? -1 : Math.max(next, 0);
    }

    /** Takes the text the person sent to the bot. Null for one that can't be a phrase. */
    void typed(KeyringPhrase phrase) {
        if (asking == 0) {
            if (phrase != null) {
                phrase.close();
            }
            return;
        }
        wipe();
        typed = phrase;
        typedAt = clock.elapsed();
        byHand = true;
    }

    /** The phrase of an {@link Offer}, for the caller to close. Null without one. */
    KeyringPhrase takeOffered() {
        if (!offered) {
            return null;
        }
        if (typedLeft() <= 0) {
            wipe();
            return null;
        }
        KeyringPhrase phrase = typed;
        typed = null;
        offered = false;
        return phrase;
    }

    void close() {
        closed = true;
        asking = 0;
        byHand = false;
        entry = Entry.NONE;
        wipe();
    }

    private void stop(int id, int date) {
        versions.put(id, new Version(date, KeyringMark.NONE, true));
        if (id == asking) {
            asking = 0;
            byHand = false;
        }
    }

    private Step step() {
        return switch (account.mode()) {
            case AUTOMATIC -> Step.CONFIRM;
            case ASK -> Step.SHEET;
            case OFF -> Step.NOTHING;
        };
    }

    private Outcome outcome(KeyringMark.Last last) {
        // The answer may come before the news that the phrase was sent
        boolean awaited = entry == Entry.SENDING || entry == Entry.AWAITED && answerLeft() > 0;
        if (!awaited || last == KeyringMark.Last.NONE) {
            return Outcome.NONE;
        }
        entry = entry == Entry.SENDING ? Entry.ANSWERED : Entry.NONE;
        if (last == KeyringMark.Last.OK) {
            return Outcome.ACCEPTED;
        }
        rejectedHere = true;
        return Outcome.REJECTED;
    }

    /** {@code busy}: the result may be the one of Keyring's phrase and not of the typed one. */
    private Offer offer(KeyringMark.Last last, boolean busy) {
        if (typed == null || last == KeyringMark.Last.NONE) {
            return Offer.NONE;
        }
        Offer offer = Offer.NONE;
        if (last == KeyringMark.Last.OK && !offered && !busy && typedLeft() > 0
                && account.offers() && !account.paused()) {
            offer = !account.saved() ? Offer.SAVE : rejected() ? Offer.REPLACE : Offer.NONE;
        }
        offered = offer != Offer.NONE;
        if (!offered) {
            wipe();
        }
        return offer;
    }

    private boolean rejected() {
        if (account.rejected()) {
            // From here on the account knows, also when the phrase gets replaced
            rejectedHere = false;
            return true;
        }
        return rejectedHere;
    }

    private long answerLeft() {
        return ANSWER_TIME - (clock.elapsed() - sentAt);
    }

    private long typedLeft() {
        return TYPED_TIME - (clock.elapsed() - typedAt);
    }

    /** How long to wait for the answer to the text typed by hand. */
    private long byHandLeft() {
        return byHand ? ANSWER_TIME - (clock.elapsed() - typedAt) : 0;
    }

    private void wipe() {
        if (typed != null) {
            typed.close();
            typed = null;
        }
        offered = false;
    }
}
